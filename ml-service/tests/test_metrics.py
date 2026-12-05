import math

from app.evaluation import (average_precision_at_k, ndcg_at_k, precision_at_k, recall_at_k, reciprocal_rank,
                            temporal_split)


def test_ranking_metrics_on_known_example():
    rec, rel = [1, 2, 3, 4, 5], {2, 5, 9}
    assert precision_at_k(rec, rel, 5) == 2 / 5
    assert recall_at_k(rec, rel, 5) == 2 / 3
    assert reciprocal_rank(rec, rel, 5) == 0.5
    expected_dcg = 1 / math.log2(3) + 1 / math.log2(6)
    expected_idcg = 1 + 1 / math.log2(3) + 1 / math.log2(4)
    assert abs(ndcg_at_k(rec, rel, 5) - expected_dcg / expected_idcg) < 1e-9
    assert abs(average_precision_at_k(rec, rel, 5) - (1 / 2 + 2 / 5) / 3) < 1e-9


def test_perfect_ranking_scores_one():
    assert ndcg_at_k([7, 8], {7, 8}, 2) == 1.0
    assert average_precision_at_k([7, 8], {7, 8}, 2) == 1.0


def test_temporal_split_never_uses_future_for_training(dataset):
    split = temporal_split(dataset, 0.2)
    assert split.split_at is not None
    assert (split.train.interactions["created_at"] < split.split_at).all()
    for u, rel in split.test_relevant.items():
        assert not (rel & split.train_seen[u]), "les items déjà vus en train ne sont pas comptés comme pertinents"
