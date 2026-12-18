package com.brick.employee.repository;

import com.brick.employee.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {
    List<Department> findByOrganizationIdOrderBySortOrderAsc(UUID organizationId);

    @Query("SELECT d FROM Department d " +
           "LEFT JOIN FETCH d.departmentHead " +
           "LEFT JOIN FETCH d.headEmployee " +
           "LEFT JOIN FETCH d.assistantDepartmentHead " +
           "LEFT JOIN FETCH d.reportingManager " +
           "LEFT JOIN FETCH d.parentDepartment " +
           "LEFT JOIN FETCH d.createdBy " +
           "WHERE d.organization.id = :orgId " +
           "ORDER BY d.sortOrder ASC, d.createdAt DESC")
    List<Department> findByOrganizationIdWithDetails(@Param("orgId") UUID orgId);

    @Query("SELECT d FROM Department d " +
           "LEFT JOIN FETCH d.departmentHead " +
           "LEFT JOIN FETCH d.headEmployee " +
           "LEFT JOIN FETCH d.assistantDepartmentHead " +
           "LEFT JOIN FETCH d.reportingManager " +
           "LEFT JOIN FETCH d.parentDepartment " +
           "LEFT JOIN FETCH d.createdBy " +
           "WHERE d.id = :id AND d.organization.id = :orgId")
    Optional<Department> findByIdAndOrganizationIdWithDetails(@Param("id") UUID id, @Param("orgId") UUID orgId);

    Optional<Department> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Department> findByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);
    Optional<Department> findFirstByCoverImageUrl(String coverImageUrl);
    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(UUID organizationId, String name, UUID id);
    boolean existsByOrganizationIdAndDepartmentCodeIgnoreCase(UUID organizationId, String departmentCode);
    List<Department> findByOrganizationIdAndParentDepartmentId(UUID organizationId, UUID parentDepartmentId);
    long countByOrganizationId(UUID organizationId);
    long countByOrganizationIdAndStatus(UUID organizationId, String status);

    boolean existsByOrganizationIdAndHeadEmployeeId(UUID organizationId, UUID headEmployeeId);

    @Modifying
    @Query("UPDATE Department d SET d.assistantDepartmentHead = NULL WHERE d.organization.id = :orgId AND d.assistantDepartmentHead.id = :empId")
    void clearAssistantHeadByEmployeeId(@Param("orgId") UUID orgId, @Param("empId") UUID empId);

    @Modifying
    @Query("UPDATE Department d SET d.reportingManager = NULL WHERE d.organization.id = :orgId AND d.reportingManager.id = :empId")
    void clearReportingManagerByEmployeeId(@Param("orgId") UUID orgId, @Param("empId") UUID empId);
}
