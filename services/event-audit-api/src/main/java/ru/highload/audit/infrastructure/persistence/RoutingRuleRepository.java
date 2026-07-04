package ru.highload.audit.infrastructure.persistence;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RoutingRuleRepository extends JpaRepository<RoutingRuleEntity, UUID> {

    @Override
    @EntityGraph(attributePaths = "source")
    List<RoutingRuleEntity> findAll();
}
