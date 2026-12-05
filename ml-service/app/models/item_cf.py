"""Collaborative Filtering item-item (k plus proches voisins, similarité cosinus)."""
from __future__ import annotations

from typing import Any

import numpy as np
import pandas as pd
from scipy import sparse
from sklearn.preprocessing import normalize as l2_normalize

from ..data import Dataset
from ..weights import build_affinity
from .base import Recommender, user_vector


class ItemCFModel(Recommender):
    name = "item_cf"
    needs_interactions = True

    def __init__(self, params: dict[str, Any] | None = None):
        super().__init__({"neighbors": 50, "shrinkage": 5.0, **(params or {})})
        self.item_ids = np.array([], dtype=np.int64)
        self.index: dict[int, int] = {}
        self.sim = None

    def fit(self, ds: Dataset) -> "ItemCFModel":
        aff = build_affinity(ds.interactions)
        self.item_ids = ds.items["resource_id"].to_numpy(dtype=np.int64)
        self.index = {int(r): i for i, r in enumerate(self.item_ids)}
        aff = aff[aff["resource_id"].isin(self.index.keys())]
        if aff.empty:
            self.sim = sparse.csr_matrix((len(self.item_ids), len(self.item_ids)))
            return self
        users = {u: i for i, u in enumerate(sorted(aff["user_id"].unique()))}
        rows = aff["user_id"].map(users).to_numpy()
        cols = aff["resource_id"].map(self.index).to_numpy()
        r = sparse.csr_matrix((aff["affinity"].to_numpy(dtype=float), (rows, cols)),
                              shape=(len(users), len(self.item_ids)))
        binary = (r > 0).astype(float)
        co = (binary.T @ binary).toarray()                   # nombre d'utilisateurs en commun
        rn = l2_normalize(r, axis=0)
        sim = (rn.T @ rn).toarray()
        shrink = float(self.params["shrinkage"])
        sim = sim * (co / (co + shrink))                     # pénalise les similarités fondées sur peu d'utilisateurs
        np.fill_diagonal(sim, 0.0)
        k = int(self.params["neighbors"])
        if sim.shape[0] > k:
            thresh = -np.partition(-sim, k - 1, axis=1)[:, k - 1:k]
            sim = np.where(sim >= thresh, sim, 0.0)
        self.sim = sparse.csr_matrix(sim)
        return self

    def score_user(self, user_id, ds, affinity) -> pd.Series:
        if self.sim is None or user_id is None:
            return pd.Series(dtype=float)
        v = user_vector(affinity, user_id, self.index, len(self.item_ids))
        if not v.any():
            return pd.Series(dtype=float)
        scores = np.asarray(self.sim.T @ v).ravel()
        s = pd.Series(scores, index=self.item_ids)
        return s[s > 0]

    def score_similar(self, resource_id: int) -> pd.Series:
        j = self.index.get(int(resource_id))
        if j is None or self.sim is None:
            return pd.Series(dtype=float)
        row = np.asarray(self.sim[j].toarray()).ravel()
        s = pd.Series(row, index=self.item_ids)
        return s[s > 0]

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        return "Apprécié par des utilisateurs aux intérêts proches"
