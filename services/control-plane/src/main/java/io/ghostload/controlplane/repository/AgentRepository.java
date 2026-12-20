package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.AgentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AgentRepository extends JpaRepository<AgentEntity, String> {
    Optional<AgentEntity> findByEnvironmentIdAndAgentId(String environmentId, String agentId);
    List<AgentEntity> findByOrganizationIdAndEnvironmentIdOrderByLastHeartbeatAtDesc(String organizationId, String environmentId);
}
