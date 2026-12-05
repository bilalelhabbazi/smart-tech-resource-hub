"""Stockage versionné des artefacts (volume hors image) et suivi MLflow (expériences, métriques, artefacts)."""
from __future__ import annotations

import json
import logging
import os
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import joblib

from .config import settings

log = logging.getLogger(__name__)


def new_version() -> str:
    return "v" + datetime.now(timezone.utc).strftime("%Y%m%d%H%M%S%f")[:-3]


def artifact_path(model_name: str, version: str) -> Path:
    return Path(settings.model_dir) / model_name / version / "model.joblib"


def save(model: Any, model_name: str, version: str, metadata: dict[str, Any]) -> Path:
    path = artifact_path(model_name, version)
    path.parent.mkdir(parents=True, exist_ok=True)
    joblib.dump(model, path, compress=3)
    (path.parent / "metadata.json").write_text(json.dumps(metadata, default=str, indent=2), encoding="utf-8")
    return path


def load(path: str | os.PathLike) -> Any:
    return joblib.load(path)


def log_mlflow(model_name: str, version: str, params: dict[str, Any], evaluations: list[dict[str, Any]],
               artifact: Path, tags: dict[str, str]) -> str | None:
    """Enregistre le run dans MLflow si configuré ; ne bloque jamais l'entraînement en cas d'indisponibilité."""
    if not settings.mlflow_tracking_uri:
        return None
    try:
        import mlflow
        mlflow.set_tracking_uri(settings.mlflow_tracking_uri)
        mlflow.set_experiment(settings.mlflow_experiment)
        with mlflow.start_run(run_name=f"{model_name}-{version}") as run:
            mlflow.set_tags({"model_name": model_name, "version": version, **tags})
            mlflow.log_params({k: (json.dumps(v) if isinstance(v, (dict, list)) else v) for k, v in params.items()})
            for e in evaluations:
                for metric in ("precision", "recall", "ndcg", "map", "mrr", "coverage", "diversity", "novelty"):
                    if e.get(metric) is not None:
                        mlflow.log_metric(f"{metric}_at_{e['k']}", float(e[metric]))
            mlflow.log_artifact(str(artifact))
            mlflow.log_artifact(str(artifact.parent / "metadata.json"))
            return run.info.run_id
    except Exception as exc:  # noqa: BLE001
        log.warning("MLflow indisponible : %s", exc)
        return None
