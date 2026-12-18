package com.brick.inbox.service;

import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.repository.InboxItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class InboxSnoozeScheduler {

    private final InboxItemRepository inboxItemRepository;
    private final InboxSseService sseService;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelay = 60000)
    public int wakeUpExpiredSnoozes() {
        Instant now = Instant.now();
        List<InboxItem> expired = inboxItemRepository.findExpiredSnoozedItems(now);
        if (expired.isEmpty()) {
            return 0;
        }
        int restored = 0;
        TransactionTemplate tpl = new TransactionTemplate(transactionManager);
        tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        for (InboxItem candidate : expired) {
            UUID itemId = candidate.getId();
            try {
                InboxItem updated = tpl.execute(status -> {
                    InboxItem item = inboxItemRepository.findById(itemId).orElse(null);
                    if (item == null || !item.isSnoozed() || item.getSnoozedUntil() == null || item.getSnoozedUntil().isAfter(now)) {
                        return null;
                    }
                    item.setSnoozed(false);
                    item.setSnoozedUntil(null);
                    return inboxItemRepository.save(item);
                });
                if (updated != null) {
                    restored++;
                    if (updated.getOrganization() != null && updated.getUser() != null) {
                        sseService.notifyUser(
                                updated.getOrganization().getId(),
                                updated.getUser().getId(),
                                "inbox-snooze-restored",
                                Map.of("itemId", updated.getId().toString())
                        );
                    }
                }
            } catch (Exception ex) {
                log.warn("Failed to restore expired snooze for inbox item {}: {}", itemId, ex.getMessage());
            }
        }
        log.debug("Restored {} expired snoozed inbox items", restored);
        return restored;
    }
}
