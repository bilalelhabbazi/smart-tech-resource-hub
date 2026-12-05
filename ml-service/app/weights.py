"""Pondération des interactions implicites (§6.2).

Ces poids sont des paramètres expérimentaux à calibrer, pas des vérités fixes. Ils sont enregistrés
avec chaque entraînement (MLflow) pour assurer la traçabilité.
"""
from __future__ import annotations

import numpy as np
import pandas as pd

DEFAULT_EVENT_WEIGHTS: dict[str, float] = {
    "VIEW": 1.0,
    "CLICK": 1.0,
    "RECO_CLICK": 1.5,
    "OUTBOUND_CLICK": 2.0,
    "VIDEO_PLAY": 2.0,
    "SHARE": 2.0,
    "FAVORITE": 4.0,
    "UNFAVORITE": -4.0,
    "PROGRESS_START": 3.0,
    "PROGRESS_UPDATE": 1.0,
    "PROGRESS_COMPLETE": 5.0,
    "RATING": 0.0,  # calculé à partir de la note (voir ci-dessous)
    # Lecteur vidéo intégré : temps réellement regardé (heartbeat) et visionnage complet
    "VIDEO_PROGRESS": 0.0,  # calculé à partir des secondes regardées (voir ci-dessous)
    "VIDEO_COMPLETE": 5.0,
    "VIDEO_PAUSE": 0.0,
    "VIDEO_SEEK": 0.0,
    "VIDEO_RATE": 0.0,
    # Lecteur de documentation intégré et explorateur de dépôts
    "DOC_READ": 0.0,  # calculé à partir du défilement et du temps de lecture (voir ci-dessous)
    "REPO_FILE_VIEW": 0.5,
}
SECONDS_PER_POINT = 60.0  # 1 point d'affinité par minute de vidéo regardée
SHORT_VISIT_MS = 5_000
MAX_AFFINITY = 10.0


def event_weight(event_type: str, value: float | None, dwell_ms: float | None,
                 weights: dict[str, float] | None = None) -> float:
    w = (weights or DEFAULT_EVENT_WEIGHTS).get(event_type, 0.0)
    if event_type == "RATING" and value is not None and not np.isnan(value):
        # Note explicite : 5 → +3, 4 → +1.5, 3 → 0, 2 → -1.5, 1 → -3
        return (float(value) - 3.0) * 1.5
    if event_type == "VIDEO_PROGRESS":
        # value = secondes de contenu lues depuis le dernier heartbeat
        if value is None or np.isnan(value):
            return 0.0
        return max(0.0, min(float(value), 600.0)) / SECONDS_PER_POINT
    if event_type == "DOC_READ":
        # value = % de la page atteint par défilement ; dwell_ms = temps de lecture
        pct = 0.0 if value is None or np.isnan(value) else max(0.0, min(float(value), 100.0)) / 100.0
        minutes = 0.0 if dwell_ms is None or np.isnan(dwell_ms) else max(0.0, float(dwell_ms)) / 60_000.0
        return 2.0 * pct + min(minutes / 2.0, 1.0)
    if event_type == "VIEW" and dwell_ms is not None and not np.isnan(dwell_ms) and dwell_ms < SHORT_VISIT_MS:
        # Visite très courte : signal plus faible, mais jamais interprété comme un rejet
        return w * 0.5
    return w


def build_affinity(interactions: pd.DataFrame, weights: dict[str, float] | None = None) -> pd.DataFrame:
    """Agrège les événements en affinité utilisateur–ressource (clippée à [0, MAX_AFFINITY])."""
    if interactions.empty:
        return pd.DataFrame(columns=["user_id", "resource_id", "affinity", "last_at"])
    df = interactions.copy()
    df["w"] = [event_weight(t, v, d, weights) for t, v, d in
               zip(df["event_type"], df.get("value", np.nan), df.get("dwell_ms", np.nan))]
    agg = df.groupby(["user_id", "resource_id"], as_index=False).agg(affinity=("w", "sum"), last_at=("created_at", "max"))
    agg["affinity"] = agg["affinity"].clip(lower=0.0, upper=MAX_AFFINITY)
    return agg[agg["affinity"] > 0].reset_index(drop=True)
