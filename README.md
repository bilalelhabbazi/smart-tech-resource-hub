# Smart Tech Resource Hub

Plateforme intelligente de découverte, de centralisation et de recommandation de ressources informatiques
(cours, documentations, vidéos, dépôts GitHub, articles), avec un moteur de recommandation configurable et une
chaîne MLOps traçable.

Projet ISGA — filière Big Data & Intelligence Artificielle — **El Habbazi Bilal** — encadrant : M. Ben Lahmar El Habibe — 2026‑2027.

---

## 1. Architecture

```mermaid
flowchart LR
  U((Utilisateur)) --> FE[React + TypeScript + MUI<br/>nginx :3000]
  FE -->|/api| BE[Spring Boot API :8080<br/>Security · JWT · JPA]
  BE --> PG[(PostgreSQL 16)]
  BE --> RD[(Redis 7 — cache)]
  BE -->|sth.user-events| K[[Kafka 3.8 KRaft]]
  K -->|consommateur| BE
  BE -->|POST /recommend| ML[Service ML FastAPI :8000<br/>scikit-learn · NumPy]
  ML --> PG
  ML --> MF[MLflow :5000]
  PW[Prefect worker] --> ML
  PW --> BE
  PR[Prometheus :9090] --> BE
  PR --> ML
  GF[Grafana :3001] --> PR
```

| Composant | Rôle | Technologie |
|---|---|---|
| `frontend/` | Espaces visiteur, utilisateur et administrateur | React 19, TypeScript, Material UI, Recharts |
| `backend/` | API REST, sécurité, catalogue, interactions, pilotage du moteur, imports | Spring Boot 3.3, Spring Security, JWT, JPA, Flyway |
| `ml-service/` | Entraînement, évaluation, inférence, registre de modèles | Python 3.13, FastAPI, scikit-learn, NumPy/SciPy, MLflow |
| `orchestration/` | Réentraînement planifié/déclenché, vérification des liens, dérive | Prefect 3 |
| `monitoring/` | Métriques, tableaux de bord, alertes | Prometheus, Grafana |
| `docs/` | UML (PlantUML), exemples d'import | — |

Le backend Spring Boot reste le point d'entrée unique : le frontend ne parle jamais directement au service ML.

## 2. Démarrage rapide

Prérequis : Docker 24+ et Docker Compose v2 (8 Go de RAM conseillés pour le profil `full`).

```bash
cp .env.example .env          # puis remplacer TOUS les secrets « change-me »
make full                     # ou : docker compose --profile full up -d --build
```

Au premier démarrage :

1. Flyway crée le schéma, le backend crée le compte administrateur (`ADMIN_EMAIL` / `ADMIN_PASSWORD`)
   et importe le **catalogue initial curé de 102 ressources** (8 domaines : Python, Java, JavaScript/Web, Data & IA,
   Cloud & DevOps, bases de données, cybersécurité défensive, outils développeur), puis le **catalogue complet**
   issu du fichier Excel `docs/catalogue/` : 18 domaines, 86 sous-domaines, 40 métiers et ≈ 680 ressources
   (documentation officielle, cours, dépôts GitHub, vidéos YouTube intégrées, certifications).
   Pages : `/domains`, `/domains/{slug}`, `/careers` ; filtre « Domaine » dans le catalogue ; choix du métier dans l'onboarding.
   Détails et régénération : `docs/catalogue/README.md`.
2. Le service ML enregistre une **baseline Content‑Based validée** (démarrage à froid) pour que « Pour vous »
   fonctionne dès le premier jour à partir des préférences déclarées.

| Service | URL |
|---|---|
| Application | http://localhost:3002 |
| API + Swagger | http://localhost:8080/swagger-ui.html |
| Service ML (OpenAPI) | http://localhost:8000/docs |
| MLflow | http://localhost:5000 |
| Prefect | http://localhost:4200 |
| Kafka UI | http://localhost:8085 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3001 (dashboard « Smart Tech Hub — Vue d'ensemble ») |

### Profils Compose (maîtrise de la RAM et du disque)

Tous les composants restent dans le projet ; les profils permettent de ne lancer que ce qui est utile.

