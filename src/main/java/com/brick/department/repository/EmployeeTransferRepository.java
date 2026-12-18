package com.brick.department.repository;

import com.brick.department.entity.EmployeeTransfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EmployeeTransferRepository extends JpaRepository<EmployeeTransfer, UUID> {

    @Query("SELECT et FROM EmployeeTransfer et " +
           "LEFT JOIN FETCH et.fromDepartment " +
           "JOIN FETCH et.toDepartment " +
           "LEFT JOIN FETCH et.transferredBy " +
           "WHERE et.employee.id = :empId AND et.organization.id = :orgId " +
           "ORDER BY et.createdAt DESC")
    List<EmployeeTransfer> findByEmployeeIdAndOrganizationIdWithDetails(
            @Param("empId") UUID empId, @Param("orgId") UUID orgId);

    void deleteByOrganizationIdAndEmployeeId(UUID organizationId, UUID employeeId);
}
