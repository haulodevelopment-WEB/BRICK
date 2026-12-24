package com.brick.checklist.repository;

import com.brick.checklist.entity.ChecklistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChecklistItemRepository extends JpaRepository<ChecklistItem, UUID> {

    @Query("""
            SELECT i FROM ChecklistItem i
            LEFT JOIN FETCH i.convertedTask
            WHERE i.checklist.id = :checklistId
            ORDER BY i.sortOrder ASC, i.createdAt ASC
            """)
    List<ChecklistItem> findByChecklistIdOrderBySortOrder(@Param("checklistId") UUID checklistId);

    @Query("""
            SELECT i FROM ChecklistItem i
            LEFT JOIN FETCH i.convertedTask
            WHERE i.id = :itemId AND i.checklist.id = :checklistId
            """)
    Optional<ChecklistItem> findByIdAndChecklistId(@Param("itemId") UUID itemId, @Param("checklistId") UUID checklistId);

    @Query("""
            SELECT DISTINCT i.checklist.id FROM ChecklistItem i
            WHERE i.checklist.id IN :checklistIds
              AND LOWER(i.text) LIKE LOWER(CONCAT('%', :query, '%'))
            """)
    List<UUID> findChecklistIdsMatchingItemText(
            @Param("checklistIds") java.util.Collection<UUID> checklistIds,
            @Param("query") String query);

    long countByChecklistId(UUID checklistId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ChecklistItem i
               SET i.done = false,
                   i.convertedTask = NULL
             WHERE i.checklist.id = :checklistId
            """)
    int resetAllItems(@Param("checklistId") UUID checklistId);
}