| Commande | Services |
|---|---|
| `make core` | postgres, redis, backend, frontend (Kafka désactivé, événements persistés directement) |
| `make data` | core + kafka, kafka-ui |
| `make ml` | core + data + ml-service, mlflow, prefect |
| `make monitoring` | prometheus, grafana |
| `make full` | tout |
| `make df` | occupation disque Docker (`docker system df -v`) |

Rétentions bornées : Kafka 7 jours / 512 Mo par partition, Prometheus 15 jours / 1 Go, logs 3 × 10 Mo par conteneur,
Redis 256 Mo (LRU). Les modèles sont stockés dans le volume `ml-models`, jamais dans l'image.
Sauvegardez PostgreSQL (`pg_dump`) et les volumes `mlflow-data` / `ml-models` avant tout nettoyage.

### Développement sans Docker

```bash
# Backend (PostgreSQL et Redis locaux requis)
cd backend && mvn spring-boot:run
# Service ML
cd ml-service && pip install -r requirements-dev.txt && uvicorn app.main:app --reload
# Frontend (proxy /api → :8080)
cd frontend && npm install && npm run dev      # http://localhost:5173
```

## 3. Démonstration du cycle ML de bout en bout

Au lancement, il n'existe pas d'historique réel. Pour **tester le pipeline** (pas pour remplacer de vraies données) :

```bash
make seed-demo     # 60 utilisateurs et 4 000 événements SYNTHÉTIQUES (synthetic = TRUE)
make train         # entraîne content, item_cf, als, hybrid + baseline popularité, évaluation temporelle
```

Puis dans **Admin → Modèles & MLOps** : comparer Precision/Recall/NDCG/MAP@K, MRR, couverture, diversité,
nouveauté ; valider une version ; la définir comme référence. Dans **Admin → Moteur de recommandation** :
passer « Pour vous » en mode **Automatique** et observer le modèle effectif choisi.
Purge des données synthétiques : `docker compose exec ml-service python -m app.scripts.simulate_interactions --purge`.

## 4. Fonctionnalités

**Visiteur** : catalogue public, recherche plein texte (PostgreSQL `to_tsvector` + `unaccent`) et filtres
(type, technologie, catégorie, niveau, langue, durée, source, date), fiches, listes « Tendances », « Populaires »,
« Nouveautés », « Par technologie ».

**Utilisateur inscrit** : inscription, connexion, réinitialisation de mot de passe, onboarding facultatif
(technologies, niveau, langues, objectifs, consentement au suivi), favoris, notes et avis, progression,
historique, « Pour vous », « Similaires », « Continuer », suppression de l'historique ou du compte.

**Administrateur** : tableau de bord (utilisateurs actifs, recherches, interactions, CTR par liste/modèle/version,
qualité des données), CRUD ressources, import CSV/JSON avec simulation et détection de doublons, catégories,
technologies, sources et connecteurs, journal des imports, vérification des liens cassés, configuration du moteur
par liste, registre des modèles, gestion des utilisateurs, journal d'audit.

### Connecteurs (API officielles uniquement)

| Connecteur | Configuration | Remarques |
|---|---|---|
| GitHub REST API | `GITHUB_TOKEN` facultatif (60 req/h sans jeton) | requête de recherche, ex. `topic:python stars:>500` |
| YouTube Data API v3 | `YOUTUBE_API_KEY` obligatoire | `search.list` coûte 100 unités de quota ; lecteur officiel uniquement |
| Stack Exchange API | aucune clé requise | contenu CC BY‑SA : attribution conservée |

Les sources API sont **désactivées par défaut** : l'administrateur vérifie les conditions d'utilisation (lien fourni)
avant de les activer. Les éléments importés sont « en revue » sauf publication automatique explicite.

## 5. Moteur de recommandation

