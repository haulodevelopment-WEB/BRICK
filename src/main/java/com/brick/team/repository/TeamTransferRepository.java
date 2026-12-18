package com.brick.team.repository;

import com.brick.team.entity.TeamTransfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TeamTransferRepository extends JpaRepository<TeamTransfer, UUID> {

    @Query("SELECT tt FROM TeamTransfer tt " +
           "LEFT JOIN FETCH tt.fromDepartment " +
           "JOIN FETCH tt.toDepartment " +
           "LEFT JOIN FETCH tt.previousLead " +
           "LEFT JOIN FETCH tt.newLead " +
           "LEFT JOIN FETCH tt.transferredBy " +
           "WHERE tt.team.id = :teamId AND tt.organization.id = :orgId " +
           "ORDER BY tt.createdAt DESC")
    List<TeamTransfer> findByTeamIdAndOrganizationIdWithDetails(
            @Param("teamId") UUID teamId, @Param("orgId") UUID orgId);
}
