package com.brick.inbox.service;

import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.entity.PersonalMessageRequest;
import com.brick.inbox.entity.PersonalMessageRequestHistory;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.inbox.repository.PersonalMessageRequestHistoryRepository;
import com.brick.inbox.repository.PersonalMessageRequestRepository;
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
public class PersonalRequestScheduler {

    private static final List<String> OVERDUE_ELIGIBLE_STATUSES = List.of(
            "PENDING", "ACCEPTED", "IN_PROGRESS", "CHANGES_REQUESTED"
    );

    private final PersonalMessageRequestRepository requestRepository;
    private final PersonalMessageRequestHistoryRepository requestHistoryRepository;
    private final InboxItemRepository inboxItemRepository;
    private final InboxSseService sseService;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelay = 60000)
    public int markOverdueRequests() {
        Instant now = Instant.now();
        List<PersonalMessageRequest> candidates = requestRepository.findOverdueCandidates(now, OVERDUE_ELIGIBLE_STATUSES);
        if (candidates.isEmpty()) {
            return 0;
        }
        int updatedCount = 0;
        TransactionTemplate tpl = new TransactionTemplate(transactionManager);
        tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        for (PersonalMessageRequest candidate : candidates) {
            UUID reqId = candidate.getId();
            try {
                boolean updated = Boolean.TRUE.equals(tpl.execute(status -> {
                    PersonalMessageRequest req = requestRepository.findById(reqId).orElse(null);
                    if (req == null || !OVERDUE_ELIGIBLE_STATUSES.contains(req.getStatus())) {
                        return false;
                    }
                    String prevStatus = req.getStatus();
                    req.setStatus("OVERDUE");
                    requestRepository.save(req);

                    requestHistoryRepository.save(PersonalMessageRequestHistory.builder()
                            .organization(req.getOrganization())
                            .request(req)
                            .actorUser(null)
                            .previousStatus(prevStatus)
                            .newStatus("OVERDUE")
                            .comment("Request passed its due date without completion")
                            .build());

                    if (req.getInboxAction() != null) {
                        List<InboxItem> items = inboxItemRepository.findByInboxActionIdAndOrganizationId(
                                req.getInboxAction().getId(), req.getOrganization().getId());
                        for (InboxItem item : items) {
                            item.setPriority("URGENT");
                            item.setSubtitle("Overdue personal request");
                        }
                        if (!items.isEmpty()) {
                            inboxItemRepository.saveAll(items);
                        }
                    }

                    if (req.getOrganization() != null && req.getAssignedToUser() != null) {
                        sseService.notifyUser(req.getOrganization().getId(), req.getAssignedToUser().getId(),
                                "personal-request-updated", Map.of("requestId", req.getId().toString(), "status", "OVERDUE"));
                    }
                    if (req.getOrganization() != null && req.getRequestedByUser() != null) {
                        sseService.notifyUser(req.getOrganization().getId(), req.getRequestedByUser().getId(),
                                "personal-request-updated", Map.of("requestId", req.getId().toString(), "status", "OVERDUE"));
                    }
                    return true;
                }));
                if (updated) {
                    updatedCount++;
                }
            } catch (Exception ex) {
                log.warn("Failed to mark personal request {} as OVERDUE: {}", reqId, ex.getMessage());
            }
        }
        log.debug("Marked {} personal requests as OVERDUE", updatedCount);
        return updatedCount;
    }
}
