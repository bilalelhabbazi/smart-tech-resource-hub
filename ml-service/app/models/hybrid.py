"""Modèle hybride : combinaison pondérée Content-Based + collaboratif (ALS / item-kNN) + popularité."""
from __future__ import annotations

from typing import Any

import pandas as pd

from ..data import Dataset
from .als import ALSModel
from .base import Recommender, normalize
from .content import ContentModel
from .item_cf import ItemCFModel
from .popularity import PopularityModel

DEFAULT_WEIGHTS = {"content": 0.55, "collab": 0.25, "popularity": 0.20}


class HybridModel(Recommender):
    name = "hybrid"

    def __init__(self, params: dict[str, Any] | None = None):
        super().__init__({"weights": DEFAULT_WEIGHTS, "collab": "als", **(params or {})})
        self.content = ContentModel(self.params.get("content_params"))
        self.collab: Recommender = ALSModel(self.params.get("als_params")) if self.params["collab"] == "als" \
            else ItemCFModel(self.params.get("item_cf_params"))
        self.popularity = PopularityModel(self.params.get("popularity_params"))

    def fit(self, ds: Dataset) -> "HybridModel":
        self.content.fit(ds)
        self.collab.fit(ds)
        self.popularity.fit(ds)
        return self

    def refresh(self, ds: Dataset) -> None:
        self.content.refresh(ds)
        self.popularity.fit(ds)

    def _weights(self, override: dict[str, float] | None) -> dict[str, float]:
        w = dict(self.params.get("weights") or DEFAULT_WEIGHTS)
        if override:
            w.update({k: float(v) for k, v in override.items() if k in DEFAULT_WEIGHTS})
        return w

    def score_user(self, user_id, ds, affinity, weights: dict[str, float] | None = None) -> pd.Series:
        parts = {
            "content": normalize(self.content.score_user(user_id, ds, affinity)),
            "collab": normalize(self.collab.score_user(user_id, ds, affinity)),
            "popularity": normalize(self.popularity.score_user(user_id, ds, affinity)),
        }
        w = self._weights(weights)
        active = {k: w[k] for k, s in parts.items() if not s.empty and w.get(k, 0) > 0}
        if not active:
            return pd.Series(dtype=float)
        total = sum(active.values())
        frame = pd.DataFrame({k: parts[k] for k in active}).fillna(0.0)
        combined = sum(frame[k] * (v / total) for k, v in active.items())
        contrib = frame.mul(pd.Series({k: v / total for k, v in active.items()}), axis=1)
        combined = combined[combined > 0]
        # composante dominante par ressource, pour expliquer la recommandation (thread-safe via attrs)
        combined.attrs["parts"] = contrib.idxmax(axis=1).to_dict()
        return combined

    def score_similar(self, resource_id: int) -> pd.Series:
        c = normalize(self.content.score_similar(resource_id))
        k = normalize(self.collab.score_similar(resource_id))
        if k.empty:
            return c
        frame = pd.DataFrame({"c": c, "k": k}).fillna(0.0)
        return (0.6 * frame["c"] + 0.4 * frame["k"])

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        part = ((context or {}).get("parts") or {}).get(int(resource_id), "content")
        return {"content": self.content, "collab": self.collab, "popularity": self.popularity}[part] \
            .reason(resource_id, user_id, ds)
