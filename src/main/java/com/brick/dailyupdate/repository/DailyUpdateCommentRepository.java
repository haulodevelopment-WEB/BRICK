package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DailyUpdateCommentRepository extends JpaRepository<DailyUpdateComment, UUID> {

    @Query("SELECT c FROM DailyUpdateComment c JOIN FETCH c.author a WHERE c.dailyUpdate.id = :updateId ORDER BY c.createdAt ASC")
    List<DailyUpdateComment> findByDailyUpdateIdWithAuthor(@Param("updateId") UUID updateId);

    @Query("SELECT c FROM DailyUpdateComment c JOIN FETCH c.author a WHERE c.dailyUpdate.id IN :updateIds ORDER BY c.createdAt ASC")
    List<DailyUpdateComment> findByDailyUpdateIdInWithAuthor(@Param("updateIds") Collection<UUID> updateIds);
}
