package com.brick.employee.repository;

import com.brick.employee.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {
    List<Employee> findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(UUID organizationId);
    Optional<Employee> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Employee> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
    Optional<Employee> findByOrganizationIdAndEmailIgnoreCase(UUID organizationId, String email);
    Optional<Employee> findFirstByAvatarUrl(String avatarUrl);
    List<Employee> findByOrganizationIdAndDepartmentIdOrderBySortOrderAsc(UUID organizationId, UUID departmentId);
    long countByOrganizationId(UUID organizationId);
    long countByOrganizationIdAndStatus(UUID organizationId, String status);
    long countByOrganizationIdAndStatusAndCreatedAtBetween(UUID organizationId, String status, Instant fromTs, Instant toTs);

    @Query("SELECT e FROM Employee e WHERE e.organization.id = :orgId AND (" +
            "LOWER(e.fullName) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(e.email) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(e.jobTitle) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(e.departmentName) LIKE LOWER(CONCAT('%', :query, '%'))" +
            ") ORDER BY e.sortOrder ASC")
    List<Employee> searchEmployees(@Param("orgId") UUID orgId, @Param("query") String query);
}
