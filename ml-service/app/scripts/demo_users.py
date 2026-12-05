"""Crée des UTILISATEURS DÉMO aux profils bien distincts, avec un historique d'interactions cohérent.

But : faire fonctionner (et démontrer) les modèles collaboratifs (item-kNN, ALS, hybride) qui ont besoin de
plusieurs utilisateurs aux goûts proches, tout en gardant des profils très différents d'un métier à l'autre.

* 12 profils (métiers contrastés) × 1 compte « vitrine » + 5 comptes de cohorte = 72 comptes.
* Chaque profil a : un métier, un niveau, des langues, des types de ressources préférés (vidéos, docs, dépôts,
  certifications…), une intensité d'usage, et ne consomme que les sous-domaines de son métier (+ un petit
  « pont » (8 %) vers un métier voisin, comme dans la réalité : un Data Scientist lit un peu de MLOps).
* Dans une cohorte, les ressources ont une popularité commune (loi de Zipf) : les membres partagent des
  ressources → cooccurrences exploitables par le filtrage collaboratif.
* Les interactions suivent l'entonnoir réel de la plateforme : VIEW → lecture vidéo (heartbeats
  VIDEO_PROGRESS, VIDEO_COMPLETE), lecture de documentation (DOC_READ), exploration de dépôt
  (REPO_FILE_VIEW), ouverture de la source (OUTBOUND_CLICK), favoris, notes, progression, recherches.

Traçabilité : comptes `prenom.nom@demo.sth.local`, événements `synthetic = TRUE`. Tout est supprimable :

    python -m app.scripts.demo_users            # (re)crée les comptes démo (idempotent)
    python -m app.scripts.demo_users --purge    # supprime comptes + interactions démo

Mot de passe de tous les comptes démo : Demo@2026
"""
from __future__ import annotations

import argparse
import json
import math
import random
import uuid
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone

from sqlalchemy import create_engine, text

from ..config import settings

DOMAIN = "demo.sth.local"
PASSWORD = "Demo@2026"
# bcrypt (coût 12, préfixe $2a$) de « Demo@2026 » — compatible BCryptPasswordEncoder du backend
PASSWORD_HASH = "$2a$12$2gsTS5I54Y/zNT23Ub6dK.Wm8Oqc9eYKTjb.X.5ydGH2Af0.EjCoK"

R = "REPOSITORY"; V = "VIDEO"; D = "DOCUMENTATION"; CO = "COURSE"; CE = "CERTIFICATION"

