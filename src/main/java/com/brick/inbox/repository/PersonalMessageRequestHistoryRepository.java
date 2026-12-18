package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalMessageRequestHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PersonalMessageRequestHistoryRepository extends JpaRepository<PersonalMessageRequestHistory, UUID> {

    @Query("SELECT h FROM PersonalMessageRequestHistory h " +
           "LEFT JOIN FETCH h.actorUser " +
           "WHERE h.organization.id = :orgId AND h.request.id IN :requestIds " +
           "ORDER BY h.createdAt ASC")
    List<PersonalMessageRequestHistory> findByRequestIdsOrderByCreatedAtAsc(
            @Param("orgId") UUID orgId,
            @Param("requestIds") List<UUID> requestIds);
}
