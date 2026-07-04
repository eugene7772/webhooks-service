# Kubernetes deployment MVP

Этап 8 добавляет минимальную production-readiness упаковку:

- Dockerfile для каждого микросервиса;
- Kubernetes manifests для трех приложений;
- readiness/liveness probes;
- resource requests/limits;
- PodDisruptionBudget;
- HPA для Gateway и Router;
- ConfigMap/Secret для внешней конфигурации.

## Что реализовано

Dockerfiles:

- `services/webhook-gateway/Dockerfile`;
- `services/event-router/Dockerfile`;
- `services/event-audit-api/Dockerfile`.

Kubernetes base:

- `deploy/k8s/base/namespace.yaml`;
- `deploy/k8s/base/configmap.yaml`;
- `deploy/k8s/base/secret.example.yaml`;
- `deploy/k8s/base/webhook-gateway.yaml`;
- `deploy/k8s/base/event-router.yaml`;
- `deploy/k8s/base/event-audit-api.yaml`;
- `deploy/k8s/base/kustomization.yaml`.

## Архитектурное решение

Kafka, PostgreSQL и Redis не разворачиваются в Kubernetes manifests приложения.

Причина:

- для production такие компоненты обычно запускаются как managed services или через operators;
- в учебном MVP важно показать stateless deployment приложений;
- Stateful-инфраструктуру лучше не смешивать с manifests микросервисов без отдельного этапа проектирования.

## Реплики

Gateway:

- `replicas: 2`;
- HPA `minReplicas: 2`, `maxReplicas: 10`;
- масштабируется горизонтально, потому что не хранит состояние в pod.

Router:

- `replicas: 2`;
- HPA `minReplicas: 2`, `maxReplicas: 10`;
- масштабируется через Kafka consumer group.

Audit API:

- `replicas: 1`;
- без HPA в MVP.

Причина: текущий MVP публикует config snapshot при старте Audit API. Несколько replicas могут дублировать snapshot-публикацию. Это безопасно для compacted topics при одинаковых ключах, но до transactional outbox/leader election лучше держать одну replica.

## Probes

Все сервисы используют:

```text
/actuator/health/liveness
/actuator/health/readiness
```

Gateway и Router readiness не должны становиться `UP`, пока сервис не получил конфигурацию из Kafka.

## Graceful shutdown

В manifests задано:

- `terminationGracePeriodSeconds`;
- `preStop sleep`;
- Spring Boot `server.shutdown=graceful` уже включен в `application.yml`.

Это снижает риск обрыва HTTP-запросов и Kafka processing при rolling update.

## Ограничения MVP

В этап 8 сознательно не включены:

- Ingress;
- cert-manager/TLS;
- NetworkPolicy;
- ServiceMonitor для Prometheus Operator;
- Kafka/PostgreSQL/Redis operators;
- Helm chart;
- overlays `dev/stage/prod`;
- CI/CD image publishing.

Эти пункты остаются post-MVP, потому что требуют отдельной инфраструктурной модели.
