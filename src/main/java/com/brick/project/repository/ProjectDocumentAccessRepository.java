package com.brick.project.repository;

import com.brick.project.entity.ProjectDocumentAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectDocumentAccessRepository extends JpaRepository<ProjectDocumentAccess, UUID> {

    List<ProjectDocumentAccess> findByOrganizationIdAndProjectIdAndStatus(
            UUID organizationId, UUID projectId, String status);

    List<ProjectDocumentAccess> findByGrantIdAndStatus(UUID grantId, String status);

    @Query("SELECT pda FROM ProjectDocumentAccess pda " +
           "LEFT JOIN FETCH pda.grant g " +
           "WHERE pda.organization.id = :orgId AND pda.document.id = :docId AND pda.status = 'ACTIVE'")
    List<ProjectDocumentAccess> findActiveByOrganizationIdAndDocumentId(
            @Param("orgId") UUID orgId, @Param("docId") UUID docId);
}
