#!/usr/bin/env python3
"""Génère, à partir du fichier Excel « Catalogue complet des technologies informatiques » et des listes
de sources vérifiées (docs.py, repos.py, videos.py) :

  * backend/src/main/resources/db/migration/V4__catalogue_taxonomy.sql  (domaines, sous-domaines, métiers)
  * backend/src/main/resources/seed/catalog_v2.json                      (ressources : docs, cours, dépôts, vidéos, certifications)
  * backend/src/main/resources/seed/guide.json                           (niveaux + guide de lecture)

Usage : python3 scripts/catalog/build_catalog.py
"""
import json, re, sys, unicodedata
from pathlib import Path

import openpyxl

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE))
from docs import DOCS, CERTS          # noqa: E402
from repos import R as REPOS, MANUAL_LICENSES  # noqa: E402
from videos import VIDEOS             # noqa: E402

XLSX = ROOT / "docs/catalogue/Catalogue_complet_technologies_informatiques.xlsx"
RES = ROOT / "backend/src/main/resources"
LEVEL_FR = {"Débutant": "BEGINNER", "Intermédiaire": "INTERMEDIATE", "Avancé": "ADVANCED"}


def slugify(s: str) -> str:
    n = unicodedata.normalize("NFD", s or "")
    n = "".join(c for c in n if unicodedata.category(c) != "Mn").lower()
    n = n.replace("#", "sharp").replace("+", "plus").replace("&", "and")
    n = re.sub(r"[^a-z0-9]+", "-", n).strip("-")
    return n or "x"


def sql(v):
    if v is None:
        return "NULL"
    return "'" + str(v).replace("'", "''") + "'"


def split_list(s):
    if not s:
        return []
    return [x.strip() for x in str(s).split(",") if x.strip()]


# ------------------------------------------------------------------ lecture Excel
wb = openpyxl.load_workbook(XLSX, read_only=True)
rows = list(wb["Domaines_Technologies"].iter_rows(values_only=True))[1:]
fund = list(wb["Fondamentaux"].iter_rows(values_only=True))[1:]
metiers = list(wb["Métiers"].iter_rows(values_only=True))[1:]
niveaux = list(wb["Niveaux"].iter_rows(values_only=True))[1:]
guide = list(wb["Guide_lecture"].iter_rows(values_only=True))[1:]
certs_x = list(wb["Certifications"].iter_rows(values_only=True))[1:]

