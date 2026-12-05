"""Évaluation offline (§6.1) avec séparation temporelle train/test.

Métriques de classement : Precision@K, Recall@K, NDCG@K, MAP@K, MRR.
Métriques de variété : couverture du catalogue, diversité intra-liste, nouveauté.
"""
from __future__ import annotations

import math
from dataclasses import dataclass
from typing import Callable

import numpy as np
import pandas as pd

from .data import Dataset
from .models.base import Recommender
from .models.content import ContentModel
from .weights import build_affinity


@dataclass
class Split:
    train: Dataset
    test_relevant: dict[int, set[int]]
    train_seen: dict[int, set[int]]
    split_at: pd.Timestamp | None


def temporal_split(ds: Dataset, test_ratio: float = 0.2) -> Split:
    """Les événements postérieurs au quantile (1 - test_ratio) des dates servent de test : jamais de futur pour prédire le passé."""
    inter = ds.interactions.sort_values("created_at")
    if len(inter) < 10:
        return Split(ds, {}, {}, None)
    split_at = inter["created_at"].quantile(1 - test_ratio)
    train_i = inter[inter["created_at"] < split_at]
    test_i = inter[inter["created_at"] >= split_at]
    train_aff = build_affinity(train_i)
    test_aff = build_affinity(test_i)
    seen = train_aff.groupby("user_id")["resource_id"].apply(lambda x: set(map(int, x))).to_dict()
    relevant: dict[int, set[int]] = {}
    for u, grp in test_aff.groupby("user_id"):
        rel = set(map(int, grp["resource_id"])) - seen.get(u, set())
        if rel and u in seen:                       # utilisateurs connus au moment du split
            relevant[int(u)] = rel
    train = Dataset(ds.items, train_i.reset_index(drop=True), ds.prefs)
    return Split(train, relevant, {int(k): v for k, v in seen.items()}, split_at)


def precision_at_k(rec: list[int], rel: set[int], k: int) -> float:
    return sum(1 for i in rec[:k] if i in rel) / k


def recall_at_k(rec: list[int], rel: set[int], k: int) -> float:
    return sum(1 for i in rec[:k] if i in rel) / len(rel) if rel else 0.0


def ndcg_at_k(rec: list[int], rel: set[int], k: int) -> float:
    dcg = sum(1.0 / math.log2(i + 2) for i, r in enumerate(rec[:k]) if r in rel)
    idcg = sum(1.0 / math.log2(i + 2) for i in range(min(len(rel), k)))
    return dcg / idcg if idcg > 0 else 0.0


def average_precision_at_k(rec: list[int], rel: set[int], k: int) -> float:
    hits, score = 0, 0.0
    for i, r in enumerate(rec[:k]):
        if r in rel:
            hits += 1
            score += hits / (i + 1)
    return score / min(len(rel), k) if rel else 0.0


def reciprocal_rank(rec: list[int], rel: set[int], k: int) -> float:
    for i, r in enumerate(rec[:k]):
        if r in rel:
            return 1.0 / (i + 1)
    return 0.0


def evaluate(model_factory: Callable[[], Recommender], ds: Dataset, ks: tuple[int, ...] = (5, 10, 20),
             test_ratio: float = 0.2) -> tuple[list[dict], Split]:
    split = temporal_split(ds, test_ratio)
    split_at = split.split_at.to_pydatetime() if split.split_at is not None else None
    if not split.test_relevant:
        return [{"k": k, "precision": None, "recall": None, "ndcg": None, "map": None, "mrr": None,
                 "coverage": None, "diversity": None, "novelty": None, "n_eval_users": 0, "split_at": split_at}
                for k in ks], split

    model = model_factory().fit(split.train)
    train_aff = build_affinity(split.train.interactions)
    kmax = max(ks)
    recs: dict[int, list[int]] = {}
    for u in split.test_relevant:
        s = model.score_user(u, split.train, train_aff)
        if s is None or s.empty:
            recs[u] = []
            continue
        s = s[~s.index.isin(list(split.train_seen.get(u, set())))]
        recs[u] = [int(i) for i in s.sort_values(ascending=False).head(kmax).index]

    # Popularité (part des interactions d'entraînement) pour la nouveauté
    pop = train_aff.groupby("resource_id")["user_id"].nunique()
    n_users = max(1, train_aff["user_id"].nunique())
    n_catalog = max(1, len(ds.items))
    index = ContentModel().fit(ds)

    out = []
    for k in ks:
        p, r, n, m, rr, nov, div = [], [], [], [], [], [], []
        covered: set[int] = set()
        for u, rel in split.test_relevant.items():
            rec = recs.get(u, [])
            p.append(precision_at_k(rec, rel, k))
            r.append(recall_at_k(rec, rel, k))
            n.append(ndcg_at_k(rec, rel, k))
            m.append(average_precision_at_k(rec, rel, k))
            rr.append(reciprocal_rank(rec, rel, k))
            top = rec[:k]
            covered.update(top)
            if top:
                nov.append(float(np.mean([-math.log2((pop.get(i, 0) + 1) / (n_users + 1)) for i in top])))
            if len(top) > 1:
                sim = index.item_similarity(top)
                iu = np.triu_indices(len(top), 1)
                div.append(float(1.0 - sim[iu].mean()))
        out.append({"k": k, "precision": float(np.mean(p)), "recall": float(np.mean(r)), "ndcg": float(np.mean(n)),
                    "map": float(np.mean(m)), "mrr": float(np.mean(rr)), "coverage": len(covered) / n_catalog,
                    "diversity": float(np.mean(div)) if div else None,
                    "novelty": float(np.mean(nov)) if nov else None,
                    "n_eval_users": len(split.test_relevant), "split_at": split_at})
    return out, split
