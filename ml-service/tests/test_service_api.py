import pytest
from fastapi.testclient import TestClient

from app.data import InMemoryDataSource
from app.service import ModelManager

H = {"X-Internal-Token": "test-token"}


@pytest.fixture()
def manager(items, interactions):
    src = InMemoryDataSource(items, interactions, {1: {"level": "BEGINNER", "technologies": ["Docker"], "languages": []}})
    return ModelManager(src)


@pytest.fixture()
def client(manager):
    from app import main
    main.set_manager(manager)
    return TestClient(main.app)


def test_bootstrap_registers_validated_default_content(manager):
    report = manager.bootstrap()
    statuses = {t["model"]: t["status"] for t in report["trained"]}
    assert statuses["content"] == "VALIDATED"
    assert manager.source.latest_validated("content")["is_default"] is True
    assert manager.bootstrap() is None, "ne s'exécute qu'une fois (registre non vide)"


def test_train_registers_candidates_with_evaluations(manager):
    report = manager.train(["als", "item_cf", "hybrid"])
    names = [t["model"] for t in report["trained"]]
    assert names[0] == "popularity" and {"als", "item_cf", "hybrid"} <= set(names)
    for t in report["trained"]:
        assert "error" not in t, t
        assert t["status"] == "CANDIDATE"
        assert len(manager.source.evaluations[t["id"]]) == 3     # K = 5, 10, 20
    assert report["baseline_ndcg10"] is not None


def test_auto_approve_only_validates_models_passing_gate(manager):
    report = manager.train(["als"], auto_approve=True)
    for t in report["trained"]:
        assert (t["status"] == "VALIDATED") == t["passes_gate"]


def test_api_requires_internal_token(client):
    assert client.post("/recommend", json={"slot": "POPULAR", "model": "popularity"}).status_code == 401


def test_api_recommend_slots(client, manager):
    manager.train(["als"], auto_approve=False)
    version = manager.source.list_models()[0]["version"]
    cases = [
        {"slot": "POPULAR", "model": "popularity"},
        {"slot": "TRENDING", "model": "trending"},
        {"slot": "FOR_YOU", "model": "content", "userId": 1},
        {"slot": "FOR_YOU", "model": "hybrid", "userId": 4, "params": {"weights": {"content": 0.3, "collab": 0.5, "popularity": 0.2}}},
        {"slot": "FOR_YOU", "model": "als", "version": version, "userId": 4},
        {"slot": "SIMILAR", "model": "content", "resourceId": 3},
        {"slot": "BY_TECHNOLOGY", "model": "popularity", "technology": "react"},
    ]
    for body in cases:
        r = client.post("/recommend", json={"topN": 8, **body}, headers=H)
        assert r.status_code == 200, (body, r.text)
        data = r.json()
        assert data["items"], body
        ids = [i["resourceId"] for i in data["items"]]
        assert len(ids) == len(set(ids))
        if body["slot"] == "SIMILAR":
            assert 3 not in ids


def test_api_excludes_ids_and_reports_reasons(client):
    r = client.post("/recommend", json={"slot": "FOR_YOU", "model": "content", "userId": 1, "topN": 5,
                                        "excludeIds": [46, 47, 48]}, headers=H).json()
    assert not {46, 47, 48} & {i["resourceId"] for i in r["items"]}
    assert all(i["reason"] for i in r["items"])


def test_unknown_trained_model_version_returns_404(client):
    r = client.post("/recommend", json={"slot": "FOR_YOU", "model": "als", "userId": 4}, headers=H)
    assert r.status_code == 404


def test_health_metrics_and_drift(client):
    assert client.get("/health").json()["status"] == "UP"
    assert "sth_ml_inference_seconds" in client.get("/metrics").text
    d = client.get("/monitoring/drift", headers=H).json()
    assert d["psi"] is not None and d["psi"] >= 0
