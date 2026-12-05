"""Accès aux données : catalogue, interactions, préférences, registre des modèles.

`SqlDataSource` lit PostgreSQL (schéma géré par Flyway côté backend). `InMemoryDataSource` sert aux tests.
"""
from __future__ import annotations

import json
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Protocol

import pandas as pd

RESOURCE_COLUMNS = ["resource_id", "title", "description", "resource_type", "category", "level", "language",
                    "technologies", "tags", "published_at", "collected_at"]
INTERACTION_COLUMNS = ["user_id", "resource_id", "event_type", "value", "dwell_ms", "created_at"]


@dataclass
class Dataset:
    items: pd.DataFrame
    interactions: pd.DataFrame
    prefs: dict[int, dict[str, Any]] = field(default_factory=dict)
    loaded_at: datetime = field(default_factory=lambda: datetime.now(timezone.utc))


class DataSource(Protocol):
    def load(self) -> Dataset: ...
    def register_model(self, record: dict[str, Any], evaluations: list[dict[str, Any]]) -> int: ...
    def list_models(self) -> list[dict[str, Any]]: ...
    def latest_validated(self, model_name: str) -> dict[str, Any] | None: ...
    def get_model(self, model_name: str, version: str) -> dict[str, Any] | None: ...
    def count_models(self) -> int: ...


def _split(v: Any) -> list[str]:
    if v is None or (isinstance(v, float) and pd.isna(v)):
        return []
    if isinstance(v, (list, tuple)):
        return [str(x) for x in v if x]
    return [x for x in str(v).split("|") if x]


def normalize_items(df: pd.DataFrame) -> pd.DataFrame:
    df = df.copy()
    for col in RESOURCE_COLUMNS:
        if col not in df:
            df[col] = None
    df["technologies"] = df["technologies"].map(_split)
    df["tags"] = df["tags"].map(_split)
    df["description"] = df["description"].fillna("")
    df["collected_at"] = pd.to_datetime(df["collected_at"], utc=True, errors="coerce")
    df["published_at"] = pd.to_datetime(df["published_at"], utc=True, errors="coerce")
    df["resource_id"] = df["resource_id"].astype("int64")
    return df[RESOURCE_COLUMNS].reset_index(drop=True)


def normalize_interactions(df: pd.DataFrame) -> pd.DataFrame:
    df = df.copy()
    for col in INTERACTION_COLUMNS:
        if col not in df:
            df[col] = None
    df["created_at"] = pd.to_datetime(df["created_at"], utc=True, errors="coerce")
    df["value"] = pd.to_numeric(df["value"], errors="coerce")
    df["dwell_ms"] = pd.to_numeric(df["dwell_ms"], errors="coerce")
    df = df.dropna(subset=["user_id", "resource_id", "created_at"])
    df["user_id"] = df["user_id"].astype("int64")
    df["resource_id"] = df["resource_id"].astype("int64")
    return df[INTERACTION_COLUMNS].sort_values("created_at").reset_index(drop=True)


