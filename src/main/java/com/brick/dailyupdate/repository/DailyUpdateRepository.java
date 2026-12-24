package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyUpdateRepository extends JpaRepository<DailyUpdate, UUID> {

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.project IS NULL " +
           "AND d.updateDate = :updateDate")
    Optional<DailyUpdate> findByOrganizationIdAndUserIdAndUpdateDate(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("updateDate") LocalDate updateDate);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.project.id = :projectId " +
           "AND d.updateDate = :updateDate")
    Optional<DailyUpdate> findByOrganizationIdAndUserIdAndProjectIdAndUpdateDate(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("projectId") UUID projectId,
            @Param("updateDate") LocalDate updateDate);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.project IS NULL " +
           "AND d.updateDate = :updateDate " +
           "AND d.personalCheckin = false")
    Optional<DailyUpdate> findOrgWideByOrganizationIdAndUserIdAndUpdateDate(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("updateDate") LocalDate updateDate);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.updateDate = :updateDate " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.updatedAt DESC")
    List<DailyUpdate> findAllByOrganizationIdAndUserIdAndUpdateDate(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("updateDate") LocalDate updateDate);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.updateDate DESC, d.updatedAt DESC")
    List<DailyUpdate> findByOrganizationIdAndUserIdOrderByUpdateDateDesc(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    /**
     * Exclude personal_checkin rows from org listings, team/dept views, review queues, and reports.
     */
    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id = :userId " +
           "AND d.personalCheckin = true " +
           "ORDER BY d.updateDate DESC, d.updatedAt DESC")
    List<DailyUpdate> findPersonalCheckinsByOrgAndUser(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.updateDate = :updateDate " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.createdAt DESC")
    List<DailyUpdate> findByOrganizationIdAndUpdateDateOrderByCreatedAtDesc(
            @Param("orgId") UUID orgId,
            @Param("updateDate") LocalDate updateDate);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.project.id = :projectId " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.updateDate DESC, d.updatedAt DESC")
    List<DailyUpdate> findByOrganizationIdAndProjectIdOrderByUpdateDateDesc(
            @Param("orgId") UUID orgId,
            @Param("projectId") UUID projectId);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.project.id IN :projectIds " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.updateDate DESC, d.updatedAt DESC")
    List<DailyUpdate> findByOrganizationIdAndProjectIdInOrderByUpdateDateDesc(
            @Param("orgId") UUID orgId,
            @Param("projectIds") Collection<UUID> projectIds);

    @Query("SELECT d FROM DailyUpdate d " +
           "JOIN FETCH d.user u " +
           "LEFT JOIN FETCH d.project p " +
           "LEFT JOIN FETCH d.reviewer r " +
           "WHERE d.organization.id = :orgId " +
           "AND d.user.id IN :userIds " +
           "AND d.personalCheckin = false " +
           "ORDER BY d.updateDate DESC, d.updatedAt DESC")
    List<DailyUpdate> findByOrganizationIdAndUserIdInOrderByUpdateDateDesc(
            @Param("orgId") UUID orgId,
            @Param("userIds") Collection<UUID> userIds);
}
