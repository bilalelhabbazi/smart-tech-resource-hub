"""Gestionnaire des modèles : données live, chargement des versions, inférence, entraînement et registre."""
from __future__ import annotations

import logging
import threading
import time
from datetime import datetime, timezone
from typing import Any

import numpy as np
import pandas as pd
from prometheus_client import Counter, Gauge, Histogram

from .config import settings
from .data import Dataset, DataSource
from .evaluation import evaluate
from .models import HEURISTIC, MODEL_CLASSES, TRAINABLE
from .models.base import Recommender
from .models.content import ContentModel
from .registry import artifact_path, load, log_mlflow, new_version, save
from .rerank import rerank
from .weights import DEFAULT_EVENT_WEIGHTS, build_affinity

log = logging.getLogger(__name__)

INFERENCE = Histogram("sth_ml_inference_seconds", "Latence d'inférence", ["model", "slot"])
REQUESTS = Counter("sth_ml_requests_total", "Requêtes de recommandation", ["model", "slot", "outcome"])
TRAININGS = Counter("sth_ml_trainings_total", "Entraînements", ["model", "outcome"])
DATA_ITEMS = Gauge("sth_ml_catalog_items", "Ressources actives connues du service ML")
DATA_INTERACTIONS = Gauge("sth_ml_interactions", "Interactions disponibles")
DRIFT = Gauge("sth_ml_drift_psi", "PSI de la distribution des catégories consultées (7 j vs 30 j précédents)")

SIMILAR_CAPABLE = {"content", "item_cf", "als", "hybrid"}


