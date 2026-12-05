"""Implicit Feedback — ALS (Hu, Koren & Volinsky, 2008), implémentation NumPy.

Confiance c_ui = 1 + alpha * r_ui ; préférence p_ui = 1 si r_ui > 0. Les nouveaux utilisateurs sont
pris en compte par « fold-in » (résolution des moindres carrés avec les facteurs ressources figés).
"""
from __future__ import annotations

from typing import Any

import numpy as np
import pandas as pd
from scipy import sparse

from ..data import Dataset
from ..weights import build_affinity
from .base import Recommender, user_vector


class ALSModel(Recommender):
    name = "als"
    needs_interactions = True

    def __init__(self, params: dict[str, Any] | None = None):
        # Régularisation forte : catalogue et volume d'interactions réduits au lancement (calibré par recherche
        # en grille sur données de test ; à réajuster quand le volume réel augmente).
        super().__init__({"factors": 16, "regularization": 5.0, "alpha": 2.0, "iterations": 12, "seed": 42,
                          **(params or {})})
        self.item_ids = np.array([], dtype=np.int64)
        self.index: dict[int, int] = {}
        self.Y: np.ndarray | None = None

    def fit(self, ds: Dataset) -> "ALSModel":
        aff = build_affinity(ds.interactions)
        self.item_ids = ds.items["resource_id"].to_numpy(dtype=np.int64)
        self.index = {int(r): i for i, r in enumerate(self.item_ids)}
        aff = aff[aff["resource_id"].isin(self.index.keys())]
        f = int(self.params["factors"])
        rng = np.random.default_rng(int(self.params["seed"]))
        n_items = len(self.item_ids)
        if aff.empty or n_items == 0:
            self.Y = None
            return self
        users = {u: i for i, u in enumerate(sorted(aff["user_id"].unique()))}
        R = sparse.csr_matrix((aff["affinity"].to_numpy(dtype=float),
                               (aff["user_id"].map(users).to_numpy(), aff["resource_id"].map(self.index).to_numpy())),
                              shape=(len(users), n_items))
        alpha, reg = float(self.params["alpha"]), float(self.params["regularization"])
        X = rng.normal(0, 0.01, (len(users), f))
        Y = rng.normal(0, 0.01, (n_items, f))
        Rt = R.T.tocsr()
        for _ in range(int(self.params["iterations"])):
            X = self._solve(R, Y, alpha, reg)
            Y = self._solve(Rt, X, alpha, reg)
        self.Y = Y
        return self

    @staticmethod
    def _solve(R: sparse.csr_matrix, F: np.ndarray, alpha: float, reg: float) -> np.ndarray:
        f = F.shape[1]
        FtF = F.T @ F
        out = np.zeros((R.shape[0], f))
        lam = reg * np.eye(f)
        for u in range(R.shape[0]):
            start, end = R.indptr[u], R.indptr[u + 1]
            idx, r = R.indices[start:end], R.data[start:end]
            if len(idx) == 0:
                continue
            Fi = F[idx]
            c = 1.0 + alpha * r
            A = FtF + (Fi.T * (c - 1.0)) @ Fi + lam
            b = (Fi.T * c).sum(axis=1)
            out[u] = np.linalg.solve(A, b)
        return out

    def fold_in(self, v: np.ndarray) -> np.ndarray | None:
        if self.Y is None or not v.any():
            return None
        idx = np.nonzero(v)[0]
        alpha, reg = float(self.params["alpha"]), float(self.params["regularization"])
        Fi = self.Y[idx]
        c = 1.0 + alpha * v[idx]
        A = self.Y.T @ self.Y + (Fi.T * (c - 1.0)) @ Fi + reg * np.eye(self.Y.shape[1])
        b = (Fi.T * c).sum(axis=1)
        return np.linalg.solve(A, b)

    def score_user(self, user_id, ds, affinity) -> pd.Series:
        if self.Y is None or user_id is None:
            return pd.Series(dtype=float)
        x = self.fold_in(user_vector(affinity, user_id, self.index, len(self.item_ids)))
        if x is None:
            return pd.Series(dtype=float)
        s = pd.Series(self.Y @ x, index=self.item_ids)
        return s[s > 0]

    def score_similar(self, resource_id: int) -> pd.Series:
        j = self.index.get(int(resource_id))
        if self.Y is None or j is None:
            return pd.Series(dtype=float)
        norms = np.linalg.norm(self.Y, axis=1) + 1e-12
        sims = (self.Y @ self.Y[j]) / (norms * norms[j])
        s = pd.Series(sims, index=self.item_ids).drop(index=int(resource_id), errors="ignore")
        return s[s > 0]

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        return "Basé sur l'ensemble de vos interactions"
