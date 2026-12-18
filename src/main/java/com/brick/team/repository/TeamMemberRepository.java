package com.brick.team.repository;

import com.brick.team.entity.TeamMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeamMemberRepository extends JpaRepository<TeamMember, UUID> {

    @Query("SELECT tm FROM TeamMember tm " +
           "JOIN FETCH tm.employee e " +
           "LEFT JOIN FETCH e.department " +
           "WHERE tm.team.id = :teamId AND tm.status = 'ACTIVE' " +
           "ORDER BY tm.joinedDate ASC, tm.createdAt ASC")
    List<TeamMember> findByTeamIdWithEmployee(@Param("teamId") UUID teamId);

    @Query("SELECT tm FROM TeamMember tm " +
           "JOIN FETCH tm.employee e " +
           "LEFT JOIN FETCH e.department " +
           "WHERE tm.team.id = :teamId AND (:status = 'ALL' OR tm.status = :status) " +
           "ORDER BY tm.joinedDate ASC, tm.createdAt ASC")
    List<TeamMember> findByTeamIdAndStatusWithEmployee(@Param("teamId") UUID teamId, @Param("status") String status);

    @Query("SELECT tm FROM TeamMember tm " +
           "JOIN FETCH tm.team t " +
           "LEFT JOIN FETCH t.department " +
           "WHERE tm.organization.id = :orgId AND tm.employee.id = :empId AND tm.status = 'ACTIVE'")
    List<TeamMember> findActiveByOrganizationIdAndEmployeeId(@Param("orgId") UUID orgId, @Param("empId") UUID empId);

    @Query("SELECT tm FROM TeamMember tm " +
           "JOIN FETCH tm.employee e " +
           "JOIN FETCH tm.team t " +
           "WHERE tm.organization.id = :orgId AND tm.status = 'ACTIVE'")
    List<TeamMember> findAllActiveByOrganizationId(@Param("orgId") UUID orgId);

    @Query("SELECT COUNT(DISTINCT tm.employee.id) FROM TeamMember tm " +
           "WHERE tm.organization.id = :orgId AND tm.status = 'ACTIVE'")
    long countDistinctActiveMembersByOrganizationId(@Param("orgId") UUID orgId);

    List<TeamMember> findByTeamId(UUID teamId);

    List<TeamMember> findByOrganizationIdAndEmployeeId(UUID organizationId, UUID employeeId);

    Optional<TeamMember> findByTeamIdAndEmployeeId(UUID teamId, UUID employeeId);

    Optional<TeamMember> findByTeamIdAndEmployeeIdAndStatus(UUID teamId, UUID employeeId, String status);

    boolean existsByTeamIdAndEmployeeIdAndStatus(UUID teamId, UUID employeeId, String status);

    long countByTeamIdAndStatus(UUID teamId, String status);

    long countByTeamId(UUID teamId);

    void deleteByOrganizationIdAndEmployeeId(UUID organizationId, UUID employeeId);
}