class SqlDataSource:
    def __init__(self, url: str):
        from sqlalchemy import create_engine
        self.engine = create_engine(url, pool_pre_ping=True, pool_size=5, max_overflow=5)

    def load(self) -> Dataset:
        from sqlalchemy import text
        with self.engine.connect() as c:
            items = pd.read_sql(text("""
                SELECT r.id AS resource_id, r.title, r.description, r.resource_type, c.name AS category, r.level,
                       r.language, r.published_at, r.collected_at,
                       (SELECT string_agg(t.name, '|') FROM resource_technologies rt
                          JOIN technologies t ON t.id = rt.technology_id WHERE rt.resource_id = r.id) AS technologies,
                       (SELECT string_agg(tag, '|') FROM resource_tags WHERE resource_id = r.id) AS tags
                FROM resources r LEFT JOIN categories c ON c.id = r.category_id
                WHERE r.status = 'ACTIVE'"""), c)
            inter = pd.read_sql(text("""
                SELECT user_id, resource_id, event_type, value, dwell_ms, created_at FROM user_events
                WHERE user_id IS NOT NULL AND resource_id IS NOT NULL
                  AND event_type NOT IN ('IMPRESSION', 'SEARCH')"""), c)
            prefs_df = pd.read_sql(text("""
                SELECT p.user_id, p.level,
                       (SELECT string_agg(t.name, '|') FROM user_preferred_technologies ut
                          JOIN technologies t ON t.id = ut.technology_id WHERE ut.user_id = p.user_id) AS technologies,
                       (SELECT string_agg(language, '|') FROM user_preferred_languages l WHERE l.user_id = p.user_id) AS languages
                FROM user_preferences p"""), c)
        prefs = {int(r.user_id): {"level": r.level, "technologies": _split(r.technologies), "languages": _split(r.languages)}
                 for r in prefs_df.itertuples()}
        return Dataset(normalize_items(items), normalize_interactions(inter), prefs)

    def register_model(self, record: dict[str, Any], evaluations: list[dict[str, Any]]) -> int:
        from sqlalchemy import text
        with self.engine.begin() as c:
            mid = c.execute(text("""
                INSERT INTO model_versions (model_name, version, status, is_default, trained_at, params, metrics,
                    mlflow_run_id, artifact_path, data_snapshot, n_users, n_items, n_interactions, passes_gate,
                    validated_by, validated_at, notes)
                VALUES (:model_name, :version, :status, :is_default, :trained_at, :params, :metrics, :mlflow_run_id,
                    :artifact_path, :data_snapshot, :n_users, :n_items, :n_interactions, :passes_gate,
                    :validated_by, :validated_at, :notes)
                RETURNING id"""), {**record, "params": json.dumps(record.get("params") or {}),
                                   "metrics": json.dumps(record.get("metrics") or {})}).scalar_one()
            if record.get("is_default"):
                c.execute(text("UPDATE model_versions SET is_default = FALSE WHERE model_name = :n AND id <> :id"),
                          {"n": record["model_name"], "id": mid})
            for e in evaluations:
                c.execute(text("""
                    INSERT INTO model_evaluations (model_version_id, k, precision_at_k, recall_at_k, ndcg_at_k, map_at_k,
                        mrr, coverage, diversity, novelty, n_eval_users, split_at)
                    VALUES (:mid, :k, :precision, :recall, :ndcg, :map, :mrr, :coverage, :diversity, :novelty,
                        :n_eval_users, :split_at)"""), {"mid": mid, **e})
        return int(mid)

    def list_models(self) -> list[dict[str, Any]]:
        from sqlalchemy import text
        with self.engine.connect() as c:
            rows = c.execute(text("SELECT id, model_name, version, status, is_default, trained_at, artifact_path "
                                  "FROM model_versions ORDER BY trained_at DESC")).mappings().all()
        return [dict(r) for r in rows]

    def latest_validated(self, model_name: str) -> dict[str, Any] | None:
        from sqlalchemy import text
        with self.engine.connect() as c:
            r = c.execute(text("SELECT id, model_name, version, artifact_path FROM model_versions "
                               "WHERE model_name = :n AND status = 'VALIDATED' ORDER BY trained_at DESC LIMIT 1"),
                          {"n": model_name}).mappings().first()
        return dict(r) if r else None

    def get_model(self, model_name: str, version: str) -> dict[str, Any] | None:
        from sqlalchemy import text
        with self.engine.connect() as c:
            r = c.execute(text("SELECT id, model_name, version, status, artifact_path FROM model_versions "
                               "WHERE model_name = :n AND version = :v"), {"n": model_name, "v": version}).mappings().first()
        return dict(r) if r else None

    def count_models(self) -> int:
        from sqlalchemy import text
        with self.engine.connect() as c:
            return int(c.execute(text("SELECT count(*) FROM model_versions")).scalar_one())


class InMemoryDataSource:
    """Source de données en mémoire (tests et démonstrations hors base)."""

    def __init__(self, items: pd.DataFrame, interactions: pd.DataFrame | None = None,
                 prefs: dict[int, dict[str, Any]] | None = None):
        self.items = normalize_items(items)
        self.interactions = normalize_interactions(interactions if interactions is not None
                                                   else pd.DataFrame(columns=INTERACTION_COLUMNS))
        self.prefs = prefs or {}
        self.models: list[dict[str, Any]] = []
        self.evaluations: dict[int, list[dict[str, Any]]] = {}

    def load(self) -> Dataset:
        return Dataset(self.items.copy(), self.interactions.copy(), dict(self.prefs))

    def register_model(self, record: dict[str, Any], evaluations: list[dict[str, Any]]) -> int:
        mid = len(self.models) + 1
        if record.get("is_default"):
            for m in self.models:
                if m["model_name"] == record["model_name"]:
                    m["is_default"] = False
        self.models.append({**record, "id": mid})
        self.evaluations[mid] = evaluations
        return mid

    def list_models(self) -> list[dict[str, Any]]:
        return sorted(self.models, key=lambda m: m["trained_at"], reverse=True)

    def latest_validated(self, model_name: str) -> dict[str, Any] | None:
        c = [m for m in self.list_models() if m["model_name"] == model_name and m["status"] == "VALIDATED"]
        return c[0] if c else None

    def get_model(self, model_name: str, version: str) -> dict[str, Any] | None:
        return next((m for m in self.models if m["model_name"] == model_name and m["version"] == version), None)

    def count_models(self) -> int:
        return len(self.models)
