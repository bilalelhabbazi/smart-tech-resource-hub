"""Orchestration Prefect (§6.3 / §6.4) : réentraînement planifié ou déclenché par seuil, vérification des liens
et contrôle de dérive. Chaque flow est rejouable et journalisé dans l'UI Prefect (http://localhost:4200)."""
from __future__ import annotations

import os

import httpx
from prefect import flow, get_run_logger, task

ML = os.getenv("ML_SERVICE_URL", "http://ml-service:8000")
BACKEND = os.getenv("BACKEND_URL", "http://backend:8080")
HEADERS = {"X-Internal-Token": os.getenv("ML_INTERNAL_TOKEN", "change-me-internal")}
MIN_NEW_EVENTS = int(os.getenv("RETRAIN_MIN_NEW_EVENTS", "200"))
STATE_FILE = os.getenv("STATE_FILE", "/tmp/sth_last_trained_interactions")


@task(retries=3, retry_delay_seconds=30)
def data_stats() -> dict:
    r = httpx.get(f"{BACKEND}/api/internal/data-stats", headers=HEADERS, timeout=30)
    r.raise_for_status()
    return r.json()


@task(retries=1, retry_delay_seconds=60, timeout_seconds=3600)
def train(models: list[str] | None, auto_approve: bool) -> dict:
    r = httpx.post(f"{ML}/train", json={"models": models or [], "auto_approve": auto_approve},
                   headers=HEADERS, timeout=3600)
    r.raise_for_status()
    return r.json()


@task(retries=2, retry_delay_seconds=15)
def notify_backend() -> None:
    httpx.post(f"{BACKEND}/api/internal/models/refreshed", headers=HEADERS, timeout=30).raise_for_status()
    httpx.post(f"{ML}/refresh", headers=HEADERS, timeout=30).raise_for_status()


def _last_count() -> int:
    try:
        return int(open(STATE_FILE).read().strip())
    except (OSError, ValueError):
        return 0


@flow(name="retrain-recommenders", log_prints=True)
def retrain(force: bool = False, auto_approve: bool = True, models: list[str] | None = None) -> dict:
    """Réentraîne si le volume de nouvelles interactions dépasse le seuil (ou si force=True).

    Les candidats sont évalués et comparés à la baseline ; seuls ceux qui franchissent la porte de qualité
    sont validés automatiquement (auto_approve). Le mode AUTOMATIQUE du backend ne choisira jamais un candidat
    non validé, et revient au modèle par défaut en cas d'échec.
    """
    logger = get_run_logger()
    stats = data_stats()
    new_events = stats["interactions"] - _last_count()
    if not force and new_events < MIN_NEW_EVENTS:
        logger.info("Seulement %s nouvelles interactions (< %s) : pas de réentraînement", new_events, MIN_NEW_EVENTS)
        return {"skipped": True, "new_events": new_events}
    if not stats.get("collaborativeReady") and models is None:
        models = ["content", "hybrid"]          # démarrage à froid : pas de modèle purement collaboratif
        logger.info("Volume insuffisant pour le collaboratif : entraînement de %s", models)
    report = train(models, auto_approve)
    for t in report.get("trained", []):
        logger.info("%s %s → %s (gate=%s, ndcg@10=%s)", t.get("model"), t.get("version"), t.get("status"),
                    t.get("passes_gate"), t.get("ndcg10"))
    notify_backend()
    with open(STATE_FILE, "w") as f:
        f.write(str(stats["interactions"]))
    return report


@flow(name="link-check")
def link_check(batch: int = 200) -> dict:
    r = httpx.post(f"{BACKEND}/api/internal/link-check", params={"batch": batch}, headers=HEADERS, timeout=1800)
    r.raise_for_status()
    get_run_logger().info("Vérification des liens : %s", r.json())
    return r.json()


@flow(name="drift-monitor")
def drift_monitor(alert_psi: float = 0.25) -> dict:
    r = httpx.get(f"{ML}/monitoring/drift", headers=HEADERS, timeout=60)
    r.raise_for_status()
    d = r.json()
    logger = get_run_logger()
    if d.get("psi") is not None and d["psi"] >= alert_psi:
        logger.warning("Dérive forte détectée (PSI=%.3f) : réentraînement forcé", d["psi"])
        retrain(force=True)
    else:
        logger.info("Dérive : %s", d)
    return d


if __name__ == "__main__":
    # Déploiements planifiés servis par ce worker (process local, sans pool externe)
    from prefect import serve

    serve(
        retrain.to_deployment(name="retrain-every-6h", cron="0 */6 * * *"),
        link_check.to_deployment(name="link-check-nightly", cron="30 2 * * *"),
        drift_monitor.to_deployment(name="drift-daily", cron="0 7 * * *"),
    )