# Profils : (clé, vitrine, métier (slug), niveau, langues, préférences de type, intensité, pont, recherches, objectif)
PERSONAS = [
    dict(key="datasci", lead=("Yassine", "Benali"), career="data-scientist", level="INTERMEDIATE", langs=["fr", "en"],
         types={V: 3.0, CO: 2.0, D: 1.2, R: 1.0}, intensity=1.0, bridge="mlops-engineer",
         queries=["pandas groupby", "random forest", "deep learning pytorch", "statistiques tests", "scikit-learn pipeline"],
         goal="Devenir Data Scientist : modèles prédictifs, évaluation et visualisation."),
    dict(key="front", lead=("Salma", "Idrissi"), career="frontend-developer", level="BEGINNER", langs=["fr"],
         types={V: 2.5, D: 2.5, CO: 1.5, R: 0.4}, intensity=0.7, bridge="full-stack-developer",
         queries=["css flexbox", "react hooks", "typescript débutant", "accessibilité web", "html formulaire"],
         goal="Apprendre le développement web front-end de zéro."),
    dict(key="back", lead=("Omar", "Tazi"), career="backend-developer", level="ADVANCED", langs=["en"],
         types={R: 3.0, D: 2.5, V: 0.4, CO: 0.6}, intensity=1.2, bridge="software-architect",
         queries=["spring security jwt", "microservices patterns", "postgresql index", "grpc", "rest api design"],
         goal="Concevoir des APIs robustes et des architectures distribuées."),
    dict(key="devops", lead=("Imane", "Alaoui"), career="devops-engineer", level="INTERMEDIATE", langs=["fr", "en"],
         types={D: 2.5, R: 2.0, CE: 2.0, V: 1.0}, intensity=0.9, bridge="site-reliability-engineer",
         queries=["kubernetes deployment", "terraform aws", "github actions", "helm chart", "docker compose"],
         goal="Automatiser le déploiement et préparer la certification CKA."),
    dict(key="soc", lead=("Karim", "Ouazzani"), career="soc-analyst", level="INTERMEDIATE", langs=["fr"],
         types={CE: 3.0, D: 2.5, V: 1.2, R: 0.8}, intensity=0.8, bridge="penetration-tester",
         queries=["siem wazuh", "mitre att&ck", "réponse à incident", "wireshark", "security+"],
         goal="Travailler dans un SOC : détection, investigation et réponse aux incidents."),
    dict(key="dataeng", lead=("Nadia", "Chraibi"), career="data-engineer", level="ADVANCED", langs=["en"],
         types={R: 3.0, D: 2.5, V: 0.8, CO: 0.8}, intensity=1.1, bridge="mlops-engineer",
         queries=["spark partitioning", "kafka streams", "airflow dag", "delta lake", "dbt models"],
         goal="Construire des pipelines batch et streaming fiables à grande échelle."),
    dict(key="mobile", lead=("Hamza", "El Fassi"), career="mobile-developer", level="BEGINNER", langs=["fr", "en"],
         types={V: 3.5, CO: 1.5, D: 1.0, R: 0.6}, intensity=0.6, bridge="backend-developer",
         queries=["flutter widgets", "kotlin android", "react native navigation", "firebase auth", "swiftui"],
         goal="Publier ma première application mobile."),
    dict(key="bi", lead=("Leila", "Bennani"), career="bi-developer", level="BEGINNER", langs=["fr"],
         types={V: 3.0, CO: 2.5, D: 1.0, CE: 1.5, R: 0.2}, intensity=0.6, bridge="business-analyst",
         queries=["power bi dax", "modèle en étoile", "sql jointures", "tableau dashboard", "pl-300"],
         goal="Créer des tableaux de bord Power BI et des modèles décisionnels."),
    dict(key="iot", lead=("Mehdi", "Lahlou"), career="iot-engineer", level="INTERMEDIATE", langs=["fr", "en"],
         types={D: 2.5, R: 2.0, V: 1.5}, intensity=0.6, bridge="embedded-engineer",
         queries=["mqtt broker", "esp32", "arduino capteur", "freertos", "node-red"],
         goal="Concevoir des objets connectés de bout en bout."),
    dict(key="ai", lead=("Sara", "Amrani"), career="ai-engineer", level="ADVANCED", langs=["en"],
         types={R: 3.0, D: 2.0, V: 1.2}, intensity=1.2, bridge="nlp-engineer",
         queries=["rag langchain", "vector database", "llm agents", "fine-tuning transformers", "ollama local"],
         goal="Construire des applications LLM : RAG, agents et évaluation."),
    dict(key="game", lead=("Anas", "Berrada"), career="game-developer", level="BEGINNER", langs=["en"],
         types={V: 3.5, D: 1.0, R: 1.0}, intensity=0.5, bridge="robotics-engineer",
         queries=["unity c#", "godot tutorial", "blender modeling", "game physics", "shader"],
         goal="Créer un premier jeu 2D/3D."),
    dict(key="sysadm", lead=("Rachid", "Ziani"), career="system-administrator", level="INTERMEDIATE", langs=["fr"],
         types={CE: 2.0, D: 2.5, V: 2.0, R: 0.8}, intensity=0.7, bridge="it-support-helpdesk",
         queries=["linux permissions", "active directory", "powershell script", "proxmox cluster", "sauvegarde restic"],
         goal="Administrer des serveurs Linux/Windows, la virtualisation et les sauvegardes."),
]
COHORT_SIZE = 5
FIRST = ["Ayoub", "Kawtar", "Ilyas", "Hiba", "Zakaria", "Meryem", "Othmane", "Chaimae", "Reda", "Fatima-Zahra",
         "Soufiane", "Aya", "Badr", "Nour", "Achraf", "Houda", "Taha", "Rim", "Walid", "Ikram", "Ismail", "Sanaa",
         "Adam", "Lina", "Younes", "Siham", "Amine", "Khadija", "Hatim", "Asmae", "Mouad", "Zineb", "Bilal", "Safae",
         "Hicham", "Malak", "Driss", "Oumaima", "Nabil", "Yasmine", "Tarik", "Ghita", "Saad", "Hajar", "Jalal",
         "Ibtissam", "Marouane", "Dounia", "Anouar", "Wiam", "Fouad", "Basma", "Khalid", "Loubna", "Zouhair",
         "Najat", "Samir", "Rania", "Ilham", "Abdellah"]
