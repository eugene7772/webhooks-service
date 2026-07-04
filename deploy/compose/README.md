# Local infrastructure

Запуск инфраструктуры:

```bash
docker compose --env-file ../../.env.example -f deploy/compose/docker-compose.yml up -d
```

Сервисы запускаются отдельно из IDE или Maven:

```bash
cd services/webhook-gateway
mvn spring-boot:run
```

```bash
cd services/event-router
mvn spring-boot:run
```

```bash
cd services/event-audit-api
mvn spring-boot:run
```

Локальные endpoints:

```text
Gateway   http://localhost:8080/actuator/health
Router    http://localhost:8081/actuator/health
Audit API http://localhost:8082/actuator/health
Kafka UI  http://localhost:8085
Prometheus http://localhost:9090
Grafana    http://localhost:3000
```

Grafana local credentials:

```text
admin / admin
```

Prometheus scrapes locally started Spring Boot services through `host.docker.internal`:

```text
Gateway   host.docker.internal:8080/actuator/prometheus
Router    host.docker.internal:8081/actuator/prometheus
Audit API host.docker.internal:8082/actuator/prometheus
```