class ModelManager:
    def __init__(self, source: DataSource):
        self.source = source
        self._lock = threading.RLock()
        self._data: Dataset | None = None
        self._affinity: pd.DataFrame | None = None
        self._data_at = 0.0
        self._index: ContentModel | None = None            # index contenu courant (diversité, explications)
        self._heuristics: dict[str, tuple[float, Recommender]] = {}
        self._loaded: dict[tuple[str, str], Recommender] = {}
        self._transient: dict[str, tuple[float, Recommender]] = {}

    # ------------------------------------------------------------------ données
    def data(self) -> tuple[Dataset, pd.DataFrame]:
        with self._lock:
            if self._data is None or time.time() - self._data_at > settings.data_ttl_s:
                ds = self.source.load()
                self._data = ds
                self._affinity = build_affinity(ds.interactions)
                self._data_at = time.time()
                self._index = ContentModel().fit(ds)
                for m in self._loaded.values():
                    m.refresh(ds)
                DATA_ITEMS.set(len(ds.items))
                DATA_INTERACTIONS.set(len(ds.interactions))
            return self._data, self._affinity

    def invalidate(self) -> None:
        with self._lock:
            self._data_at = 0.0
            self._heuristics.clear()
            self._transient.clear()

    # ------------------------------------------------------------------ modèles
    def heuristic(self, name: str, params: dict[str, Any]) -> Recommender:
        key = name + ":" + str(params.get("time_window_days", 30))
        with self._lock:
            hit = self._heuristics.get(key)
            if hit and time.time() - hit[0] < settings.heuristic_ttl_s:
                return hit[1]
            ds, _ = self.data()
            model = MODEL_CLASSES[name]({"time_window_days": int(params.get("time_window_days", 30))}).fit(ds)
            self._heuristics[key] = (time.time(), model)
            return model

    def trained(self, name: str, version: str | None) -> tuple[Recommender, str | None]:
        ds, _ = self.data()
        rec = self.source.get_model(name, version) if version else self.source.latest_validated(name)
        if rec is None or not rec.get("artifact_path"):
            # Pas de version validée : baseline transitoire (le contenu ne nécessite aucune interaction)
            if name not in ("content", "hybrid"):
                raise LookupError(f"Aucune version disponible pour {name}")
            with self._lock:
                hit = self._transient.get(name)
                if hit and time.time() - hit[0] < settings.heuristic_ttl_s:
                    return hit[1], None
                model = MODEL_CLASSES[name]().fit(ds)
                self._transient[name] = (time.time(), model)
                return model, None
        key = (name, rec["version"])
        with self._lock:
            if key not in self._loaded:
                model = load(rec["artifact_path"])
                model.refresh(ds)
                self._loaded[key] = model
                if len(self._loaded) > 12:          # borne mémoire : on évince la plus ancienne
                    self._loaded.pop(next(iter(self._loaded)))
            return self._loaded[key], rec["version"]

    # ------------------------------------------------------------------ inférence
    def recommend(self, *, slot: str, model: str, version: str | None, user_id: int | None, top_n: int,
                  resource_id: int | None, technology: str | None, exclude: list[int], params: dict[str, Any]):
        t0 = time.perf_counter()
        ds, aff = self.data()
        if model in HEURISTIC:
            m, ver = self.heuristic(model, params), None
        else:
            m, ver = self.trained(model, version)

        context: dict[str, Any] = {}
        if slot == "SIMILAR":
            if resource_id is None:
                raise ValueError("resource_id requis")
            if model not in SIMILAR_CAPABLE:
                raise ValueError(f"{model} ne supporte pas SIMILAR")
            scores = m.score_similar(resource_id)
            if scores.empty and self._index is not None:          # ressource nouvelle / sans interactions
                scores = self._index.score_similar(resource_id)
        elif model == "hybrid":
            scores = m.score_user(user_id, ds, aff, weights=params.get("weights"))
            context["parts"] = scores.attrs.get("parts", {})
        else:
            scores = m.score_user(user_id, ds, aff)

        prefs = ds.prefs.get(int(user_id), {}) if user_id is not None else {}
        excl = set(int(x) for x in (exclude or []))
        if resource_id is not None:
            excl.add(int(resource_id))
        ranked = rerank(scores, ds.items, self._index, top_n, exclude=excl, technology=technology,
                        diversity=float(params.get("diversity", 0.3)), freshness=float(params.get("freshness", 0.1)),
                        min_score=float(params.get("min_score", 0.0)), languages=prefs.get("languages") or None)
        items = [{"resourceId": rid, "score": round(score, 6), "reason": self._reason(m, rid, user_id, ds, slot, context)}
                 for rid, score in ranked]
        INFERENCE.labels(model, slot).observe(time.perf_counter() - t0)
        REQUESTS.labels(model, slot, "ok" if items else "empty").inc()
        return {"model": model, "version": ver, "items": items}

    @staticmethod
    def _reason(m: Recommender, rid: int, user_id, ds, slot: str, context) -> str:
        if slot == "SIMILAR":
            return "Ressource similaire"
        try:
            return m.reason(rid, user_id, ds, context) or ""
        except Exception:  # noqa: BLE001
            return ""

    # ------------------------------------------------------------------ entraînement
    def train(self, models: list[str] | None, auto_approve: bool = False, notes: str | None = None,
              force_validate: bool = False, set_default: bool = False) -> dict[str, Any]:
        names = [m for m in (models or list(TRAINABLE)) if m in MODEL_CLASSES and m != "popularity"]
        names = ["popularity"] + names            # baseline toujours évaluée en premier (porte de qualité)
        self.invalidate()
        ds, _ = self.data()
        report: dict[str, Any] = {"trained": [], "baseline_ndcg10": None, "n_items": len(ds.items),
                                  "n_interactions": len(ds.interactions)}
        baseline_ndcg = None
        for name in names:
            try:
                cls = MODEL_CLASSES[name]
                evals, split = evaluate(lambda: cls(), ds, settings.eval_ks, settings.test_ratio)
                ndcg10 = next((e["ndcg"] for e in evals if e["k"] == 10), None)
                n_eval = evals[0]["n_eval_users"] if evals else 0
                if name == "popularity":
                    baseline_ndcg = ndcg10
                    report["baseline_ndcg10"] = ndcg10
                enough = n_eval >= settings.gate_min_eval_users
                if name == "popularity":
                    passes = enough
                else:
                    passes = enough and ndcg10 is not None and baseline_ndcg is not None and \
                        ndcg10 >= baseline_ndcg * (1 - settings.gate_tolerance)
                model = cls().fit(ds)                  # modèle final entraîné sur toutes les données
                version = new_version()
                n_users = int(ds.interactions["user_id"].nunique()) if not ds.interactions.empty else 0
                meta = {"model_name": name, "version": version, "params": model.params,
                        "event_weights": DEFAULT_EVENT_WEIGHTS, "evaluations": evals, "passes_gate": passes,
                        "n_items": len(ds.items), "n_users": n_users, "n_interactions": len(ds.interactions),
                        "data_snapshot": ds.loaded_at.isoformat()}
                path = save(model, name, version, meta)
                run_id = log_mlflow(name, version, {**model.params, "event_weights": DEFAULT_EVENT_WEIGHTS},
                                    evals, path, {"passes_gate": str(passes)})
                approve = force_validate or (auto_approve and passes)
                status = "VALIDATED" if approve else "CANDIDATE"
                summary = {k: v for k, v in (next((e for e in evals if e["k"] == 10), {}) or {}).items()
                           if k not in ("split_at",)}
                note = notes or ("Porte de qualité franchie" if passes else
                                 ("Données d'évaluation insuffisantes" if not enough else "En dessous de la baseline popularité"))
                record = {"model_name": name, "version": version, "status": status,
                          "is_default": bool(set_default and approve), "trained_at": datetime.now(timezone.utc),
                          "params": model.params, "metrics": summary, "mlflow_run_id": run_id,
                          "artifact_path": str(path), "data_snapshot": ds.loaded_at.isoformat(),
                          "n_users": n_users, "n_items": len(ds.items), "n_interactions": len(ds.interactions),
                          "passes_gate": passes, "validated_by": "ml-service" if approve else None,
                          "validated_at": datetime.now(timezone.utc) if approve else None, "notes": note}
                mid = self.source.register_model(record, evals)
                TRAININGS.labels(name, "ok").inc()
                report["trained"].append({"id": mid, "model": name, "version": version, "status": status,
                                          "passes_gate": passes, "ndcg10": ndcg10, "n_eval_users": n_eval,
                                          "mlflow_run_id": run_id})
            except Exception as exc:  # noqa: BLE001
                log.exception("Entraînement %s en échec", name)
                TRAININGS.labels(name, "error").inc()
                report["trained"].append({"model": name, "error": str(exc)})
        with self._lock:
            self._loaded.clear()
        return report

    def bootstrap(self) -> dict[str, Any] | None:
        """Registre vide : baseline Content-Based enregistrée comme version de référence (démarrage à froid)."""
        if not settings.bootstrap_baseline or self.source.count_models() > 0:
            return None
        log.info("Registre vide : entraînement de la baseline Content-Based")
        return self.train(["content"], force_validate=True, set_default=True,
                          notes="Baseline de démarrage à froid (validation initiale, sans historique d'interactions)")

    # ------------------------------------------------------------------ monitoring
    def drift(self) -> dict[str, Any]:
        """Population Stability Index de la répartition des catégories consultées."""
        ds, _ = self.data()
        if ds.interactions.empty:
            return {"psi": None, "reason": "aucune interaction"}
        cats = ds.items.set_index("resource_id")["category"]
        df = ds.interactions.assign(category=ds.interactions["resource_id"].map(cats).fillna("?"))
        now = df["created_at"].max()
        recent = df[df["created_at"] >= now - pd.Timedelta(days=7)]["category"].value_counts(normalize=True)
        ref = df[(df["created_at"] < now - pd.Timedelta(days=7)) &
                 (df["created_at"] >= now - pd.Timedelta(days=37))]["category"].value_counts(normalize=True)
        if recent.empty or ref.empty:
            return {"psi": None, "reason": "fenêtres insuffisantes"}
        keys = sorted(set(recent.index) | set(ref.index))
        eps = 1e-4
        r = np.array([recent.get(k, 0) + eps for k in keys])
        b = np.array([ref.get(k, 0) + eps for k in keys])
        psi = float(np.sum((r - b) * np.log(r / b)))
        DRIFT.set(psi)
        level = "stable" if psi < 0.1 else ("modérée" if psi < 0.25 else "forte")
        return {"psi": round(psi, 4), "level": level, "recent": recent.round(4).to_dict(), "reference": ref.round(4).to_dict()}

    def health(self) -> dict[str, Any]:
        ds, _ = self.data()
        return {"status": "UP", "items": len(ds.items), "interactions": len(ds.interactions),
                "users_with_prefs": len(ds.prefs), "loaded_models": [f"{n}:{v}" for n, v in self._loaded],
                "mlflow": bool(settings.mlflow_tracking_uri)}
