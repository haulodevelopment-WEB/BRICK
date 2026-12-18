package com.brick.department.repository;

import com.brick.department.entity.DepartmentHeadAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentHeadAssignmentRepository extends JpaRepository<DepartmentHeadAssignment, UUID> {

    Optional<DepartmentHeadAssignment> findByDepartmentIdAndRoleTypeAndActiveTrue(UUID departmentId, String roleType);

    @Query("SELECT dha FROM DepartmentHeadAssignment dha " +
           "JOIN FETCH dha.employee " +
           "WHERE dha.department.id = :deptId " +
           "ORDER BY dha.assignedAt DESC")
    List<DepartmentHeadAssignment> findByDepartmentIdWithEmployee(@Param("deptId") UUID deptId);

    boolean existsByDepartmentIdAndEmployeeIdAndActiveTrue(UUID departmentId, UUID employeeId);

    @Query("SELECT dha FROM DepartmentHeadAssignment dha " +
           "JOIN FETCH dha.department " +
           "WHERE dha.organization.id = :orgId AND dha.employee.id = :empId AND dha.active = true")
    List<DepartmentHeadAssignment> findActiveByOrganizationIdAndEmployeeId(
            @Param("orgId") UUID orgId, @Param("empId") UUID empId);

    void deleteByOrganizationIdAndEmployeeId(UUID organizationId, UUID employeeId);
}
