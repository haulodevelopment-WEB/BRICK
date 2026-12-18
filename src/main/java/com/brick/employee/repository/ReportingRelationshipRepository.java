package com.brick.employee.repository;

import com.brick.employee.entity.ReportingRelationship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReportingRelationshipRepository extends JpaRepository<ReportingRelationship, UUID> {

    List<ReportingRelationship> findByOrganizationIdAndEmployeeUserIdAndStatus(
            UUID organizationId, UUID employeeUserId, String status);

    @Query("SELECT r FROM ReportingRelationship r JOIN FETCH r.employeeUser JOIN FETCH r.managerUser " +
            "LEFT JOIN FETCH r.createdBy " +
            "WHERE r.organization.id = :orgId AND r.employeeUser.id = :empUserId ORDER BY r.effectiveFrom DESC")
    List<ReportingRelationship> findHistoryByOrganizationIdAndEmployeeUserId(
            @Param("orgId") UUID orgId, @Param("empUserId") UUID empUserId);

    @Query("SELECT r FROM ReportingRelationship r JOIN FETCH r.employeeUser JOIN FETCH r.managerUser " +
            "WHERE r.organization.id = :orgId AND r.status = 'ACTIVE'")
    List<ReportingRelationship> findAllActiveByOrganizationId(@Param("orgId") UUID orgId);
}
