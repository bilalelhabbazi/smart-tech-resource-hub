"""Génère des interactions SYNTHÉTIQUES pour tester le pipeline ML de bout en bout.

⚠️ Ces données (synthetic = TRUE, comptes *@synthetic.sth.local non connectables) servent uniquement à
vérifier l'entraînement, l'évaluation et le mode automatique. Elles ne remplacent pas les interactions réelles
et peuvent être supprimées avec `--purge`.
"""
from __future__ import annotations

import argparse
import random
import uuid
from datetime import datetime, timedelta, timezone

from sqlalchemy import create_engine, text

from ..config import settings

PERSONAS = {
    "data": ["Python", "Machine Learning", "pandas", "scikit-learn", "Deep Learning", "NumPy", "MLflow"],
    "web": ["JavaScript", "React", "TypeScript", "HTML", "CSS", "Node.js"],
    "java": ["Java", "Spring Boot", "Spring Security", "Hibernate", "Maven", "SQL"],
    "devops": ["Docker", "Kubernetes", "CI/CD", "Prometheus", "Grafana", "Terraform"],
    "security": ["Sécurité", "Web", "JWT", "Gouvernance"],
}
EVENTS = [("VIEW", 0.45), ("OUTBOUND_CLICK", 0.25), ("RECO_CLICK", 0.08), ("FAVORITE", 0.08),
          ("RATING", 0.06), ("PROGRESS_START", 0.05), ("PROGRESS_COMPLETE", 0.03)]


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--users", type=int, default=60)
    ap.add_argument("--events", type=int, default=4000)
    ap.add_argument("--days", type=int, default=60)
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--purge", action="store_true")
    a = ap.parse_args()
    rnd = random.Random(a.seed)
    eng = create_engine(settings.database_url)
    with eng.begin() as c:
        if a.purge:
            n = c.execute(text("DELETE FROM user_events WHERE synthetic = TRUE")).rowcount
            c.execute(text("DELETE FROM users WHERE email LIKE '%@synthetic.sth.local'"))
            print(f"{n} événements synthétiques supprimés")
            return
        role = c.execute(text("SELECT id FROM roles WHERE name = 'USER'")).scalar_one()
        rows = c.execute(text("""
            SELECT r.id, coalesce(string_agg(t.name, '|'), '') FROM resources r
            LEFT JOIN resource_technologies rt ON rt.resource_id = r.id
            LEFT JOIN technologies t ON t.id = rt.technology_id
            WHERE r.status = 'ACTIVE' GROUP BY r.id""")).all()
        items = [(rid, set(filter(None, techs.split("|")))) for rid, techs in rows]
        if not items:
            raise SystemExit("Catalogue vide : démarrez le backend pour importer le catalogue initial")
        now = datetime.now(timezone.utc)
        users = []
        for i in range(a.users):
            persona = rnd.choice(list(PERSONAS))
            email = f"user{i:03d}.{persona}@synthetic.sth.local"
            uid = c.execute(text("""
                INSERT INTO users (email, password_hash, display_name, role_id)
                VALUES (:e, '!synthetic-no-login', :n, :r)
                ON CONFLICT (email) DO UPDATE SET display_name = EXCLUDED.display_name RETURNING id"""),
                {"e": email, "n": f"Synthétique {i} ({persona})", "r": role}).scalar_one()
            users.append((uid, persona))
        n = 0
        for _ in range(a.events):
            uid, persona = rnd.choice(users)
            liked = set(PERSONAS[persona])
            # 80 % dans le centre d'intérêt du persona, 20 % exploration
            pool = [r for r, t in items if t & liked] if rnd.random() < 0.8 else [r for r, _ in items]
            rid = rnd.choice(pool or [r for r, _ in items])
            etype = rnd.choices([e for e, _ in EVENTS], weights=[w for _, w in EVENTS])[0]
            at = now - timedelta(days=rnd.random() * a.days)
            value = float(rnd.choice([3, 4, 4, 5, 5])) if etype == "RATING" else None
            dwell = int(rnd.expovariate(1 / 90_000)) if etype == "VIEW" else None
            c.execute(text("""
                INSERT INTO user_events (event_id, user_id, resource_id, event_type, value, dwell_ms, synthetic, created_at)
                VALUES (:id, :u, :r, :t, :v, :d, TRUE, :at)"""),
                {"id": str(uuid.uuid4()), "u": uid, "r": rid, "t": etype, "v": value, "d": dwell, "at": at})
            n += 1
    print(f"{n} événements synthétiques créés pour {len(users)} utilisateurs")


if __name__ == "__main__":
    main()
