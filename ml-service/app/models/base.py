"""Interface commune des modèles de recommandation."""
from __future__ import annotations

from typing import Any

import numpy as np
import pandas as pd

from ..data import Dataset


class Recommender:
    """Un modèle produit des scores alignés sur les identifiants de ressources (pd.Series)."""

    name: str = "base"
    needs_interactions: bool = False

    def __init__(self, params: dict[str, Any] | None = None):
        self.params = dict(params or {})

    def fit(self, ds: Dataset) -> "Recommender":
        raise NotImplementedError

    def refresh(self, ds: Dataset) -> None:
        """Mise à jour légère avec les données courantes (nouvelles ressources / interactions), sans réentraîner."""

    def score_user(self, user_id: int | None, ds: Dataset, affinity: pd.DataFrame) -> pd.Series:
        return pd.Series(dtype=float)

    def score_similar(self, resource_id: int) -> pd.Series:
        return pd.Series(dtype=float)

    def reason(self, resource_id: int, user_id: int | None, ds: Dataset, context: dict | None = None) -> str:
        return ""

    def info(self) -> dict[str, Any]:
        return {"name": self.name, "params": self.params}


def normalize(s: pd.Series) -> pd.Series:
    """Normalise des scores positifs dans [0, 1] (division par le max)."""
    if s is None or s.empty:
        return pd.Series(dtype=float)
    s = s.clip(lower=0).astype(float)
    m = float(s.max())
    return s / m if m > 0 else s * 0.0


def user_vector(affinity: pd.DataFrame, user_id: int | None, index: dict[int, int], n_items: int) -> np.ndarray:
    v = np.zeros(n_items, dtype=np.float64)
    if user_id is None or affinity.empty:
        return v
    rows = affinity[affinity["user_id"] == user_id]
    for rid, a in zip(rows["resource_id"], rows["affinity"]):
        j = index.get(int(rid))
        if j is not None:
            v[j] = float(a)
    return v
