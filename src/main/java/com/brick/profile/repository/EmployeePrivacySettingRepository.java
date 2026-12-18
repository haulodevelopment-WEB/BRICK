package com.brick.profile.repository;

import com.brick.profile.entity.EmployeePrivacySetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EmployeePrivacySettingRepository extends JpaRepository<EmployeePrivacySetting, UUID> {

    Optional<EmployeePrivacySetting> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