LAST = ["Haddad", "Mansouri", "Kettani", "Bouzid", "Naciri", "Sbai", "Tahiri", "Filali", "Rami", "Belhaj", "Saidi",
        "Kabbaj", "Lamrani", "Sefrioui", "Bennis", "Jebli", "Hilali", "Mernissi", "Skalli", "Daoudi", "Chaoui",
        "Bakkali", "Guessous", "Zerouali", "Ait Said", "Benjelloun", "Sqalli", "Tazi", "Raji", "Amine"]
LEVEL_ORDER = ["BEGINNER", "INTERMEDIATE", "ADVANCED"]


def slug(s: str) -> str:
    import unicodedata
    n = unicodedata.normalize("NFD", s)
    n = "".join(c for c in n if unicodedata.category(c) != "Mn").lower()
    return "".join(c if c.isalnum() else "-" for c in n).strip("-").replace("--", "-")


def purge(c) -> int:
    ids = [r[0] for r in c.execute(text("SELECT id FROM users WHERE email LIKE :d"), {"d": f"%@{DOMAIN}"})]
    if not ids:
        return 0
    c.execute(text("DELETE FROM searches WHERE user_id = ANY(:ids)"), {"ids": ids})
    c.execute(text("DELETE FROM recommendation_impressions WHERE user_id = ANY(:ids)"), {"ids": ids})
    c.execute(text("DELETE FROM user_events WHERE user_id = ANY(:ids)"), {"ids": ids})
    c.execute(text("DELETE FROM users WHERE id = ANY(:ids)"), {"ids": ids})  # cascade : préférences, favoris, notes…
    return len(ids)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--purge", action="store_true", help="supprime uniquement les comptes et interactions démo")
    ap.add_argument("--cohort", type=int, default=COHORT_SIZE, help="comptes par profil en plus du compte vitrine")
    ap.add_argument("--days", type=int, default=90, help="période couverte par l'historique")
    ap.add_argument("--seed", type=int, default=2026)
    a = ap.parse_args()
    rnd = random.Random(a.seed)
    eng = create_engine(settings.database_url)

    with eng.begin() as c:
        removed = purge(c)
        if a.purge:
            print(f"{removed} compte(s) démo supprimé(s) avec leurs interactions")
            return

        role = c.execute(text("SELECT id FROM roles WHERE name = 'USER'")).scalar_one()
        careers = {r.slug: r for r in c.execute(text(
            "SELECT slug, name, technologies, subdomains, domain_id FROM careers"))}
        if not careers:
            raise SystemExit("Table careers vide : démarrez le backend (migration V4) avant ce script")
        rows = c.execute(text("""
            SELECT r.id, r.resource_type, r.level, r.language, r.license_status, r.estimated_duration,
                   c.name AS category, c.level_hint IS NOT NULL AS in_catalogue, c.domain_id,
                   coalesce((SELECT string_agg(t.name, '|') FROM resource_technologies rt
                             JOIN technologies t ON t.id = rt.technology_id WHERE rt.resource_id = r.id), '') AS techs
            FROM resources r LEFT JOIN categories c ON c.id = r.category_id
            WHERE r.status = 'ACTIVE'""")).all()
        if not rows:
            raise SystemExit("Catalogue vide : démarrez le backend pour importer le catalogue")
        by_cat: dict[str, list] = defaultdict(list)
        for r in rows:
            by_cat[r.category or ""].append(r)
        tech_ids = {name.lower(): tid for tid, name in c.execute(text("SELECT id, name FROM technologies"))}

        legacy = [r for r in rows if not r.in_catalogue]   # catalogue initial (anciennes catégories)
        generic = {"git", "sql", "linux", "bash", "github", "http", "rest"}

        def pool_of(career_slug: str) -> list:
            car = careers.get(career_slug)
            if car is None:
                return []
            subs = [s.strip() for s in (car.subdomains or "").split("|") if s.strip()]
            out = [r for s in subs for r in by_cat.get(s, [])]
            # ressources du catalogue initial : même domaine que le métier ET une technologie clé en commun
            keys = {t.strip().lower() for t in (car.technologies or "").split(",") if t.strip()} - generic
            seen = {r.id for r in out}
            out += [r for r in legacy if r.id not in seen and r.domain_id == car.domain_id
                    and keys & {t.lower() for t in r.techs.split("|") if t}]
            return out

        now = datetime.now(timezone.utc)
        used_names: set[str] = set()
        name_iter = iter(rnd.sample([(f, l) for f in FIRST for l in LAST], len(FIRST) * len(LAST)))
        summary = []
        persona_items: dict[str, Counter] = {}
        n_events = 0

        for p in PERSONAS:
            pool = pool_of(p["career"])
            bridge = pool_of(p["bridge"])
            if not pool:
                print(f"! métier {p['career']} sans ressource, profil ignoré")
                continue
            # popularité commune à la cohorte (Zipf) : même classement pour tous ses membres
            ranked = pool[:]
            rnd.shuffle(ranked)
            ranked.sort(key=lambda r: -p["types"].get(r.resource_type, 0.3))  # les types préférés en tête…
            head = ranked[: max(5, len(ranked) // 3)]
            rnd.shuffle(head)                                                  # …sans ordre strict
            ranked[: len(head)] = head
            zipf = {r.id: 1.0 / (i + 1) ** 0.8 for i, r in enumerate(ranked)}
            career = careers[p["career"]]
            items_counter: Counter = Counter()

            members = [(p["lead"], True)] + [(None, False) for _ in range(a.cohort)]
            for (name, is_lead) in members:
                if name is None:
                    name = next(name_iter)
                    while f"{name[0]} {name[1]}" in used_names:
                        name = next(name_iter)
                used_names.add(f"{name[0]} {name[1]}")
                first, last = name
                email = f"{slug(first)}.{slug(last)}@{DOMAIN}"
                # les membres de cohorte varient un peu (niveau voisin, intensité)
                lvl_i = LEVEL_ORDER.index(p["level"])
                if not is_lead and rnd.random() < 0.35:
                    lvl_i = max(0, min(2, lvl_i + rnd.choice([-1, 1])))
                level = LEVEL_ORDER[lvl_i]
                intensity = p["intensity"] * (1.3 if is_lead else rnd.uniform(0.6, 1.15))
                created = now - timedelta(days=a.days + rnd.randint(1, 20))
                uid = c.execute(text("""
                    INSERT INTO users (email, password_hash, display_name, role_id, enabled, created_at, last_login_at)
                    VALUES (:e, :h, :n, :r, TRUE, :c, :l) RETURNING id"""),
                    {"e": email, "h": PASSWORD_HASH, "n": f"{first} {last}", "r": role, "c": created,
                     "l": now - timedelta(hours=rnd.randint(1, 72))}).scalar_one()

                # préférences = profil (métier, niveau, langues, technologies clés)
                c.execute(text("""
                    INSERT INTO user_preferences (user_id, level, goals, onboarding_done, tracking_opt_in, career)
                    VALUES (:u, :l, :g, TRUE, TRUE, :c)"""),
                    {"u": uid, "l": level, "g": p["goal"], "c": p["career"]})
                for lang in p["langs"]:
                    c.execute(text("INSERT INTO user_preferred_languages (user_id, language) VALUES (:u, :l)"),
                              {"u": uid, "l": lang})
                techs = [t.strip() for t in (career.technologies or "").split(",") if t.strip()]
                tids = list(dict.fromkeys(tech_ids[t.lower()] for t in techs if t.lower() in tech_ids))[:12]
                for tid in tids:
                    c.execute(text("INSERT INTO user_preferred_technologies (user_id, technology_id) VALUES (:u, :t)"),
                              {"u": uid, "t": tid})

                # choix des ressources consultées : 88 % métier (Zipf × type × niveau × langue), 12 % métier voisin
                n_items = max(8, int(rnd.gauss(30, 6) * intensity))

                def weight(r, own: bool) -> float:
                    w = (zipf.get(r.id, 0.05) if own else 1.0) * p["types"].get(r.resource_type, 0.3)
                    if r.level:
                        gap = abs(LEVEL_ORDER.index(r.level) - lvl_i) if r.level in LEVEL_ORDER else 1
                        w *= (1.0, 0.45, 0.15)[min(gap, 2)]
                    if r.language and r.language not in p["langs"]:
                        w *= 0.6
                    return w

                chosen: dict[int, tuple] = {}
                own_c = [(r, True) for r in pool]
                br_c = [(r, False) for r in bridge if r.id not in zipf]
                own_w = [weight(r, True) for r, _ in own_c]
                br_w = [weight(r, False) for r, _ in br_c]
                # le métier voisin pèse 8 % de l'attention au total
                if br_w and sum(br_w) > 0:
                    k = (0.08 / 0.92) * sum(own_w) / sum(br_w)
                    br_w = [w * k for w in br_w]
                cands, ws = own_c + br_c, own_w + br_w
                for _ in range(n_items * 3):
                    if len(chosen) >= n_items:
                        break
                    r, own = rnd.choices(cands, weights=ws)[0]
                    chosen.setdefault(r.id, (r, own))

                # chronologie : première visite dans la période, sessions qui s'enchaînent
                for r, own in chosen.values():
                    t0 = now - timedelta(days=rnd.random() ** 1.3 * a.days, minutes=rnd.randint(0, 600))
                    sess = uuid.uuid4().hex[:16]
                    engaged = rnd.random() < (0.75 if own else 0.35)
                    ev = []

                    def add(etype, at, value=None, dwell=None, meta=None):
                        ev.append(dict(id=str(uuid.uuid4()), u=uid, s=sess, r=r.id, t=etype, v=value, d=dwell,
                                       m=json.dumps(meta) if meta else None, at=at))

                    dwell = int(rnd.lognormvariate(math.log(150_000 if engaged else 20_000), 0.6))
                    add("VIEW", t0, dwell=dwell)
                    t = t0 + timedelta(seconds=5)
                    if r.resource_type == V:
                        dur = (r.estimated_duration or 20) * 60
                        frac = min(1.0, rnd.betavariate(4, 1.6) if engaged else rnd.betavariate(1.2, 4))
                        watched = frac * dur
                        add("VIDEO_PLAY", t, value=0.0)
                        beats = max(1, min(20, int(watched // 60)))
                        chunk = watched / beats
                        pauses = 0
                        for b in range(beats):
                            t += timedelta(seconds=chunk)
                            add("VIDEO_PROGRESS", t, value=round(min(chunk, 600.0), 1))
                            if rnd.random() < 0.08:
                                add("VIDEO_PAUSE", t, value=round((b + 1) * chunk, 1)); pauses += 1
                        completed = frac > 0.92
                        if completed:
                            add("VIDEO_COMPLETE", t, value=float(dur))
                        c.execute(text("""
                            INSERT INTO video_watch_sessions (watch_session_id, user_id, session_id, resource_id,
                                watched_seconds, max_position, last_position, duration, completed, play_count,
                                pause_count, seek_count, rate_changes, last_rate, started_at, updated_at)
                            VALUES (:w, :u, :s, :r, :ws, :mp, :mp, :d, :c, 1, :pc, 0, 0, 1.0, :st, :up)"""),
                            {"w": str(uuid.uuid4()), "u": uid, "s": sess, "r": r.id, "ws": watched, "mp": watched,
                             "d": float(dur), "c": completed, "pc": pauses, "st": t0, "up": t})
                    elif r.resource_type == R:
                        for _ in range(rnd.randint(2, 7) if engaged else rnd.randint(0, 2)):
                            t += timedelta(seconds=rnd.randint(20, 240))
                            add("REPO_FILE_VIEW", t, value=0.0, meta={"path": rnd.choice(
                                ["README.md", "src", "docs", "examples", "CONTRIBUTING.md", "LICENSE"])})
                        if engaged and rnd.random() < 0.3:
                            add("OUTBOUND_CLICK", t + timedelta(seconds=10))
                    elif r.resource_type in (D, CO, "TUTORIAL", "ARTICLE", "BOOK") and \
                            r.license_status in ("ALLOWED", "ATTRIBUTION_REQUIRED", "LIMITED_USE"):
                        pct = rnd.randint(55, 100) if engaged else rnd.randint(5, 40)
                        add("DOC_READ", t + timedelta(seconds=dwell // 1000), value=float(pct), dwell=dwell)
                    else:  # contenu « lien uniquement » et certifications : ouverture de la source
                        if engaged or rnd.random() < 0.3:
                            add("OUTBOUND_CLICK", t)

                    if engaged and rnd.random() < 0.35:
                        add("FAVORITE", t + timedelta(minutes=1))
                        c.execute(text("""INSERT INTO favorites (user_id, resource_id, created_at)
                                          VALUES (:u, :r, :at) ON CONFLICT DO NOTHING"""),
                                  {"u": uid, "r": r.id, "at": t + timedelta(minutes=1)})
                    if rnd.random() < (0.3 if engaged else 0.12):
                        score = rnd.choice([4, 5, 5]) if (own and engaged) else rnd.choice([2, 3, 3, 4])
                        add("RATING", t + timedelta(minutes=2), value=float(score))
                        c.execute(text("""INSERT INTO ratings (user_id, resource_id, score, created_at, updated_at)
                                          VALUES (:u, :r, :s, :at, :at) ON CONFLICT DO NOTHING"""),
                                  {"u": uid, "r": r.id, "s": score, "at": t + timedelta(minutes=2)})
                    if engaged and r.resource_type in (V, CO, D) and rnd.random() < 0.4:
                        add("PROGRESS_START", t + timedelta(minutes=3))
                        done = rnd.random() < 0.5
                        later = t + timedelta(days=rnd.uniform(1, 12))
                        if done and later < now:
                            add("PROGRESS_COMPLETE", later)
                        c.execute(text("""INSERT INTO resource_progress (user_id, resource_id, status, percent, updated_at)
                                          VALUES (:u, :r, :st, :p, :at) ON CONFLICT DO NOTHING"""),
                                  {"u": uid, "r": r.id, "st": "COMPLETED" if done and later < now else "IN_PROGRESS",
                                   "p": 100 if done and later < now else rnd.randint(10, 80),
                                   "at": min(later, now)})
                    # retour ultérieur sur une ressource appréciée (ré-consultation)
                    if engaged and rnd.random() < 0.25:
                        back = t + timedelta(days=rnd.uniform(1, 20))
                        if back < now:
                            add("VIEW", back, dwell=int(rnd.lognormvariate(math.log(90_000), 0.5)))

                    ev = [e for e in ev if e["at"] <= now]
                    if ev:
                        c.execute(text("""
                            INSERT INTO user_events (event_id, user_id, session_id, resource_id, event_type, value,
                                                     dwell_ms, metadata, synthetic, created_at)
                            VALUES (:id, :u, :s, :r, :t, :v, :d, :m, TRUE, :at)"""), ev)
                        n_events += len(ev)
                    items_counter[r.id] += 1

                # recherches du profil
                for q in rnd.sample(p["queries"], k=min(len(p["queries"]), rnd.randint(2, 5))):
                    at = now - timedelta(days=rnd.random() * a.days)
                    c.execute(text("""INSERT INTO searches (user_id, session_id, query, results_count, created_at)
                                      VALUES (:u, :s, :q, :n, :at)"""),
                              {"u": uid, "s": uuid.uuid4().hex[:16], "q": q, "n": rnd.randint(3, 40), "at": at})
                    c.execute(text("""INSERT INTO user_events (event_id, user_id, event_type, metadata, synthetic, created_at)
                                      VALUES (:id, :u, 'SEARCH', :m, TRUE, :at)"""),
                              {"id": str(uuid.uuid4()), "u": uid, "m": json.dumps({"q": q}), "at": at})
                    n_events += 1
                summary.append((p["key"], f"{first} {last}", email, career.name, level, len(chosen), is_lead))
            persona_items[p["key"]] = items_counter

    # ----------------------------------------------------------------- rapport
    print(f"\n{len(summary)} comptes démo créés · {n_events} événements · mot de passe : {PASSWORD}\n")
    print("Comptes vitrines (un par profil) :")
    for key, name, email, career, level, n, lead in summary:
        if lead:
            print(f"  {name:<18} {email:<34} {career:<26} {level:<13} {n} ressources")
    keys = list(persona_items)
    print("\nRecouvrement des ressources entre profils (Jaccard, 0 = totalement différents) :")
    print("            " + " ".join(f"{k[:7]:>7}" for k in keys))
    for k1 in keys:
        s1 = set(persona_items[k1])
        row = []
        for k2 in keys:
            s2 = set(persona_items[k2])
            row.append(len(s1 & s2) / max(1, len(s1 | s2)))
        print(f"  {k1:<9} " + " ".join(f"{v:7.2f}" for v in row))
    print("\nÉtape suivante : réentraîner les modèles (Administration → Modèles → Entraîner,"
          " ou `python -m app.scripts.train_all`).")


if __name__ == "__main__":
    main()
