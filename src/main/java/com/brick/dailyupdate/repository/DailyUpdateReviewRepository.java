package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DailyUpdateReviewRepository extends JpaRepository<DailyUpdateReview, UUID> {

    @Query("SELECT r FROM DailyUpdateReview r JOIN FETCH r.reviewer rev WHERE r.dailyUpdate.id = :updateId ORDER BY r.createdAt DESC")
    List<DailyUpdateReview> findByDailyUpdateIdWithReviewer(@Param("updateId") UUID updateId);

    @Query("SELECT r FROM DailyUpdateReview r JOIN FETCH r.reviewer rev WHERE r.dailyUpdate.id IN :updateIds ORDER BY r.createdAt DESC")
    List<DailyUpdateReview> findByDailyUpdateIdInWithReviewer(@Param("updateIds") Collection<UUID> updateIds);
}
