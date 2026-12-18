package com.brick.department.repository;

import com.brick.department.entity.DepartmentMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentMemberRepository extends JpaRepository<DepartmentMember, UUID> {

    @Query("SELECT dm FROM DepartmentMember dm " +
           "JOIN FETCH dm.employee e " +
           "WHERE dm.department.id = :deptId AND dm.membershipStatus = :status " +
           "ORDER BY dm.joinedAt DESC")
    List<DepartmentMember> findByDepartmentIdAndStatusWithEmployee(
            @Param("deptId") UUID deptId, @Param("status") String status);

    @Query("SELECT dm FROM DepartmentMember dm " +
           "JOIN FETCH dm.employee e " +
           "WHERE dm.organization.id = :orgId AND dm.membershipStatus = 'ACTIVE'")
    List<DepartmentMember> findAllActiveByOrganizationId(@Param("orgId") UUID orgId);

    Optional<DepartmentMember> findByDepartmentIdAndEmployeeIdAndMembershipStatus(
            UUID departmentId, UUID employeeId, String membershipStatus);

    Optional<DepartmentMember> findFirstByOrganizationIdAndEmployeeIdAndMembershipStatusAndPrimaryTrue(
            UUID organizationId, UUID employeeId, String membershipStatus);

    @Query("SELECT COUNT(DISTINCT dm.employee.id) FROM DepartmentMember dm " +
           "WHERE dm.organization.id = :orgId AND dm.membershipStatus = 'ACTIVE'")
    long countDistinctActiveEmployeesByOrganizationId(@Param("orgId") UUID orgId);

    long countByDepartmentIdAndMembershipStatus(UUID departmentId, String membershipStatus);

    boolean existsByDepartmentIdAndEmployeeIdAndMembershipStatus(
            UUID departmentId, UUID employeeId, String membershipStatus);

    List<DepartmentMember> findByOrganizationIdAndEmployeeIdOrderByJoinedAtDesc(
            UUID organizationId, UUID employeeId);

    void deleteByOrganizationIdAndEmployeeId(UUID organizationId, UUID employeeId);
}