DOMAIN_DESC = {
    "Développement logiciel": "Concevoir, développer et maintenir des applications web, mobiles, desktop et des APIs.",
    "Data, Big Data & IA": "Analyser les données, construire des modèles de ML/DL, des LLM et des pipelines de données.",
    "Bases de données": "Stocker, interroger et administrer les données : relationnel, NoSQL, graphe, vectoriel, séries temporelles.",
    "Cybersecurity": "Protéger les systèmes, détecter et répondre aux incidents, sécuriser les applications et les identités.",
    "Cloud & DevOps": "Déployer, automatiser et exploiter des infrastructures cloud, conteneurs et pipelines CI/CD.",
    "Réseaux & systèmes": "Administrer systèmes Linux/Windows, réseaux d'entreprise, virtualisation et sauvegarde.",
    "BI & Analytics": "Transformer les données en indicateurs, tableaux de bord et décisions métier.",
    "Hardware, IoT & robotique": "Systèmes embarqués, objets connectés, robotique et électronique numérique.",
    "Jeux, XR & médias": "Jeux vidéo, réalité augmentée/virtuelle et graphisme 3D.",
    "Blockchain & Web3": "Registres distribués et contrats intelligents.",
    "GIS & calcul scientifique": "Géomatique, calcul haute performance et informatique quantique.",
    "Systèmes d'information": "ERP, CRM, BPM et gestion des services IT.",
    "Test & qualité": "Tests unitaires, d'intégration, de bout en bout et de performance.",
    "Gestion IT": "Gestion de projet, produit, architecture d'entreprise et gouvernance des SI.",
    "Télécoms": "Réseaux mobiles 4G/5G et communications unifiées (VoIP, SIP).",
    "Domaines sectoriels": "Applications de l'informatique à la finance, la santé, l'agriculture et le commerce.",
    "Support & opérations": "Supervision, exploitation et support des infrastructures.",
    "Fondamentaux": "Bases théoriques de l'informatique communes à toutes les spécialités.",
}
# anciennes catégories (catalogue initial) rattachées aux nouveaux domaines
LEGACY = {
    "Python": "Développement logiciel", "Java": "Développement logiciel", "JavaScript": "Développement logiciel",
    "Outils développeur": "Développement logiciel", "Data & IA": "Data, Big Data & IA",
    "Cloud & DevOps": "Cloud & DevOps", "Bases de données": "Bases de données",
    "Cybersécurité défensive": "Cybersecurity",
}
# Métier → (domaine canonique, sous-domaines recommandés)
CAREER_MAP = {
    "Frontend Developer": ("Développement logiciel", ["Frontend web", "Tests logiciels", "Gestion de versions"]),
    "Backend Developer": ("Développement logiciel", ["Backend web", "Développement API et intégration", "Bases relationnelles", "Sécurité applicative"]),
    "Full Stack Developer": ("Développement logiciel", ["Full Stack", "Frontend web", "Backend web", "Bases relationnelles"]),
    "Mobile Developer": ("Développement logiciel", ["Développement mobile natif", "Développement mobile multiplateforme"]),
    "Software Engineer": ("Développement logiciel", ["Algorithmique et structures de données", "Qualité et maintenance du code", "Gestion de versions", "Tests logiciels"]),
    "Software Architect": ("Développement logiciel", ["Architecture logicielle", "Développement API et intégration", "Structures de données distribuées"]),
    "QA Engineer": ("Test & qualité", ["Tests logiciels", "Tests automatisés et performance"]),
    "Data Analyst": ("BI & Analytics", ["Analyse et manipulation de données", "Statistiques et méthodes quantitatives", "BI et reporting"]),
    "BI Developer": ("BI & Analytics", ["BI et reporting", "Data Warehouse et Lakehouse", "Bases relationnelles"]),
    "Analytics Engineer": ("BI & Analytics", ["Analytics engineering", "Data Warehouse et Lakehouse", "Gouvernance et qualité des données"]),
    "Data Engineer": ("Data, Big Data & IA", ["Data Engineering batch", "Data Engineering streaming", "Data Warehouse et Lakehouse"]),
    "Big Data Engineer": ("Data, Big Data & IA", ["Data Engineering batch", "Data Engineering streaming", "Data Warehouse et Lakehouse"]),
    "Data Scientist": ("Data, Big Data & IA", ["Analyse et manipulation de données", "Statistiques et méthodes quantitatives", "Machine Learning", "Deep Learning"]),
    "Machine Learning Engineer": ("Data, Big Data & IA", ["Machine Learning", "Deep Learning", "MLOps"]),
    "AI Engineer": ("Data, Big Data & IA", ["IA générative et LLM", "RAG et recherche sémantique", "Agents IA"]),
    "NLP Engineer": ("Data, Big Data & IA", ["NLP et text mining", "IA générative et LLM", "Deep Learning"]),
    "Computer Vision Engineer": ("Data, Big Data & IA", ["Computer Vision", "Deep Learning"]),
    "MLOps Engineer": ("Data, Big Data & IA", ["MLOps", "Conteneurs", "CI/CD", "Observabilité et SRE"]),
    "Database Administrator": ("Bases de données", ["Bases relationnelles", "Bases NoSQL document", "Bases clé-valeur et cache", "Stockage, sauvegarde et reprise"]),
    "Cloud Engineer": ("Cloud & DevOps", ["Cloud public", "Infrastructure as Code", "Conteneurs"]),
    "DevOps Engineer": ("Cloud & DevOps", ["CI/CD", "Conteneurs", "Orchestration", "Infrastructure as Code"]),
    "Site Reliability Engineer": ("Cloud & DevOps", ["Observabilité et SRE", "Orchestration", "Administration Linux"]),
    "Platform Engineer": ("Cloud & DevOps", ["Orchestration", "GitOps et configuration", "Infrastructure as Code"]),
    "Cybersecurity Analyst": ("Cybersecurity", ["Sécurité réseau", "SOC et détection", "Gouvernance, risque et conformité"]),
    "Penetration Tester": ("Cybersecurity", ["Pentest et sécurité offensive", "Sécurité applicative", "Sécurité réseau"]),
    "Application Security Engineer": ("Cybersecurity", ["Sécurité applicative", "Cryptographie", "CI/CD"]),
    "IAM Engineer": ("Cybersecurity", ["Identité et accès", "Cryptographie", "Administration Windows"]),
    "Network Engineer": ("Réseaux & systèmes", ["Réseaux d'entreprise", "Sécurité réseau", "Web et protocoles"]),
    "System Administrator": ("Réseaux & systèmes", ["Administration Linux", "Administration Windows", "Virtualisation et datacenter", "Stockage, sauvegarde et reprise"]),
    "Embedded Engineer": ("Hardware, IoT & robotique", ["Systèmes embarqués", "Électronique numérique", "Conception numérique et logique"]),
    "IoT Engineer": ("Hardware, IoT & robotique", ["IoT", "Systèmes embarqués", "Cloud public"]),
    "Robotics Engineer": ("Hardware, IoT & robotique", ["Robotique", "Computer Vision", "Systèmes embarqués"]),
    "Game Developer": ("Jeux, XR & médias", ["Développement de jeux", "Graphisme 3D et animation", "AR/VR/XR"]),
    "GIS Developer": ("GIS & calcul scientifique", ["Géomatique et SIG", "Bases relationnelles", "Analyse et manipulation de données"]),
    "ERP Consultant": ("Systèmes d'information", ["ERP et CRM", "BPM et automatisation métier", "Analyse métier"]),
    "Business Analyst": ("Gestion IT", ["Analyse métier", "Gestion de projet et produit", "BI et reporting"]),
    "IT Project Manager": ("Gestion IT", ["Gestion de projet et produit", "Architecture d'entreprise et gouvernance"]),
    "IT Support / Helpdesk": ("Support & opérations", ["ITSM et support", "Administration Windows", "Réseaux d'entreprise"]),
    "NOC Engineer": ("Support & opérations", ["NOC et exploitation", "Réseaux d'entreprise", "Observabilité et SRE"]),
    "SOC Analyst": ("Cybersecurity", ["SOC et détection", "Forensics et réponse incident", "Sécurité réseau"]),
}

