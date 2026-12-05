"""Content-Based Filtering : TF-IDF sur titre, description, technologies, catégorie, tags, type et niveau."""
from __future__ import annotations

from collections import Counter
from typing import Any

import numpy as np
import pandas as pd
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import normalize as l2_normalize

from ..data import Dataset
from .base import Recommender, user_vector


def item_text(row: pd.Series, tech_boost: int = 3) -> str:
    techs = " ".join(t.replace(" ", "_") for t in row["technologies"])
    tags = " ".join(row["tags"]) if isinstance(row["tags"], list) else ""
    parts = [str(row["title"] or ""), str(row["description"] or ""), (techs + " ") * tech_boost,
             str(row["category"] or "").replace(" ", "_"), tags,
             f"type_{row['resource_type']}" if row["resource_type"] else "",
             f"level_{row['level']}" if row["level"] else ""]
    return " ".join(p for p in parts if p)


class ContentModel(Recommender):
    name = "content"

    def __init__(self, params: dict[str, Any] | None = None):
        super().__init__({"tech_boost": 3, "ngram_max": 2, "pref_weight": 1.5, **(params or {})})
        self.vectorizer: TfidfVectorizer | None = None
        self.matrix = None
        self.item_ids: np.ndarray = np.array([], dtype=np.int64)
        self.index: dict[int, int] = {}
        self.item_techs: dict[int, list[str]] = {}
        self.item_level: dict[int, str | None] = {}

    def fit(self, ds: Dataset) -> "ContentModel":
        texts = [item_text(r, self.params["tech_boost"]) for _, r in ds.items.iterrows()]
        self.vectorizer = TfidfVectorizer(strip_accents="unicode", lowercase=True, sublinear_tf=True,
                                          ngram_range=(1, int(self.params["ngram_max"])), min_df=1, max_features=50_000)
        if texts:
            self.vectorizer.fit(texts)
        self._index_items(ds)
        return self

    def refresh(self, ds: Dataset) -> None:
        if self.vectorizer is not None:
            self._index_items(ds)

    def _index_items(self, ds: Dataset) -> None:
        self.item_ids = ds.items["resource_id"].to_numpy(dtype=np.int64)
        self.index = {int(r): i for i, r in enumerate(self.item_ids)}
        self.item_techs = {int(r): list(t) for r, t in zip(ds.items["resource_id"], ds.items["technologies"])}
        self.item_level = {int(r): lv for r, lv in zip(ds.items["resource_id"], ds.items["level"])}
        if len(self.item_ids) == 0 or not hasattr(self.vectorizer, "vocabulary_"):
            self.matrix = None
            return
        texts = [item_text(r, self.params["tech_boost"]) for _, r in ds.items.iterrows()]
        self.matrix = l2_normalize(self.vectorizer.transform(texts))

    def profile(self, user_id: int | None, ds: Dataset, affinity: pd.DataFrame) -> np.ndarray | None:
        if self.matrix is None:
            return None
        v = user_vector(affinity, user_id, self.index, len(self.item_ids))
        prof = self.matrix.T @ v if v.any() else np.zeros(self.matrix.shape[1])
        prefs = ds.prefs.get(int(user_id)) if user_id is not None else None
        if prefs and prefs.get("technologies"):
            pref_text = " ".join(t.replace(" ", "_") for t in prefs["technologies"]) * 1
            pv = l2_normalize(self.vectorizer.transform([pref_text * self.params["tech_boost"]])).toarray().ravel()
            weight = self.params["pref_weight"] * (1.0 if v.any() else 3.0)   # démarrage à froid : préférences dominantes
            norm = np.linalg.norm(prof)
            prof = (prof / norm if norm > 0 else prof) + weight * pv
        norm = np.linalg.norm(prof)
        return prof / norm if norm > 0 else None

    def score_user(self, user_id, ds, affinity) -> pd.Series:
        prof = self.profile(user_id, ds, affinity)
        if prof is None:
            return pd.Series(dtype=float)
        scores = np.asarray(self.matrix @ prof).ravel()
        s = pd.Series(scores, index=self.item_ids)
        level = (ds.prefs.get(int(user_id)) or {}).get("level") if user_id is not None else None
        if level:
            boost = np.array([1.15 if self.item_level.get(int(i)) == level else 1.0 for i in self.item_ids])
            s = s * boost
        return s[s > 0]

    def score_similar(self, resource_id: int) -> pd.Series:
        j = self.index.get(int(resource_id))
        if j is None or self.matrix is None:
            return pd.Series(dtype=float)
        sims = np.asarray((self.matrix @ self.matrix[j].T).toarray()).ravel()
        s = pd.Series(sims, index=self.item_ids).drop(index=int(resource_id), errors="ignore")
        return s[s > 0]

    def item_similarity(self, ids: list[int]) -> np.ndarray:
        """Matrice de similarité cosinus entre ressources (utilisée pour la diversité / MMR)."""
        rows = [self.index[i] for i in ids if i in self.index]
        if self.matrix is None or len(rows) != len(ids):
            return np.eye(len(ids))
        sub = self.matrix[rows]
        return np.asarray((sub @ sub.T).toarray())

    def reason(self, resource_id, user_id, ds, context=None) -> str:
        techs = self.item_techs.get(int(resource_id), [])
        prefs = ds.prefs.get(int(user_id), {}) if user_id is not None else {}
        liked = Counter()
        if user_id is not None:
            for t in prefs.get("technologies", []):
                liked[t] += 2
        common = [t for t in techs if t in liked]
        if common:
            return "Correspond à vos intérêts : " + ", ".join(common[:3])
        return "Proche de vos consultations" + (f" ({', '.join(techs[:2])})" if techs else "")