| Modèle | Données | Usage |
|---|---|---|
| `content` | TF‑IDF (titre, description, technologies, catégorie, tags, type, niveau) + préférences | Pour vous, Similaires, Par technologie — démarrage à froid |
| `item_cf` | Matrice utilisateurs × ressources pondérée, k‑NN cosinus avec shrinkage | Pour vous, Similaires |
| `als` | ALS implicite (Hu‑Koren‑Volinsky), fold‑in des nouveaux utilisateurs | Pour vous |
| `hybrid` | Combinaison pondérée contenu + collaboratif + popularité | Pour vous, Similaires |
| `popularity` / `trending` | Interactions pondérées avec décroissance / accélération sur 7 jours | Populaires, Tendances |
| `recency` / `progress` | Règles | Nouveautés, Continuer |

Chaîne : candidats → scores normalisés → reclassement (fraîcheur, préférences de langue/niveau, diversité MMR) →
filtrage (inactives, déjà vues, favoris, seuil) → journalisation de l'impression (`requestId`, modèle, version, liste)
→ clics rattachés à l'impression pour le CTR.

**Modes** (par liste) :
- **Manuel** : modèle et version choisis ; un modèle entraîné exige une version **validée**.
- **Par défaut** : configuration stable de référence, utilisée aussi comme repli.
- **Automatique** : meilleur modèle **validé** (NDCG@10) parmi ceux compatibles et éligibles selon le volume de
  données (`min-interactions-collab`, `min-users-collab`) ; jamais de candidat non validé ; repli sur le défaut.

Chaque changement est historisé (auteur, date, ancienne/nouvelle configuration, modèle effectif, raison).
Si le service ML est indisponible, le backend bascule sur une popularité calculée en SQL (métrique
`sth_recommendation_fallback_total`, alerte Prometheus).

**Pondération initiale des interactions** (paramètres expérimentaux, tracés dans MLflow) : favori 4,
progression terminée 5, démarrage 3, ouverture de la source 2, clic sur recommandation 1,5, consultation 1
(0,5 si < 5 s — jamais interprété comme un rejet), note (score − 3) × 1,5.

## 6. MLOps

- Séparation **temporelle** train/test (quantile 80 % des dates) : aucun événement futur pour prédire le passé.
- Métriques : Precision@K, Recall@K, NDCG@K, MAP@K, MRR (K = 5, 10, 20), couverture, diversité intra‑liste, nouveauté.
- **Porte de qualité** : un candidat doit atteindre ≥ 95 % du NDCG@10 de la baseline popularité avec au moins
  `GATE_MIN_EVAL_USERS` utilisateurs évalués.
- Artefacts versionnés (`/models/<modèle>/<version>/model.joblib` + `metadata.json`), runs MLflow (paramètres,
  métriques, artefacts), registre `model_versions` / `model_evaluations` partagé avec le backend.
- Prefect : `retrain` toutes les 6 h si ≥ `RETRAIN_MIN_NEW_EVENTS` nouvelles interactions, `link-check` nocturne,
  `drift-monitor` quotidien (PSI des catégories consultées ; réentraînement forcé si PSI ≥ 0,25).
- Monitoring : latence p50/p95 des API, taux de repli, latence d'inférence par modèle, événements par type, JVM.

## 7. API principales

| Méthode | Route | Accès |
|---|---|---|
| GET | `/api/resources?q=&type=&technology=&category=&level=&language=&maxDuration=&source=&sort=` | public |
| GET | `/api/resources/{id}` · `/api/resources/{id}/ratings` | public |
| PUT/DELETE | `/api/resources/{id}/favorite` · PUT `/rating` · PUT `/progress` | utilisateur |
| POST | `/api/events` | public (utilisateur déduit du JWT) |
| GET | `/api/recommendations?slot=for-you\|similar\|popular\|trending\|by-technology\|new\|continue` | public |
| GET/PUT | `/api/me`, `/api/me/preferences`, `/api/me/favorites`, `/api/me/history`, DELETE `/api/me` | utilisateur |
| GET | `/api/admin/recommendation-config` · PUT `/api/admin/recommendation-config/{slot}` | admin |
| GET | `/api/admin/models` · PATCH `/models/{id}/status` · POST `/models/{id}/default` · POST `/models/train` | admin |
| POST | `/api/admin/resources/import?dryRun=` · `/api/admin/sources/{id}/sync` · `/api/admin/link-check` | admin |
| GET | `/api/admin/dashboard` · `/api/admin/ingestion-jobs` · `/api/admin/audit` | admin |