# ------------------------------------------------------------------ taxonomie
domains = []  # (name, desc, kind)
subs = []     # dict
seen_dom = set()
for r in rows:
    dom, sub, desc, lang, fw, tools, car, lvl = r
    if dom not in seen_dom:
        seen_dom.add(dom); domains.append((dom, DOMAIN_DESC.get(dom), "DOMAIN"))
    subs.append(dict(domain=dom, name=sub, description=desc, languages=split_list(lang), frameworks=split_list(fw),
                     tools=split_list(tools), careers=split_list(car), level=lvl))
domains.append(("Fondamentaux", DOMAIN_DESC["Fondamentaux"], "FUNDAMENTALS"))
for r in fund:
    _, sub, content, lang, tools, car, lvl = r
    subs.append(dict(domain="Fondamentaux", name=sub, description=content, languages=split_list(lang), frameworks=[],
                     tools=split_list(tools), careers=split_list(car), level=lvl))
sub_names = {s["name"] for s in subs}
assert len(sub_names) == len(subs), "sous-domaines en double"

careers = []
for name, dom_x, mission, skills, lvl in metiers:
    dom, rec = CAREER_MAP[name]
    for s in rec:
        assert s in sub_names, (name, s)
    techs = []
    for part in split_list(skills):
        for t in re.split(r"\s*/\s*", part):
            t = t.strip()
            if t and t not in techs:
                techs.append(t)
    careers.append(dict(name=name, domain=dom, area=dom_x, mission=mission, skills=skills, level=lvl,
                        technologies=techs, subdomains=rec))

