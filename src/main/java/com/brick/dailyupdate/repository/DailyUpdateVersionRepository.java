package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DailyUpdateVersionRepository extends JpaRepository<DailyUpdateVersion, UUID> {

    @Query("SELECT v FROM DailyUpdateVersion v JOIN FETCH v.createdBy cb WHERE v.dailyUpdate.id = :updateId ORDER BY v.versionNumber DESC")
    List<DailyUpdateVersion> findByDailyUpdateIdOrderByVersionNumberDesc(@Param("updateId") UUID updateId);
}
