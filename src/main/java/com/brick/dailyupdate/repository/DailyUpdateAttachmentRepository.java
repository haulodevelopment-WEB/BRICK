package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyUpdateAttachmentRepository extends JpaRepository<DailyUpdateAttachment, UUID> {
    List<DailyUpdateAttachment> findByDailyUpdateIdOrderByCreatedAtAsc(UUID dailyUpdateId);
    List<DailyUpdateAttachment> findByDailyUpdateIdIn(Collection<UUID> dailyUpdateIds);
    Optional<DailyUpdateAttachment> findFirstByFileUrl(String fileUrl);
    void deleteByDailyUpdateId(UUID dailyUpdateId);
}
