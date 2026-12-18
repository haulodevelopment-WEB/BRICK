package com.brick.team.repository;

import com.brick.team.entity.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    @Query("SELECT t FROM Team t " +
           "LEFT JOIN FETCH t.department " +
           "LEFT JOIN FETCH t.teamLead " +
           "LEFT JOIN FETCH t.assistantTeamLead " +
           "LEFT JOIN FETCH t.reportingManager " +
           "WHERE t.organization.id = :orgId " +
           "ORDER BY t.createdAt DESC")
    List<Team> findByOrganizationIdWithDetails(@Param("orgId") UUID orgId);

    @Query("SELECT DISTINCT t FROM Team t " +
           "LEFT JOIN FETCH t.department d " +
           "LEFT JOIN FETCH t.teamLead tl " +
           "LEFT JOIN FETCH t.assistantTeamLead atl " +
           "LEFT JOIN d.departmentHead dh " +
           "LEFT JOIN d.headEmployee dhe " +
           "LEFT JOIN d.assistantDepartmentHead dadh " +
           "WHERE t.organization.id = :orgId " +
           "AND (" +
           "  (:empId IS NOT NULL AND tl.id = :empId) " +
           "  OR (:empId IS NOT NULL AND atl IS NOT NULL AND atl.id = :empId) " +
           "  OR (:empId IS NOT NULL AND EXISTS (SELECT tm.id FROM TeamMember tm WHERE tm.team = t AND tm.employee.id = :empId AND tm.status = 'ACTIVE')) " +
           "  OR (:empId IS NOT NULL AND EXISTS (SELECT tla.id FROM TeamLeadAssignment tla WHERE tla.team = t AND tla.leadEmployee.id = :empId AND tla.active = true)) " +
           "  OR (d IS NOT NULL AND (" +
           "    (dh IS NOT NULL AND dh.id = :userId) " +
           "    OR (:empId IS NOT NULL AND dhe IS NOT NULL AND dhe.id = :empId) " +
           "    OR (:empId IS NOT NULL AND dadh IS NOT NULL AND dadh.id = :empId) " +
           "    OR (:empId IS NOT NULL AND EXISTS (SELECT dha.id FROM DepartmentHeadAssignment dha WHERE dha.department = d AND dha.employee.id = :empId AND dha.active = true))" +
           "  ))" +
           ") " +
           "ORDER BY t.createdAt DESC")
    List<Team> findScopedTeamsForUser(
            @Param("orgId") UUID orgId,
            @Param("empId") UUID empId,
            @Param("userId") UUID userId);

    List<Team> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    Optional<Team> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Team> findFirstByLogoUrl(String logoUrl);

    @Query("SELECT t FROM Team t " +
           "LEFT JOIN FETCH t.department " +
           "LEFT JOIN FETCH t.teamLead " +
           "LEFT JOIN FETCH t.assistantTeamLead " +
           "LEFT JOIN FETCH t.reportingManager " +
           "LEFT JOIN FETCH t.createdBy " +
           "WHERE t.id = :id AND t.organization.id = :orgId")
    Optional<Team> findByIdAndOrganizationIdWithDetails(@Param("id") UUID id, @Param("orgId") UUID orgId);

    List<Team> findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(UUID departmentId, UUID organizationId);

    long countByDepartmentIdAndStatus(UUID departmentId, String status);

    long countByOrganizationIdAndStatus(UUID organizationId, String status);

    boolean existsByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(UUID organizationId, String name, UUID id);

    boolean existsByOrganizationIdAndCodeIgnoreCase(UUID organizationId, String code);

    boolean existsByOrganizationIdAndCodeIgnoreCaseAndIdNot(UUID organizationId, String code, UUID id);

    long countByOrganizationId(UUID organizationId);

    boolean existsByOrganizationIdAndTeamLeadId(UUID organizationId, UUID teamLeadId);

    @Modifying
    @Query("UPDATE Team t SET t.assistantTeamLead = NULL WHERE t.organization.id = :orgId AND t.assistantTeamLead.id = :empId")
    void clearAssistantLeadByEmployeeId(@Param("orgId") UUID orgId, @Param("empId") UUID empId);

    @Modifying
    @Query("UPDATE Team t SET t.reportingManager = NULL WHERE t.organization.id = :orgId AND t.reportingManager.id = :empId")
    void clearReportingManagerByEmployeeId(@Param("orgId") UUID orgId, @Param("empId") UUID empId);
}
