# Raccourcis Docker Compose (profils core | data | ml | monitoring | full)
COMPOSE = docker compose

.PHONY: env core data ml monitoring full down logs ps df seed-demo train test

env:
	@test -f .env || cp .env.example .env && echo ".env prêt — pensez à changer les secrets"

core: env          ## Postgres + Redis + Backend + Frontend (Kafka désactivé)
	KAFKA_ENABLED=false $(COMPOSE) --profile core up -d --build

data: env          ## core + Kafka
	$(COMPOSE) --profile core --profile data up -d --build

ml: env            ## core + Kafka + ML (FastAPI, MLflow, Prefect)
	$(COMPOSE) --profile core --profile data --profile ml up -d --build

monitoring: env    ## Prometheus + Grafana
	$(COMPOSE) --profile monitoring up -d

full: env          ## Toute la plateforme
	$(COMPOSE) --profile full up -d --build

down:
	$(COMPOSE) --profile full down

logs:
	$(COMPOSE) --profile full logs -f --tail=100

ps:
	$(COMPOSE) --profile full ps

df:                ## Contrôle de l'espace disque Docker
	docker system df -v | head -60

demo-users:        ## 72 utilisateurs démo (12 profils métiers distincts) + interactions, mot de passe Demo@2026
	$(COMPOSE) exec ml-service python -m app.scripts.demo_users

demo-purge:        ## Supprime les utilisateurs démo et toutes leurs interactions
	$(COMPOSE) exec ml-service python -m app.scripts.demo_users --purge

seed-demo:         ## Interactions SYNTHÉTIQUES pour tester le pipeline ML (marquées synthetic=true)
	$(COMPOSE) exec ml-service python -m app.scripts.simulate_interactions --users 60 --events 4000

train:             ## Lance un entraînement + évaluation de tous les modèles
	$(COMPOSE) exec ml-service python -m app.scripts.train_all

test:
	cd ml-service && python -m pytest -q
	cd frontend && npm test --silent
	cd backend && mvn -q test
