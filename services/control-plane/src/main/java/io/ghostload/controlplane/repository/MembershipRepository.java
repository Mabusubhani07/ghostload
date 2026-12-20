package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.MembershipEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MembershipRepository extends JpaRepository<MembershipEntity, String> {
    List<MembershipEntity> findByUserId(String userId);
    List<MembershipEntity> findByOrganizationId(String organizationId);
    Optional<MembershipEntity> findByOrganizationIdAndUserId(String organizationId, String userId);
}
