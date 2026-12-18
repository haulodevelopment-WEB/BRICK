package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdatePolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DailyUpdatePolicyRepository extends JpaRepository<DailyUpdatePolicy, UUID> {
    Optional<DailyUpdatePolicy> findByOrganizationIdAndProjectIdIsNull(UUID organizationId);
    Optional<DailyUpdatePolicy> findByOrganizationIdAndProjectId(UUID organizationId, UUID projectId);
}
