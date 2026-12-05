"""Popularité pondérée et tendances (signaux récents)."""
from __future__ import annotations

from datetime import timedelta
from typing import Any

import numpy as np
import pandas as pd

from ..data import Dataset
from ..weights import event_weight
from .base import Recommender


class PopularityModel(Recommender):
    name = "popularity"

    def __init__(self, params: dict[str, Any] | None = None):
        super().__init__({"time_window_days": 30, "half_life_days": 14, **(params or {})})
        self.scores = pd.Series(dtype=float)
        self.ref_time = None

    def _weighted(self, ds: Dataset) -> pd.DataFrame:
        df = ds.interactions
        if df.empty:
            return df.assign(w=[])
        w = [max(0.0, event_weight(t, v, d)) for t, v, d in zip(df["event_type"], df["value"], df["dwell_ms"])]
        return df.assign(w=w)

    def fit(self, ds: Dataset) -> "PopularityModel":
        df = self._weighted(ds)
        active = set(ds.items["resource_id"].astype(int))
        if df.empty:
            self.scores = pd.Series(dtype=float)
            return self
        now = df["created_at"].max()
        self.ref_time = now
        window = df[df["created_at"] >= now - timedelta(days=int(self.params["time_window_days"]))]
        age = (now - window["created_at"]).dt.total_seconds() / 86400.0
        decay = np.power(0.5, age / float(self.params["half_life_days"]))
        s = (window["w"] * decay).groupby(window["resource_id"]).sum()
        self.scores = s[s.index.isin(active)].sort_values(ascending=False)
        return self

    def score_user(self, user_id, ds, affinity) -> pd.Series:
        return self.scores

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        return "Populaire sur la période"


class TrendingModel(PopularityModel):
    """Accélération : volume récent (7 j) rapporté à la moyenne de la fenêtre précédente."""
    name = "trending"

    def __init__(self, params: dict[str, Any] | None = None):
        super().__init__({"recent_days": 7, **(params or {})})

    def fit(self, ds: Dataset) -> "TrendingModel":
        df = self._weighted(ds)
        active = set(ds.items["resource_id"].astype(int))
        if df.empty:
            self.scores = pd.Series(dtype=float)
            return self
        now = df["created_at"].max()
        recent_days = int(self.params["recent_days"])
        window_days = max(int(self.params["time_window_days"]), recent_days * 2)
        recent = df[df["created_at"] >= now - timedelta(days=recent_days)]
        before = df[(df["created_at"] < now - timedelta(days=recent_days)) &
                    (df["created_at"] >= now - timedelta(days=window_days))]
        r = recent.groupby("resource_id")["w"].sum()
        b = before.groupby("resource_id")["w"].sum() * (recent_days / max(1, window_days - recent_days))
        idx = r.index
        growth = (r + 1.0) / (b.reindex(idx).fillna(0.0) + 1.0)
        s = growth * np.log1p(r)
        self.scores = s[s.index.isin(active)].sort_values(ascending=False)
        return self

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        return "En forte progression cette semaine"
