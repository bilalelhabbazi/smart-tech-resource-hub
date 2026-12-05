import os
import random
import sys
import tempfile
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pandas as pd
import pytest

os.environ.setdefault("MODEL_DIR", tempfile.mkdtemp(prefix="sth-models-"))
os.environ["ML_INTERNAL_TOKEN"] = "test-token"
os.environ.pop("MLFLOW_TRACKING_URI", None)
os.environ["GATE_MIN_EVAL_USERS"] = "5"
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

TOPICS = {
    "python": (["Python", "pandas", "Machine Learning"], "Data & IA"),
    "web": (["JavaScript", "React", "CSS"], "JavaScript"),
    "java": (["Java", "Spring Boot", "SQL"], "Java"),
    "devops": (["Docker", "Kubernetes", "CI/CD"], "Cloud & DevOps"),
}


def make_items(n_per_topic: int = 15) -> pd.DataFrame:
    rows, rid = [], 1
    now = datetime.now(timezone.utc)
    for topic, (techs, cat) in TOPICS.items():
        for i in range(n_per_topic):
            rows.append({"resource_id": rid, "title": f"{topic} tutorial {i} {techs[i % 3]}",
                         "description": f"Learn {' '.join(techs)} step by step, lesson {i}",
                         "resource_type": ["COURSE", "VIDEO", "DOCUMENTATION"][i % 3], "category": cat,
                         "level": ["BEGINNER", "INTERMEDIATE", "ADVANCED"][i % 3], "language": "en" if i % 4 else "fr",
                         "technologies": "|".join(techs[: 1 + i % 3]), "tags": topic,
                         "published_at": now - timedelta(days=30 * i), "collected_at": now - timedelta(days=i)})
            rid += 1
    return pd.DataFrame(rows)


def make_interactions(items: pd.DataFrame, n_users: int = 40, n_events: int = 2500, seed: int = 3) -> pd.DataFrame:
    rnd = random.Random(seed)
    topics = list(TOPICS)
    by_topic = {t: items[items["tags"] == t]["resource_id"].tolist() for t in topics}
    # Au sein d'un sujet, une partie des ressources est nettement plus appréciée (structure exploitable par le CF)
    now = datetime.now(timezone.utc)
    rows = []
    for _ in range(n_events):
        u = rnd.randrange(1, n_users + 1)
        topic = topics[u % len(topics)] if rnd.random() < 0.85 else rnd.choice(topics)
        pool = by_topic[topic]
        rid = pool[min(int(rnd.expovariate(0.25)), len(pool) - 1)]
        etype = rnd.choices(["VIEW", "OUTBOUND_CLICK", "FAVORITE", "RATING", "PROGRESS_COMPLETE"],
                            weights=[50, 25, 10, 8, 7])[0]
        rows.append({"user_id": u, "resource_id": rid, "event_type": etype,
                     "value": float(rnd.choice([4, 5])) if etype == "RATING" else None,
                     "dwell_ms": 60_000 if etype == "VIEW" else None,
                     "created_at": now - timedelta(days=rnd.random() * 60)})
    return pd.DataFrame(rows)


@pytest.fixture(scope="session")
def items():
    return make_items()


@pytest.fixture(scope="session")
def interactions(items):
    return make_interactions(items)


@pytest.fixture()
def dataset(items, interactions):
    from app.data import InMemoryDataSource
    return InMemoryDataSource(items, interactions, {1: {"level": "BEGINNER", "technologies": ["Docker"], "languages": ["en"]}}).load()
