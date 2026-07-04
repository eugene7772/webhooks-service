# Kubernetes deployment MVP

Этот каталог содержит базовые Kubernetes manifests для трех приложений:

- `webhook-gateway`;
- `event-router`;
- `event-audit-api`.

Kafka, PostgreSQL и Redis в этих manifests не разворачиваются. Для MVP приложения подключаются к уже существующей инфраструктуре через `ConfigMap`:

- `KAFKA_BOOTSTRAP_SERVERS`;
- `REDIS_HOST`;
- `REDIS_PORT`;
- `POSTGRES_URL`;
- `POSTGRES_USER`.

Секреты передаются через `Secret`:

- `POSTGRES_PASSWORD`;
- `GENERIC_DEV_API_KEY`;
- `TELEGRAM_PROD_WEBHOOK_SECRET`.

## Build Docker images

Из корня репозитория:

```bash
docker build -t webhooks/webhook-gateway:0.0.1-SNAPSHOT services/webhook-gateway
docker build -t webhooks/event-router:0.0.1-SNAPSHOT services/event-router
docker build -t webhooks/event-audit-api:0.0.1-SNAPSHOT services/event-audit-api
```

Для локального `minikube` перед build нужно переключить Docker environment:

```bash
minikube docker-env
```

Затем выполнить команды, которые выведет `minikube`.

## Configure environment

Перед применением manifests нужно отредактировать:

```text
deploy/k8s/base/configmap.yaml
deploy/k8s/base/secret.example.yaml
```

Для production нельзя хранить реальные секреты в git. Файл `secret.example.yaml` предназначен только для локальной разработки и учебного запуска.

## Apply

```bash
kubectl apply -k deploy/k8s/base
```

## Check rollout

```bash
kubectl -n webhooks get pods
kubectl -n webhooks get svc
kubectl -n webhooks rollout status deployment/webhook-gateway
kubectl -n webhooks rollout status deployment/event-router
kubectl -n webhooks rollout status deployment/event-audit-api
```

## Port-forward

Gateway:

```bash
kubectl -n webhooks port-forward svc/webhook-gateway 8080:8080
```

Audit API:

```bash
kubectl -n webhooks port-forward svc/event-audit-api 8082:8082
```

Router не имеет публичного бизнес REST API, но его actuator можно проверить так:

```bash
kubectl -n webhooks port-forward svc/event-router 8081:8081
```

## Probes

Все сервисы используют:

```text
/actuator/health/liveness
/actuator/health/readiness
```

Gateway и Router readiness зависят от загрузки config cache из compacted Kafka topics. Если конфигурационные topics пустые, pod останется `NotReady`.

## Scaling

В MVP:

- Gateway: `replicas: 2`, HPA `2..10`;
- Router: `replicas: 2`, HPA `2..10`;
- Audit API: `replicas: 1`.

Audit API оставлен в 1 replica, потому что в MVP config snapshot publisher запускается на старте приложения. Масштабирование Audit API лучше включать после transactional outbox или leader election.

## Production gaps

После MVP нужно доработать:

- real secret management: Vault, External Secrets или cloud secret manager;
- Kafka/PostgreSQL/Redis operators или managed services;
- Ingress;
- NetworkPolicy;
- ServiceMonitor для Prometheus Operator;
- отдельные overlays `dev/stage/prod`;
- image registry и CI/CD pipeline.
