"""Entraîne et évalue tous les modèles (utilisé par `make train` et l'orchestrateur)."""
from __future__ import annotations

import argparse
import json

from ..config import settings
from ..data import SqlDataSource
from ..service import ModelManager


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--models", nargs="*", default=None)
    p.add_argument("--auto-approve", action="store_true", help="Valide automatiquement les candidats qui franchissent la porte")
    a = p.parse_args()
    report = ModelManager(SqlDataSource(settings.database_url)).train(a.models, a.auto_approve)
    print(json.dumps(report, indent=2, default=str, ensure_ascii=False))


if __name__ == "__main__":
    main()