# ------------------------------------------------------------------ migration SQL
out = ["-- Généré par scripts/catalog/build_catalog.py à partir de docs/catalogue/Catalogue_complet_technologies_informatiques.xlsx",
       "-- Ne pas modifier à la main : relancer le script.", "",
       """CREATE TABLE domains (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(120) NOT NULL UNIQUE,
    slug        VARCHAR(140) NOT NULL UNIQUE,
    description TEXT,
    kind        VARCHAR(20)  NOT NULL DEFAULT 'DOMAIN',  -- DOMAIN | FUNDAMENTALS
    position    INT          NOT NULL DEFAULT 0
);

ALTER TABLE categories
    ADD COLUMN domain_id  BIGINT REFERENCES domains (id),
    ADD COLUMN languages  TEXT,
    ADD COLUMN frameworks TEXT,
    ADD COLUMN tools      TEXT,
    ADD COLUMN careers    TEXT,
    ADD COLUMN level_hint VARCHAR(60),
    ADD COLUMN position   INT NOT NULL DEFAULT 0;
CREATE INDEX idx_categories_domain ON categories (domain_id);

CREATE TABLE careers (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(120) NOT NULL UNIQUE,
    slug         VARCHAR(140) NOT NULL UNIQUE,
    domain_id    BIGINT REFERENCES domains (id),
    area         VARCHAR(120),
    mission      TEXT,
    skills       TEXT,
    technologies TEXT,   -- liste séparée par des virgules (pré-remplissage de l'onboarding)
    subdomains   TEXT,   -- noms de sous-domaines séparés par « | »
    level_hint   VARCHAR(60),
    position     INT NOT NULL DEFAULT 0
);

ALTER TABLE user_preferences ADD COLUMN career VARCHAR(140);
""", "-- domaines"]
for i, (name, desc, kind) in enumerate(domains):
    out.append(f"INSERT INTO domains (name, slug, description, kind, position) VALUES ({sql(name)}, {sql(slugify(name))}, {sql(desc)}, {sql(kind)}, {i});")
out.append("\n-- sous-domaines (catégories)")
for i, s in enumerate(subs):
    out.append(
        "INSERT INTO categories (name, slug, description, domain_id, languages, frameworks, tools, careers, level_hint, position) VALUES ("
        f"{sql(s['name'])}, {sql(slugify(s['name']))}, {sql(s['description'])}, (SELECT id FROM domains WHERE name = {sql(s['domain'])}), "
        f"{sql(', '.join(s['languages']))}, {sql(', '.join(s['frameworks']))}, {sql(', '.join(s['tools']))}, {sql(', '.join(s['careers']))}, "
        f"{sql(s['level'])}, {i}) ON CONFLICT (name) DO UPDATE SET description = EXCLUDED.description, domain_id = EXCLUDED.domain_id, "
        "languages = EXCLUDED.languages, frameworks = EXCLUDED.frameworks, tools = EXCLUDED.tools, careers = EXCLUDED.careers, "
        "level_hint = EXCLUDED.level_hint, position = EXCLUDED.position;")
out.append("\n-- anciennes catégories du catalogue initial rattachées à un domaine")
for old, dom in LEGACY.items():
    out.append(f"UPDATE categories SET domain_id = (SELECT id FROM domains WHERE name = {sql(dom)}), position = 900 WHERE name = {sql(old)} AND domain_id IS NULL;")
out.append("UPDATE categories SET domain_id = (SELECT id FROM domains WHERE name = 'Développement logiciel'), position = 999 WHERE domain_id IS NULL;")
out.append("\n-- métiers")
for i, c in enumerate(careers):
    out.append(
        "INSERT INTO careers (name, slug, domain_id, area, mission, skills, technologies, subdomains, level_hint, position) VALUES ("
        f"{sql(c['name'])}, {sql(slugify(c['name']))}, (SELECT id FROM domains WHERE name = {sql(c['domain'])}), {sql(c['area'])}, "
        f"{sql(c['mission'])}, {sql(c['skills'])}, {sql(', '.join(c['technologies']))}, {sql('|'.join(c['subdomains']))}, {sql(c['level'])}, {i});")
(RES / "db/migration/V4__catalogue_taxonomy.sql").write_text("\n".join(out) + "\n", encoding="utf-8")

# ------------------------------------------------------------------ ressources
items = []
PERMISSIVE = {"MIT", "Apache-2.0", "BSD-3-Clause", "BSD-2-Clause", "ISC", "CC0-1.0", "PostgreSQL", "curl", "Unlicense", "0BSD", "Zlib"}
COPYLEFT_PREFIX = ("GPL", "AGPL", "LGPL", "MPL", "EPL", "CC-BY", "OSL")
RESTRICTED = {"BUSL-1.1", "SSPL-1.0", "Elastic"}


def repo_license(repo, detected):
    lic = MANUAL_LICENSES.get(repo) or detected.get(repo)
    if not lic or lic == "NONE" or lic.startswith("OTHER"):
        return "Voir le dépôt", "TO_VERIFY"
    if lic in PERMISSIVE:
        return lic, "ALLOWED"
    if lic.startswith("CC-BY-NC"):
        return lic, "LIMITED_USE"
    if lic in RESTRICTED:
        return lic, "LIMITED_USE"
    if lic.startswith(COPYLEFT_PREFIX):
        return lic, "ATTRIBUTION_REQUIRED"
    return lic, "TO_VERIFY"


