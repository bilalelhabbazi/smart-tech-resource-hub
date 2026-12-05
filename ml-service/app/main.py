"""API FastAPI du service de recommandation (appelée par le backend Spring Boot)."""
from __future__ import annotations

import hmac
import logging
import threading
import time
from contextlib import asynccontextmanager
from typing import Any

from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.concurrency import run_in_threadpool
from fastapi.responses import PlainTextResponse
from prometheus_client import CONTENT_TYPE_LATEST, generate_latest
from pydantic import BaseModel, Field

from .config import settings
from .data import SqlDataSource
from .service import ModelManager

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
log = logging.getLogger("sth.ml")

manager: ModelManager | None = None


def get_manager() -> ModelManager:
    if manager is None:
        raise HTTPException(503, "Service en cours d'initialisation")
    return manager


def set_manager(m: ModelManager) -> None:
    global manager
    manager = m


@asynccontextmanager
async def lifespan(_: FastAPI):
    if manager is None:
        set_manager(ModelManager(SqlDataSource(settings.database_url)))
        threading.Thread(target=_bootstrap_loop, name="bootstrap", daemon=True).start()
    yield


def _bootstrap_loop() -> None:
    """La base peut ne pas être prête (migrations Flyway du backend) : on réessaie jusqu'à réussite."""
    for attempt in range(60):
        try:
            result = manager.bootstrap()
            if result:
                log.info("Baseline initiale enregistrée : %s", result.get("trained"))
            return
        except Exception as exc:  # noqa: BLE001
            log.warning("Bootstrap différé (tentative %d) : %s", attempt + 1, exc)
            time.sleep(10)


app = FastAPI(title="Smart Tech Hub — Recommendation Service", version="1.0.0", lifespan=lifespan)


def internal_auth(x_internal_token: str | None = Header(default=None)) -> None:
    if not x_internal_token or not hmac.compare_digest(x_internal_token, settings.internal_token):
        raise HTTPException(401, "Jeton interne invalide")


class RecommendRequest(BaseModel):
    userId: int | None = None
    slot: str = "FOR_YOU"
    model: str = "content"
    version: str | None = None
    topN: int = Field(default=12, ge=1, le=100)
    resourceId: int | None = None
    technology: str | None = None
    excludeIds: list[int] = Field(default_factory=list)
    params: dict[str, Any] = Field(default_factory=dict)


class TrainRequest(BaseModel):
    models: list[str] = Field(default_factory=list)
    auto_approve: bool = False


@app.get("/health")
def health() -> dict[str, Any]:
    if manager is None:
        return {"status": "STARTING"}
    try:
        return manager.health()
    except Exception as exc:  # noqa: BLE001
        return {"status": "DEGRADED", "error": str(exc)}


@app.get("/metrics", response_class=PlainTextResponse)
def metrics() -> PlainTextResponse:
    return PlainTextResponse(generate_latest(), media_type=CONTENT_TYPE_LATEST)


@app.post("/recommend", dependencies=[Depends(internal_auth)])
def recommend(req: RecommendRequest, m: ModelManager = Depends(get_manager)) -> dict[str, Any]:
    try:
        return m.recommend(slot=req.slot, model=req.model, version=req.version, user_id=req.userId, top_n=req.topN,
                           resource_id=req.resourceId, technology=req.technology, exclude=req.excludeIds,
                           params=req.params)
    except LookupError as exc:
        raise HTTPException(404, str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(400, str(exc)) from exc


@app.post("/train", dependencies=[Depends(internal_auth)])
async def train(req: TrainRequest, m: ModelManager = Depends(get_manager)) -> dict[str, Any]:
    return await run_in_threadpool(m.train, req.models or None, req.auto_approve)


@app.get("/models", dependencies=[Depends(internal_auth)])
def models(m: ModelManager = Depends(get_manager)) -> list[dict[str, Any]]:
    return m.source.list_models()


@app.get("/monitoring/drift", dependencies=[Depends(internal_auth)])
def drift(m: ModelManager = Depends(get_manager)) -> dict[str, Any]:
    return m.drift()


@app.post("/refresh", dependencies=[Depends(internal_auth)])
def refresh(m: ModelManager = Depends(get_manager)) -> dict[str, str]:
    m.invalidate()
    return {"status": "ok"}
