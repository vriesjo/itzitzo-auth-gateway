.PHONY: run-service run-ui build test up down up-postgres up-redis redis-cli

COMPOSE = docker compose -f service/docker-compose.yml --profile dev

run-service:
	./run-service.sh

run-ui:
	./gradlew :ui:bootRun --no-daemon

build:
	./gradlew clean build --no-daemon

test:
	./gradlew test --no-daemon

up:
	$(COMPOSE) up -d --wait postgres redis otel-collector prometheus

down:
	$(COMPOSE) down

up-postgres:
	$(COMPOSE) up -d --wait postgres

up-redis:
	$(COMPOSE) up -d --wait redis

redis-cli:
	$(COMPOSE) exec -it redis redis-cli
