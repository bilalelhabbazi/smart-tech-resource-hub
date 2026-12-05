"""Reclassement (§5.2) : fraîcheur, préférences, diversité (MMR), exclusions et seuil minimal."""
from __future__ import annotations

from datetime import datetime, timezone

import numpy as np
import pandas as pd

from .models.base import normalize
from .models.content import ContentModel


def freshness_scores(items: pd.DataFrame, ids: list[int], half_life_days: float = 180.0) -> np.ndarray:
    now = datetime.now(timezone.utc)
    sub = items.set_index("resource_id").reindex(ids)
    dates = sub["published_at"].fillna(sub["collected_at"])
    age = (now - dates).dt.total_seconds().fillna(365 * 86400 * 5) / 86400.0
    return np.power(0.5, age.to_numpy(dtype=float) / half_life_days)


def mmr(ids: list[int], relevance: np.ndarray, sim: np.ndarray, k: int, lam: float) -> list[int]:
    """Maximal Marginal Relevance : lam=0 → pertinence pure ; lam=1 → diversité maximale."""
    if not ids:
        return []
    selected: list[int] = []
    remaining = list(range(len(ids)))
    while remaining and len(selected) < k:
        if not selected:
            best = max(remaining, key=lambda i: relevance[i])
        else:
            best = max(remaining, key=lambda i: (1 - lam) * relevance[i] - lam * max(sim[i, j] for j in selected))
        selected.append(best)
        remaining.remove(best)
    return [ids[i] for i in selected]


def rerank(scores: pd.Series, items: pd.DataFrame, index: ContentModel | None, top_n: int, *,
           exclude: set[int] | None = None, technology: str | None = None, diversity: float = 0.3,
           freshness: float = 0.1, min_score: float = 0.0, languages: list[str] | None = None,
           pool_factor: int = 5) -> list[tuple[int, float]]:
    if scores is None or scores.empty:
        return []
    s = scores.copy()
    s.index = s.index.astype("int64")
    active = set(items["resource_id"].astype(int))
    s = s[s.index.isin(active)]
    if exclude:
        s = s[~s.index.isin(list(exclude))]
    if technology:
        t = technology.strip().lower()
        ok = {int(r) for r, techs in zip(items["resource_id"], items["technologies"])
              if any(x.lower() == t or x.lower().replace(" ", "-").replace(".", "-") == t for x in techs)}
        s = s[s.index.isin(ok)]
    if s.empty:
        return []
    s = normalize(s)
    if languages:
        lang = items.set_index("resource_id")["language"].reindex(s.index)
        s = s * np.where(lang.isin(languages), 1.1, 1.0)
        s = normalize(s)
    pool = s.sort_values(ascending=False).head(max(top_n * pool_factor, top_n))
    ids = [int(i) for i in pool.index]
    rel = pool.to_numpy(dtype=float)
    if freshness > 0:
        rel = (1 - freshness) * rel + freshness * freshness_scores(items, ids)
    if diversity > 0 and index is not None and len(ids) > 1:
        order = mmr(ids, rel, index.item_similarity(ids), top_n, diversity)
    else:
        order = [ids[i] for i in np.argsort(-rel)[:top_n]]
    by_id = dict(zip(ids, rel))
    return [(i, float(by_id[i])) for i in order if by_id[i] >= min_score]
