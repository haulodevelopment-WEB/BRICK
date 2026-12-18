package com.brick.team.repository;

import com.brick.team.entity.TeamLeadAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeamLeadAssignmentRepository extends JpaRepository<TeamLeadAssignment, UUID> {

    @Query("SELECT tla FROM TeamLeadAssignment tla " +
           "JOIN FETCH tla.leadEmployee " +
           "LEFT JOIN FETCH tla.assignedBy " +
           "WHERE tla.team.id = :teamId " +
           "ORDER BY tla.assignedAt DESC")
    List<TeamLeadAssignment> findByTeamIdWithDetails(@Param("teamId") UUID teamId);

    Optional<TeamLeadAssignment> findByTeamIdAndRoleTypeAndActiveTrue(UUID teamId, String roleType);

    List<TeamLeadAssignment> findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(UUID organizationId, UUID leadEmployeeId);

    boolean existsByTeamIdAndLeadEmployeeIdAndActiveTrue(UUID teamId, UUID leadEmployeeId);

    List<TeamLeadAssignment> findByTeamId(UUID teamId);

    void deleteByOrganizationIdAndLeadEmployeeId(UUID organizationId, UUID leadEmployeeId);
}
