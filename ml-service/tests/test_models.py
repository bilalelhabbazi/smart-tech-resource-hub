import pandas as pd
import pytest

from app.evaluation import evaluate
from app.models import ALSModel, ContentModel, HybridModel, ItemCFModel, PopularityModel, TrendingModel
from app.rerank import mmr, rerank
from app.weights import build_affinity, event_weight


def topic_of(items, rid):
    return items.set_index("resource_id").loc[rid, "tags"]


def test_weights_short_visit_is_weaker_not_negative():
    assert event_weight("VIEW", None, 1000) == 0.5
    assert event_weight("RATING", 5, None) > 0 > event_weight("RATING", 1, None)


def test_doc_reading_weight_uses_scroll_and_time():
    assert event_weight("DOC_READ", 100.0, 120_000) == 3.0
    assert event_weight("DOC_READ", 50.0, 0) == 1.0
    assert event_weight("DOC_READ", None, None) == 0.0


def test_video_watch_time_drives_affinity():
    import pandas as pd
    from datetime import datetime, timezone
    now = datetime.now(timezone.utc)
    df = pd.DataFrame([
        {"user_id": 1, "resource_id": 10, "event_type": "VIDEO_PROGRESS", "value": 15.0, "dwell_ms": None, "created_at": now},
        {"user_id": 1, "resource_id": 10, "event_type": "VIDEO_PROGRESS", "value": 15.0, "dwell_ms": None, "created_at": now},
        {"user_id": 1, "resource_id": 10, "event_type": "VIDEO_PAUSE", "value": None, "dwell_ms": None, "created_at": now},
        {"user_id": 1, "resource_id": 11, "event_type": "VIDEO_PROGRESS", "value": 300.0, "dwell_ms": None, "created_at": now},
        {"user_id": 1, "resource_id": 11, "event_type": "VIDEO_COMPLETE", "value": None, "dwell_ms": None, "created_at": now},
    ])
    aff = build_affinity(df).set_index("resource_id")["affinity"]
    assert aff[10] == 0.5          # 30 s regardées = 0,5 point ; la pause ne compte pas
    assert aff[11] == 10.0         # 5 min + vidéo terminée, plafonné à MAX_AFFINITY


def test_content_similar_stays_in_topic(dataset):
    m = ContentModel().fit(dataset)
    sims = m.score_similar(1).sort_values(ascending=False).head(5)
    topics = [dataset.items.set_index("resource_id").loc[i, "tags"] for i in sims.index]
    assert topics.count(["python"]) >= 4


def test_content_cold_start_uses_declared_preferences(dataset):
    m = ContentModel().fit(dataset)
    empty = build_affinity(dataset.interactions.iloc[0:0])
    top = m.score_user(1, dataset, empty).sort_values(ascending=False).head(5)
    assert all("Docker" in dataset.items.set_index("resource_id").loc[i, "technologies"] for i in top.index)


@pytest.mark.parametrize("cls", [ItemCFModel, ALSModel, HybridModel])
def test_collaborative_models_return_in_topic_items(cls, dataset):
    aff = build_affinity(dataset.interactions)
    m = cls().fit(dataset)
    user = 4  # persona « python » (u % 4 == 0)
    top = m.score_user(user, dataset, aff).sort_values(ascending=False).head(10)
    assert len(top) > 0
    tags = [dataset.items.set_index("resource_id").loc[i, "tags"][0] for i in top.index]
    assert tags.count("python") >= 6


def test_popularity_and_trending(dataset):
    p = PopularityModel().fit(dataset)
    t = TrendingModel().fit(dataset)
    assert not p.scores.empty and not t.scores.empty
    assert p.scores.is_monotonic_decreasing


def test_evaluation_collaborative_beats_random_baseline(dataset):
    evals, _ = evaluate(lambda: ALSModel(), dataset)
    e10 = next(e for e in evals if e["k"] == 10)
    assert e10["n_eval_users"] > 10
    # aléatoire ≈ 10 / 60 ressources : ALS doit faire nettement mieux
    assert e10["recall"] > 0.35
    assert 0 <= e10["coverage"] <= 1


def test_mmr_diversifies():
    import numpy as np
    sim = np.array([[1, .99, 0], [.99, 1, 0], [0, 0, 1]])
    assert mmr([10, 11, 12], np.array([1.0, .95, .5]), sim, 2, 0.7) == [10, 12]
    assert mmr([10, 11, 12], np.array([1.0, .95, .5]), sim, 2, 0.0) == [10, 11]


def test_rerank_filters_exclusions_and_technology(dataset):
    idx = ContentModel().fit(dataset)
    scores = pd.Series(1.0, index=dataset.items["resource_id"])
    out = rerank(scores, dataset.items, idx, 10, exclude={1, 2}, technology="docker")
    ids = [i for i, _ in out]
    assert 1 not in ids and 2 not in ids and len(ids) > 0
    assert all("Docker" in dataset.items.set_index("resource_id").loc[i, "technologies"] for i in ids)