detected = {}
for line in (HERE / "repo_licenses_detected.txt").read_text(encoding="utf-8").splitlines():
    if "|" in line:
        k, v = line.split("|", 1)
        detected[k.strip()] = v.strip()

for (sub, title, url, pub, techs, lvl, typ, lic, st, desc) in DOCS:
    items.append(dict(title=title, canonicalUrl=url, resourceType=typ, category=sub, technologies=techs, level=lvl,
                      language="en", publisher=pub, author=pub,
                      sourceName="Cours en ligne" if typ == "COURSE" else "Documentation officielle",
                      license=lic, licenseStatus=st, attribution=pub if st != "ALLOWED" else None,
                      description=desc, tags=["officiel"] if typ == "DOCUMENTATION" else ["cours"]))

for (repo, sub, techs, lvl, desc) in REPOS:
    lic, st = repo_license(repo, detected)
    owner = repo.split("/")[0]
    items.append(dict(title=repo, canonicalUrl=f"https://github.com/{repo}", resourceType="REPOSITORY", category=sub,
                      technologies=techs, level=lvl, language="en", publisher=owner, author=owner, sourceName="GitHub",
                      externalId=repo, license=lic, licenseStatus=st,
                      attribution=f"{repo} — {lic}" if st != "ALLOWED" else None,
                      usageNotes="Exploration du dépôt dans la plateforme via l'API GitHub ; la licence du dépôt s'applique.",
                      description=desc, tags=["open-source"]))

seen_v = set()
for (vid, title, chan, sub, techs, lvl, minutes) in VIDEOS:
    if vid in seen_v:
        continue
    seen_v.add(vid)
    items.append(dict(title=title, canonicalUrl=f"https://www.youtube.com/watch?v={vid}",
                      embedUrl=f"https://www.youtube.com/embed/{vid}", thumbnailUrl=f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg",
                      resourceType="VIDEO", category=sub, technologies=techs, level=lvl, language="en",
                      estimatedDuration=minutes, author=chan, publisher=chan, sourceName="YouTube", externalId=vid,
                      license="Licence YouTube standard", licenseStatus="LINK_ONLY", attribution=chan,
                      usageNotes="Lecture via le lecteur YouTube officiel intégré ; aucune vidéo n'est téléchargée ni ré-hébergée.",
                      description=f"Cours vidéo de {chan} ({sub}) : {', '.join(techs)}.", tags=["video"]))

assert len(CERTS) == len(certs_x)
for (area, name, org, url, sub, techs) in CERTS:
    items.append(dict(title=name, canonicalUrl=url, resourceType="CERTIFICATION", category=sub, technologies=techs,
                      level="INTERMEDIATE", language="en", publisher=org, author=org, sourceName="Certifications",
                      license="Page officielle de l'organisme", licenseStatus="LINK_ONLY", attribution=org,
                      usageNotes="Programme, prix et conditions évoluent : vérifier la page officielle avant inscription.",
                      description=f"Certification {area} délivrée par {org}. Page officielle : programme, examens et prérequis.",
                      tags=["certification", slugify(area)]))

# dédoublonnage par URL
urls, final = set(), []
for it in items:
    key = it["canonicalUrl"].rstrip("/").lower()
    if key in urls:
        continue
    urls.add(key)
    final.append({k: v for k, v in it.items() if v is not None})
(RES / "seed/catalog_v2.json").write_text(json.dumps(final, ensure_ascii=False, indent=1), encoding="utf-8")

(RES / "seed/guide.json").write_text(json.dumps({
    "levels": [dict(level=a, expectations=b, deliverables=c, howToProgress=d) for a, b, c, d in niveaux],
    "notes": [dict(topic=a, note=b) for a, b in guide],
}, ensure_ascii=False, indent=1), encoding="utf-8")

from collections import Counter
print("domaines", len(domains), "sous-domaines", len(subs), "métiers", len(careers))
print("ressources", len(final), Counter(i["resourceType"] for i in final))
print("licences", Counter(i["licenseStatus"] for i in final))
