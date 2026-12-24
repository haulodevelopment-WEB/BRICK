package com.brick.profile.overview.repository;

import com.brick.profile.overview.entity.TimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimeEntryRepository extends JpaRepository<TimeEntry, UUID> {

    @Query("""
            SELECT te FROM TimeEntry te
            LEFT JOIN FETCH te.project
            LEFT JOIN FETCH te.task
            LEFT JOIN FETCH te.meeting
            LEFT JOIN FETCH te.timesheet
            WHERE te.organization.id = :orgId
              AND te.user.id = :userId
              AND te.entryDate >= :fromDate
              AND te.entryDate <= :toDate
            ORDER BY te.entryDate DESC, te.createdAt DESC
            """)
    List<TimeEntry> findByUserInDateRange(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT te FROM TimeEntry te
            LEFT JOIN FETCH te.project
            LEFT JOIN FETCH te.task
            WHERE te.organization.id = :orgId
              AND te.user.id = :userId
              AND te.approvalStatus = 'APPROVED'
            ORDER BY te.entryDate DESC
            """)
    List<TimeEntry> findAllApprovedByUser(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    List<TimeEntry> findByTimesheetIdOrderByEntryDateAscCreatedAtAsc(UUID timesheetId);

    List<TimeEntry> findByOrganizationIdAndProjectIdOrderByEntryDateDescCreatedAtDesc(UUID organizationId, UUID projectId);

    @Query("""
            SELECT te FROM TimeEntry te
            LEFT JOIN FETCH te.project
            LEFT JOIN FETCH te.task
            WHERE te.id = :id
              AND te.organization.id = :orgId
              AND te.user.id = :userId
            """)
    Optional<TimeEntry> findByIdAndOrgAndUser(
            @Param("id") UUID id,
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    @Query("""
            SELECT te FROM TimeEntry te
            LEFT JOIN FETCH te.project
            LEFT JOIN FETCH te.task
            WHERE te.organization.id = :orgId
              AND te.user.id = :userId
              AND te.entryDate = :entryDate
            ORDER BY te.startTime ASC NULLS LAST, te.createdAt ASC
            """)
    List<TimeEntry> findByOrgAndUserAndDate(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("entryDate") LocalDate entryDate);
}
