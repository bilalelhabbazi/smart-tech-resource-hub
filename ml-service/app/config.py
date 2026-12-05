"""Configuration du service ML (variables d'environnement)."""
from __future__ import annotations

import os
from dataclasses import dataclass, field


def _bool(name: str, default: bool) -> bool:
    return os.getenv(name, str(default)).strip().lower() in {"1", "true", "yes", "on"}


@dataclass(frozen=True)
class Settings:
    database_url: str = os.getenv("DATABASE_URL", "postgresql+psycopg://sth:sth_dev_password@localhost:5432/sth")
    model_dir: str = os.getenv("MODEL_DIR", "./models")
    mlflow_tracking_uri: str | None = os.getenv("MLFLOW_TRACKING_URI") or None
    mlflow_experiment: str = os.getenv("MLFLOW_EXPERIMENT", "sth-recommenders")
    internal_token: str = os.getenv("ML_INTERNAL_TOKEN", "change-me-internal")
    # Données « live » : catalogue et interactions rechargés périodiquement (secondes)
    data_ttl_s: int = int(os.getenv("DATA_TTL_S", "60"))
    heuristic_ttl_s: int = int(os.getenv("HEURISTIC_TTL_S", "300"))
    # Démarrage à froid : enregistre une baseline Content-Based validée si le registre est vide
    bootstrap_baseline: bool = _bool("BOOTSTRAP_BASELINE", True)
    # Porte de qualité : un candidat doit atteindre au moins (1 - tolérance) × NDCG@10 de la baseline popularité
    gate_tolerance: float = float(os.getenv("GATE_TOLERANCE", "0.05"))
    gate_min_eval_users: int = int(os.getenv("GATE_MIN_EVAL_USERS", "10"))
    eval_ks: tuple[int, ...] = field(default=(5, 10, 20))
    test_ratio: float = float(os.getenv("TEST_RATIO", "0.2"))


settings = Settings()