Documentation complète : Swagger UI.

## 8. Sécurité, confidentialité et gouvernance

- JWT HS256 (secret ≥ 32 octets hors code), BCrypt (coût 12), rôles vérifiés côté serveur, CORS restreint,
  limitation de débit sur `/api/auth/**` et `/api/events`, jeton interne pour les appels service‑à‑service.
- Validation des entrées (Bean Validation), erreurs normalisées, journal d'audit des actions sensibles.
- Collecte minimale ; suivi passif désactivable par l'utilisateur ; rétention des événements 365 jours (purge
  planifiée) ; suppression de l'historique et du compte.
- Chaque ressource conserve URL canonique, provenance, identifiant externe, dates de collecte/vérification, licence
  et statut de licence ; aucun contenu tiers n'est hébergé.
- En production : HTTPS (reverse proxy), secrets via un gestionnaire dédié, sauvegardes PostgreSQL planifiées.

## 9. Tests

```bash
cd ml-service && python -m pytest -q     # métriques, modèles, split temporel, API, porte de qualité
cd frontend  && npm test                 # composants
cd backend   && mvn test                 # règles des modes de sélection, normalisation des URL
```

## 10. Structure

```
backend/        Spring Boot (config, security, domain, repo, service, connector, web, db/migration, seed)
ml-service/     FastAPI (data, models, evaluation, rerank, registry, service, scripts, tests)
frontend/       React (api, context, components, pages, pages/admin)
orchestration/  Flows Prefect
monitoring/     Prometheus (règles d'alerte) et Grafana (provisioning + dashboard)
docs/uml/       Cas d'utilisation, classes, séquence, activité, déploiement (PlantUML)
docs/samples/   Exemples d'import CSV / JSON
```

## 11. Limites connues

- Le temps passé sur un site tiers n'est pas mesurable : seuls le clic sortant et le temps passé sur la fiche sont collectés.
- Les seuils (poids, porte de qualité, volume minimal pour le collaboratif) sont des valeurs initiales à calibrer.
- L'envoi d'email (réinitialisation de mot de passe) n'est pas configuré : le lien est écrit dans les logs du backend.
- La limitation de débit est en mémoire (une instance) ; à remplacer par un compteur Redis en multi‑instances.
- Le déploiement canary / A‑B est prévu par l'architecture (traçabilité par `requestId`) mais non automatisé.

## Utilisateurs démo (profils distincts)

Pour démontrer le filtrage collaboratif (item-kNN, ALS, hybride), un script crée **72 comptes démo** :
12 profils métiers contrastés (Data Scientist, Frontend, Backend Java, DevOps, SOC, Data Engineer, Mobile,
BI, IoT, IA/LLM, Jeux vidéo, Administrateur systèmes) × 1 compte vitrine + 5 comptes de cohorte.
Chaque profil a son métier, son niveau, ses langues, ses types de ressources préférés et ne consulte que les
sous-domaines de son métier (+ 8 % vers un métier voisin). Historique sur 90 jours : vues, lecture vidéo
(temps regardé), lecture de documentation, exploration de dépôts, favoris, notes, progression, recherches.

```bash
docker compose exec ml-service python -m app.scripts.demo_users          # (re)crée les comptes démo
docker compose exec ml-service python -m app.scripts.train_all --auto-approve
docker compose exec ml-service python -m app.scripts.demo_users --purge  # tout supprimer
```

Connexion : `yassine.benali@demo.sth.local`, `salma.idrissi@demo.sth.local`, `omar.tazi@demo.sth.local`,
`imane.alaoui@demo.sth.local`, `karim.ouazzani@demo.sth.local`, `nadia.chraibi@demo.sth.local`,
`hamza.el-fassi@demo.sth.local`, `leila.bennani@demo.sth.local`, `mehdi.lahlou@demo.sth.local`,
`sara.amrani@demo.sth.local`, `anas.berrada@demo.sth.local`, `rachid.ziani@demo.sth.local` — mot de passe `Demo@2026`.
Les événements sont marqués `synthetic = TRUE` et les comptes utilisent le domaine `@demo.sth.local`.
