package com.brick.inbox.repository;

import com.brick.inbox.entity.InboxActionHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface InboxActionHistoryRepository extends JpaRepository<InboxActionHistory, UUID> {

    @Query("SELECT h FROM InboxActionHistory h " +
           "LEFT JOIN FETCH h.actorUser " +
           "WHERE h.inboxAction.id = :actionId AND h.organization.id = :orgId " +
           "ORDER BY h.createdAt ASC")
    List<InboxActionHistory> findHistoryForAction(@Param("actionId") UUID actionId, @Param("orgId") UUID orgId);

    void deleteByOrganizationId(UUID organizationId);
}
