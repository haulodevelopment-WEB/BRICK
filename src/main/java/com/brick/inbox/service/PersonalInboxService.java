package com.brick.inbox.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.inbox.dto.*;
import com.brick.inbox.entity.*;
import com.brick.inbox.repository.*;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PersonalInboxService {

    private static final DateTimeFormatter DUE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneOffset.UTC);
    private static final Set<String> TERMINAL_REQUEST_STATUSES = Set.of("COMPLETED", "REJECTED", "CANCELLED");
    private static final Set<String> VALID_RELATED_TYPES = Set.of("PROJECT", "TASK", "EMPLOYEE", "DEPARTMENT", "TEAM");

    private final OrganizationAccessService accessService;
    private final PersonalConversationRepository conversationRepository;
    private final PersonalConversationMemberRepository memberRepository;
    private final PersonalMessageRepository messageRepository;
    private final PersonalMessageAttachmentRepository attachmentRepository;
    private final PersonalMessageRequestRepository requestRepository;
    private final PersonalMessageRequestHistoryRepository requestHistoryRepository;
    private final InboxItemRepository inboxItemRepository;
    private final InboxActionRepository inboxActionRepository;
    private final InboxActionHistoryRepository inboxActionHistoryRepository;
    private final InboxMuteRepository inboxMuteRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final AuditLogService auditLogService;
    private final InboxDtoMapper mapper;
    private final PersonalAttachmentService attachmentService;
    private final InboxSseService sseService;
    private final InboxService inboxService;

    private record ResolvedRelatedRecord(
            String entityType,
            UUID entityId,
            String title,
            Project linkedProject,
            String actionUrl
    ) {}

    @Transactional(readOnly = true)
    public PersonalInboxResponseDto listConversations(
            String filter,
            String relatedType,
            String q,
            int page,
            int size,
            UUID activeConversationId) {

        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant now = Instant.now();

        List<PersonalConversation> allConvs = conversationRepository.findAllForUser(orgId, userId);
        if (allConvs.isEmpty()) {
            return PersonalInboxResponseDto.builder()
                    .conversations(Collections.emptyList())
                    .activeConversation(null)
                    .counts(PersonalCountsDto.builder().build())
                    .inboxCounts(inboxService.getSummaryCounts())
                    .page(0)
                    .size(Math.max(1, size))
                    .totalElements(0)
                    .totalPages(1)
                    .hasMore(false)
                    .build();
        }

        List<UUID> convIds = allConvs.stream().map(PersonalConversation::getId).toList();
        Map<UUID, List<PersonalConversationMember>> membersByConv = memberRepository
                .findByConversationIdsWithUsers(orgId, convIds).stream()
                .collect(Collectors.groupingBy(m -> m.getConversation().getId()));
        Map<UUID, List<PersonalMessage>> messagesByConv = messageRepository
                .findByConversationIdsOrderByCreatedAtAsc(orgId, convIds).stream()
                .collect(Collectors.groupingBy(m -> m.getConversation().getId()));
        Map<UUID, List<PersonalMessageRequest>> requestsByConv = requestRepository
                .findByConversationIdsWithUsers(orgId, convIds).stream()
                .collect(Collectors.groupingBy(r -> r.getConversation().getId()));
        Map<UUID, Long> attachCounts = new HashMap<>();
        for (Object[] row : attachmentRepository.countAttachmentsByConversationIds(orgId, convIds)) {
            attachCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        Map<UUID, Employee> employeeByUserId = buildEmployeeByUserMap(orgId);

        String normFilter = normalizeOrDefault(filter, "ALL");
        String normRelated = normalizeOrDefault(relatedType, "ALL");
        String needle = q != null && !q.isBlank() ? q.trim().toLowerCase(Locale.ROOT) : null;

        long allCount = 0;
        long unreadCount = 0;
        long requestsCount = 0;
        long sentCount = 0;
        long archivedCount = 0;

        List<PersonalConversationSummaryDto> filtered = new ArrayList<>();
        Map<UUID, PersonalConversation> convLookup = new HashMap<>();

        for (PersonalConversation conv : allConvs) {
            convLookup.put(conv.getId(), conv);
            List<PersonalConversationMember> convMembers = membersByConv.getOrDefault(conv.getId(), Collections.emptyList());
            PersonalConversationMember myMember = convMembers.stream()
                    .filter(m -> m.getUser().getId().equals(userId))
                    .findFirst()
                    .orElse(null);
            if (myMember == null || myMember.getDeletedAt() != null) {
                continue;
            }
            if (!canAccessRelatedRecordSilently(ctx, conv)) {
                continue;
            }

            List<PersonalMessage> msgs = messagesByConv.getOrDefault(conv.getId(), Collections.emptyList());
            List<PersonalMessageRequest> reqs = requestsByConv.getOrDefault(conv.getId(), Collections.emptyList());

            boolean isArchived = myMember.getArchivedAt() != null;
            boolean isMuted = isMemberMuted(myMember, now);
            boolean hasSent = msgs.stream()
                    .anyMatch(m -> m.getSenderUser().getId().equals(userId) && !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType()));
            boolean hasReceivedMsg = msgs.stream()
                    .anyMatch(m -> !m.getSenderUser().getId().equals(userId) && !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType()));
            boolean hasAssignedReq = reqs.stream().anyMatch(r -> r.getAssignedToUser().getId().equals(userId));
            boolean isReceivedView = hasReceivedMsg || hasAssignedReq || !conv.getCreatedByUser().getId().equals(userId);
            boolean hasRequest = !reqs.isEmpty();

            long msgUnreadCount = countUnreadMessages(myMember, msgs, userId);
            boolean isUnread = myMember.isUnreadMarked() || msgUnreadCount > 0;

            if (isArchived) {
                archivedCount++;
            } else {
                if (isReceivedView) allCount++;
                if (isUnread) unreadCount++;
                if (hasRequest) requestsCount++;
                if (hasSent) sentCount++;
            }

            // Primary filter matching
            boolean matchesFilter = switch (normFilter) {
                case "ARCHIVED" -> isArchived;
                case "UNREAD" -> !isArchived && isUnread;
                case "REQUESTS" -> !isArchived && hasRequest;
                case "SENT" -> !isArchived && hasSent;
                default -> !isArchived && isReceivedView;
            };
            if (!matchesFilter) continue;

            // Secondary filter matching (DIRECT vs specific related entity type)
            if (!"ALL".equals(normRelated)) {
                if ("DIRECT".equals(normRelated)) {
                    if (conv.getRelatedEntityType() != null && !conv.getRelatedEntityType().isBlank()) {
                        continue;
                    }
                } else if (!normRelated.equalsIgnoreCase(conv.getRelatedEntityType())) {
                    continue;
                }
            }

            PersonalConversationSummaryDto summary = toSummaryDto(
                    conv, myMember, convMembers, msgs, reqs,
                    attachCounts.getOrDefault(conv.getId(), 0L),
                    isUnread, msgUnreadCount, isArchived, isMuted,
                    employeeByUserId, userId
            );

            if (needle != null && !matchesConversationQuery(summary, msgs, needle)) {
                continue;
            }
            filtered.add(summary);
        }

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size > 0 ? size : 25, 100));
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        List<PersonalConversationSummaryDto> paged = new ArrayList<>(filtered.subList(fromIdx, toIdx));

        PersonalConversationDetailDto activeDetail = null;
        if (activeConversationId != null && convLookup.containsKey(activeConversationId)) {
            if (canAccessRelatedRecordSilently(ctx, convLookup.get(activeConversationId))) {
                activeDetail = buildConversationDetail(orgId, userId, convLookup.get(activeConversationId), employeeByUserId, now);
            }
        }
        if (activeDetail == null && !paged.isEmpty()) {
            PersonalConversation first = convLookup.get(paged.get(0).getId());
            if (first != null) {
                activeDetail = buildConversationDetail(orgId, userId, first, employeeByUserId, now);
            }
        }

        PersonalCountsDto counts = PersonalCountsDto.builder()
                .all(allCount)
                .unread(unreadCount)
                .requests(requestsCount)
                .sent(sentCount)
                .archived(archivedCount)
                .build();

        return PersonalInboxResponseDto.builder()
                .conversations(paged)
                .activeConversation(activeDetail)
                .counts(counts)
                .inboxCounts(inboxService.getSummaryCounts())
                .page(safePage)
                .size(safeSize)
                .totalElements(filtered.size())
                .totalPages((int) Math.max(1, Math.ceil((double) filtered.size() / safeSize)))
                .hasMore(toIdx < filtered.size())
                .build();
    }

    @Transactional(readOnly = true)
    public PersonalConversationDetailDto getConversationDetail(UUID conversationId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        PersonalConversationMember myMember = memberRepository.findActiveMembership(orgId, conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        PersonalConversation conv = conversationRepository.findByIdAndOrgWithUsers(conversationId, orgId)
                .orElse(myMember.getConversation());

        requireCanAccessRelatedRecord(ctx, conv.getRelatedEntityType(), conv.getRelatedEntityId());
        Map<UUID, Employee> employeeByUserId = buildEmployeeByUserMap(orgId);
        return buildConversationDetail(orgId, userId, conv, employeeByUserId, Instant.now());
    }

    @Transactional
    public PersonalConversationDetailDto createConversation(CreatePersonalConversationRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User sender = ctx.user();

        if (req == null) {
            throw new BadRequestException("Personal message payload is required");
        }
        if (req.getSubject() == null || req.getSubject().isBlank()) {
            throw new BadRequestException("Subject is required");
        }
        if (req.getMessageBody() == null || req.getMessageBody().isBlank()) {
            throw new BadRequestException("Message content is required");
        }

        List<User> recipients = resolveAuthorizedRecipients(org.getId(), sender.getId(), req.getRecipientIds());
        String msgType = normalizeMessageType(req.getMessageType());
        boolean isRequest = "REQUEST".equals(msgType);
        if (isRequest && Boolean.TRUE.equals(req.getRequiresDueDate()) && req.getDueAt() == null) {
            throw new BadRequestException("Due date is required when deadline is enabled for a request");
        }

        String priority = normalizePriority(req.getPriority());
        ResolvedRelatedRecord related = resolveAndValidateRelatedRecord(ctx, req.getRelatedEntityType(), req.getRelatedEntityId());

        Instant now = Instant.now();
        String subject = truncate(req.getSubject().trim(), 255);
        String body = req.getMessageBody().trim();
        String preview = buildPreview(body);

        String convType = isRequest ? "REQUEST" : (related != null ? "RELATED" : "DIRECT");
        PersonalConversation conv = PersonalConversation.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .createdByUser(sender)
                .subject(subject)
                .conversationType(convType)
                .relatedEntityType(related != null ? related.entityType() : null)
                .relatedEntityId(related != null ? related.entityId() : null)
                .relatedEntityTitle(related != null ? truncate(related.title(), 255) : null)
                .lastMessagePreview(preview)
                .lastSenderUser(sender)
                .lastActivityAt(now)
                .build();
        conv = conversationRepository.save(conv);

        // Add sender membership (already read)
        memberRepository.save(PersonalConversationMember.builder()
                .organization(org)
                .conversation(conv)
                .user(sender)
                .lastReadAt(now)
                .unreadMarked(false)
                .joinedAt(now)
                .build());

        // Add recipient memberships (unread)
        for (User recipient : recipients) {
            memberRepository.save(PersonalConversationMember.builder()
                    .organization(org)
                    .conversation(conv)
                    .user(recipient)
                    .lastReadAt(null)
                    .unreadMarked(false)
                    .joinedAt(now)
                    .build());
        }

        PersonalMessage firstMessage = PersonalMessage.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .conversation(conv)
                .senderUser(sender)
                .subject(subject)
                .messageBody(body)
                .messageType(isRequest ? "REQUEST" : "MESSAGE")
                .relatedEntityType(related != null ? related.entityType() : null)
                .relatedEntityId(related != null ? related.entityId() : null)
                .createdAt(now)
                .build();
        firstMessage = messageRepository.save(firstMessage);

        String senderInitials = mapper.computeInitials(sender.getFullName());
        String dueDateStr = req.getDueAt() != null ? DUE_FMT.format(req.getDueAt()) : null;

        for (User recipient : recipients) {
            if (isRequest) {
                InboxAction action = InboxAction.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .actionType("PERSONAL_REQUEST")
                        .status("PENDING")
                        .title(subject)
                        .description(body)
                        .assignedToUser(recipient)
                        .requestedByUser(sender)
                        .relatedEntityType("PERSONAL_CONVERSATION")
                        .relatedEntityId(conv.getId())
                        .dueAt(req.getDueAt())
                        .build();
                action = inboxActionRepository.save(action);

                PersonalMessageRequest pReq = PersonalMessageRequest.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .conversation(conv)
                        .message(firstMessage)
                        .inboxAction(action)
                        .assignedToUser(recipient)
                        .requestedByUser(sender)
                        .title(subject)
                        .description(body)
                        .status("PENDING")
                        .priority(priority)
                        .dueAt(req.getDueAt())
                        .build();
                pReq = requestRepository.save(pReq);

                requestHistoryRepository.save(PersonalMessageRequestHistory.builder()
                        .organization(org)
                        .request(pReq)
                        .actorUser(sender)
                        .previousStatus(null)
                        .newStatus("PENDING")
                        .comment("Personal request sent")
                        .build());

                UUID itemId = UUID.randomUUID();
                action.setInboxItemId(itemId);
                inboxActionRepository.save(action);

                inboxActionHistoryRepository.save(InboxActionHistory.builder()
                        .organization(org)
                        .inboxAction(action)
                        .actorUser(sender)
                        .actionName("CREATED")
                        .previousStatus(null)
                        .newStatus("PENDING")
                        .comment("Personal request created")
                        .build());

                InboxItem inboxItem = InboxItem.builder()
                        .id(itemId)
                        .organization(org)
                        .user(recipient)
                        .eventId(pReq.getId())
                        .notificationType("PERSONAL_REQUEST")
                        .structuredCategory("PERSONAL")
                        .inboxSection("NEEDS_ACTION")
                        .section("ATTENTION_QUEUE")
                        .category("NEEDS_ACTION")
                        .filterType("ALL")
                        .itemType("REQUEST")
                        .priority(priority)
                        .actorUser(sender)
                        .entityType("PERSONAL_REQUEST")
                        .entityId(pReq.getId())
                        .threadId(conv.getId())
                        .inboxAction(action)
                        .title(subject)
                        .subtitle("Personal request from " + sender.getFullName())
                        .quote(preview)
                        .description(body)
                        .project(related != null ? related.linkedProject() : null)
                        .projectTitle(related != null ? truncate(related.title(), 255) : null)
                        .requesterName(truncate(sender.getFullName(), 100))
                        .requesterInitials(senderInitials)
                        .dueDateStr(dueDateStr)
                        .actionLabel("Open Personal Request")
                        .actionUrl("/pages/inbox/inbox.html?tab=personal&conversationId=" + conv.getId())
                        .isRead(false)
                        .build();
                inboxItemRepository.save(inboxItem);
            } else {
                String subtitle = related != null
                        ? "Personal message · " + related.title()
                        : "Direct message from " + sender.getFullName();
                InboxItem inboxItem = InboxItem.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .user(recipient)
                        .eventId(firstMessage.getId())
                        .notificationType("PERSONAL_MESSAGE")
                        .structuredCategory("PERSONAL")
                        .inboxSection("PERSONAL")
                        .section("REGISTER_TODAY")
                        .category("PERSONAL")
                        .filterType("ALL")
                        .itemType("MESSAGE")
                        .priority(priority)
                        .actorUser(sender)
                        .entityType("PERSONAL_CONVERSATION")
                        .entityId(conv.getId())
                        .threadId(conv.getId())
                        .title(subject)
                        .subtitle(truncate(subtitle, 255))
                        .quote(preview)
                        .description(body)
                        .project(related != null ? related.linkedProject() : null)
                        .projectTitle(related != null ? truncate(related.title(), 255) : null)
                        .requesterName(truncate(sender.getFullName(), 100))
                        .requesterInitials(senderInitials)
                        .actionLabel("Open Personal Message")
                        .actionUrl("/pages/inbox/inbox.html?tab=personal&conversationId=" + conv.getId())
                        .isRead(false)
                        .build();
                inboxItemRepository.save(inboxItem);
            }

            sseService.notifyUser(org.getId(), recipient.getId(), "personal-message-received",
                    Map.of("conversationId", conv.getId().toString(), "messageType", msgType));
            sseService.notifyUser(org.getId(), recipient.getId(), "inbox-item-created",
                    Map.of("conversationId", conv.getId().toString(), "section", isRequest ? "NEEDS_ACTION" : "PERSONAL"));
        }

        auditLogService.record(org, sender, ctx.role(),
                isRequest ? "PERSONAL_REQUEST_CREATED" : "PERSONAL_MESSAGE_SENT",
                "PERSONAL_CONVERSATION", conv.getId(),
                Collections.emptyMap(),
                Map.of("subject", subject, "recipientCount", recipients.size()),
                null);

        Map<UUID, Employee> employeeByUserId = buildEmployeeByUserMap(org.getId());
        return buildConversationDetail(org.getId(), sender.getId(), conv, employeeByUserId, now);
    }

    @Transactional
    public PersonalMessageDto sendReply(UUID conversationId, SendPersonalReplyRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        User sender = ctx.user();

        if (req == null || req.getMessageBody() == null || req.getMessageBody().isBlank()) {
            throw new BadRequestException("Reply message cannot be empty");
        }

        PersonalConversationMember senderMember = memberRepository.findActiveMembership(orgId, conversationId, sender.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        PersonalConversation conv = senderMember.getConversation();

        requireCanAccessRelatedRecord(ctx, conv.getRelatedEntityType(), conv.getRelatedEntityId());

        Instant now = Instant.now();
        String body = req.getMessageBody().trim();
        String preview = buildPreview(body);
        String subject = (req.getSubject() != null && !req.getSubject().isBlank())
                ? truncate(req.getSubject().trim(), 255)
                : conv.getSubject();

        PersonalMessage reply = PersonalMessage.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .conversation(conv)
                .senderUser(sender)
                .subject(subject)
                .messageBody(body)
                .messageType("MESSAGE")
                .relatedEntityType(conv.getRelatedEntityType())
                .relatedEntityId(conv.getRelatedEntityId())
                .createdAt(now)
                .build();
        reply = messageRepository.save(reply);

        conv.setLastMessagePreview(preview);
        conv.setLastSenderUser(sender);
        conv.setLastActivityAt(now);
        conversationRepository.save(conv);

        senderMember.setLastReadAt(now);
        senderMember.setUnreadMarked(false);
        senderMember.setArchivedAt(null);
        memberRepository.save(senderMember);

        List<PersonalConversationMember> members = memberRepository.findByConversationWithUsers(orgId, conversationId);
        String senderInitials = mapper.computeInitials(sender.getFullName());

        for (PersonalConversationMember other : members) {
            UUID recipientId = other.getUser().getId();
            if (recipientId.equals(sender.getId()) || other.getDeletedAt() != null) {
                continue;
            }
            boolean muted = isMemberMuted(other, now) || isThreadMuted(orgId, recipientId, conv.getId(), now);
            if (!muted) {
                // Reactivate conversation in recipient's active Personal view on new reply
                other.setArchivedAt(null);
                other.setUnreadMarked(true);
                memberRepository.save(other);

                // Unarchive any previously archived InboxItem for this thread (preserving NEEDS_ACTION when pending)
                List<InboxItem> existingThreadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(
                        orgId, recipientId, conv.getId());
                for (InboxItem existing : existingThreadItems) {
                    if (existing.isArchived()) {
                        existing.setArchived(false);
                        existing.setArchivedAt(null);
                        String restoredSection = (existing.getInboxAction() != null
                                && "PENDING".equalsIgnoreCase(existing.getInboxAction().getStatus()))
                                ? "NEEDS_ACTION"
                                : "PERSONAL";
                        existing.setInboxSection(restoredSection);
                        existing.setCategory(restoredSection);
                    }
                }
                if (!existingThreadItems.isEmpty()) {
                    inboxItemRepository.saveAll(existingThreadItems);
                }

                InboxItem replyNotification = InboxItem.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(other.getUser())
                        .eventId(reply.getId())
                        .notificationType("PERSONAL_REPLY")
                        .structuredCategory("PERSONAL")
                        .inboxSection("PERSONAL")
                        .section("REGISTER_TODAY")
                        .category("PERSONAL")
                        .filterType("ALL")
                        .itemType("MESSAGE")
                        .priority("NORMAL")
                        .actorUser(sender)
                        .entityType("PERSONAL_CONVERSATION")
                        .entityId(conv.getId())
                        .threadId(conv.getId())
                        .title(conv.getSubject())
                        .subtitle("New reply from " + sender.getFullName())
                        .quote(preview)
                        .description(body)
                        .projectTitle(conv.getRelatedEntityTitle())
                        .requesterName(truncate(sender.getFullName(), 100))
                        .requesterInitials(senderInitials)
                        .actionLabel("View Reply")
                        .actionUrl("/pages/inbox/inbox.html?tab=personal&conversationId=" + conv.getId())
                        .isRead(false)
                        .build();
                inboxItemRepository.save(replyNotification);

                sseService.notifyUser(orgId, recipientId, "personal-message-received",
                        Map.of("conversationId", conv.getId().toString(), "messageId", reply.getId().toString()));
                sseService.notifyUser(orgId, recipientId, "inbox-item-created",
                        Map.of("conversationId", conv.getId().toString(), "section", "PERSONAL"));
            }
        }

        Employee senderEmp = employeeRepository.findByOrganizationIdAndUserId(orgId, sender.getId()).orElse(null);
        return toMessageDto(reply, senderEmp, Collections.emptyList(), null, sender.getId());
    }

    @Transactional
    public PersonalConversationSummaryDto setReadState(UUID conversationId, boolean read) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        PersonalConversationMember member = memberRepository.findActiveMembership(orgId, conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        Instant now = Instant.now();

        if (read) {
            member.setLastReadAt(now);
            member.setUnreadMarked(false);
        } else {
            member.setLastReadAt(null);
            member.setUnreadMarked(true);
        }
        memberRepository.save(member);

        List<InboxItem> threadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, conversationId);
        for (InboxItem item : threadItems) {
            item.setRead(read);
            item.setReadAt(read ? now : null);
        }
        if (!threadItems.isEmpty()) {
            inboxItemRepository.saveAll(threadItems);
        }

        sseService.notifyUser(orgId, userId, "inbox-updated",
                Map.of("conversationId", conversationId.toString(), "action", read ? "read" : "unread"));

        return getConversationDetail(conversationId).getConversation();
    }

    @Transactional
    public PersonalConversationSummaryDto setArchivedState(UUID conversationId, boolean archived) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        PersonalConversationMember member = memberRepository.findActiveMembership(orgId, conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        Instant now = Instant.now();
        member.setArchivedAt(archived ? now : null);
        memberRepository.save(member);

        // Archive/restore only the acting user's InboxItems; other participants are unaffected
        List<InboxItem> threadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, conversationId);
        for (InboxItem item : threadItems) {
            item.setArchived(archived);
            item.setArchivedAt(archived ? now : null);
            if (archived) {
                item.setInboxSection("ARCHIVED");
                item.setCategory("ARCHIVED");
            } else {
                String restored = (item.getInboxAction() != null && "PENDING".equalsIgnoreCase(item.getInboxAction().getStatus()))
                        ? "NEEDS_ACTION"
                        : "PERSONAL";
                item.setInboxSection(restored);
                item.setCategory(restored);
            }
        }
        if (!threadItems.isEmpty()) {
            inboxItemRepository.saveAll(threadItems);
        }

        sseService.notifyUser(orgId, userId, "inbox-updated",
                Map.of("conversationId", conversationId.toString(), "action", archived ? "archive" : "restore"));

        return getConversationDetail(conversationId).getConversation();
    }

    @Transactional
    public PersonalConversationSummaryDto setMutedState(UUID conversationId, boolean muted) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        PersonalConversationMember member = memberRepository.findActiveMembership(orgId, conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        PersonalConversation conv = member.getConversation();

        member.setMuted(muted);
        member.setMutedUntil(null);
        memberRepository.save(member);

        if (muted) {
            InboxMute mute = inboxMuteRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, conversationId)
                    .orElseGet(() -> InboxMute.builder()
                            .id(UUID.randomUUID())
                            .organization(ctx.organization())
                            .user(ctx.user())
                            .threadId(conversationId)
                            .build());
            mute.setThreadTitle(conv.getSubject());
            mute.setEntityType("PERSONAL_CONVERSATION");
            mute.setEntityId(conversationId);
            inboxMuteRepository.save(mute);
        } else {
            inboxMuteRepository.deleteByOrganizationIdAndUserIdAndThreadId(orgId, userId, conversationId);
        }

        List<InboxItem> threadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, conversationId);
        for (InboxItem item : threadItems) {
            item.setMuted(muted);
        }
        if (!threadItems.isEmpty()) {
            inboxItemRepository.saveAll(threadItems);
        }

        sseService.notifyUser(orgId, userId, "inbox-updated",
                Map.of("conversationId", conversationId.toString(), "action", muted ? "mute" : "unmute"));

        return getConversationDetail(conversationId).getConversation();
    }

    @Transactional(readOnly = true)
    public List<PersonalRequestDto> listRequests(String scope, String status, String q) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        List<PersonalMessageRequest> all = requestRepository.findAllForUser(orgId, userId);
        if (all.isEmpty()) {
            return Collections.emptyList();
        }

        String normScope = normalizeOrDefault(scope, "ALL");
        String normStatus = normalizeOrDefault(status, "ALL");
        String needle = q != null && !q.isBlank() ? q.trim().toLowerCase(Locale.ROOT) : null;

        List<UUID> reqIds = all.stream().map(PersonalMessageRequest::getId).toList();
        Map<UUID, List<PersonalMessageRequestHistory>> historyByReq = requestHistoryRepository
                .findByRequestIdsOrderByCreatedAtAsc(orgId, reqIds).stream()
                .collect(Collectors.groupingBy(h -> h.getRequest().getId()));

        List<PersonalRequestDto> out = new ArrayList<>();
        for (PersonalMessageRequest r : all) {
            boolean isAssigned = r.getAssignedToUser().getId().equals(userId);
            boolean isRequester = r.getRequestedByUser().getId().equals(userId);
            if ("RECEIVED".equals(normScope) && !isAssigned) continue;
            if ("SENT".equals(normScope) && !isRequester) continue;
            if (!"ALL".equals(normStatus) && !normStatus.equalsIgnoreCase(r.getStatus())) continue;
            if (needle != null) {
                String t = r.getTitle() != null ? r.getTitle().toLowerCase(Locale.ROOT) : "";
                String d = r.getDescription() != null ? r.getDescription().toLowerCase(Locale.ROOT) : "";
                if (!t.contains(needle) && !d.contains(needle)) continue;
            }
            out.add(toRequestDto(r, historyByReq.getOrDefault(r.getId(), Collections.emptyList()), ctx));
        }
        return out;
    }

    @Transactional
    public PersonalRequestDto updateRequestStatus(UUID requestId, UpdatePersonalRequestStatusDto dto) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        User actor = ctx.user();

        if (dto == null || dto.getStatus() == null || dto.getStatus().isBlank()) {
            throw new BadRequestException("Target request status is required");
        }

        PersonalMessageRequest req = requestRepository.findByIdAndOrgForUpdate(requestId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal request not found: " + requestId));

        String currentStatus = normalizeRequestStatus(req.getStatus());
        String targetStatus = normalizeRequestStatus(dto.getStatus());
        String comment = dto.getComment() != null ? dto.getComment().trim() : null;

        if (TERMINAL_REQUEST_STATUSES.contains(currentStatus)) {
            throw new ConflictException("Personal request has already reached terminal status: " + currentStatus);
        }
        if (currentStatus.equals(targetStatus)) {
            throw new ConflictException("Personal request is already in status: " + currentStatus);
        }

        boolean isAssignee = req.getAssignedToUser().getId().equals(actor.getId());
        boolean isRequester = req.getRequestedByUser().getId().equals(actor.getId());
        boolean isAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;

        if (!isAssignee && !isRequester && !isAdmin) {
            throw new ForbiddenException("You do not have permission to update this personal request.");
        }

        validateTransitionPermission(currentStatus, targetStatus, isAssignee, isRequester, isAdmin, comment);

        Instant now = Instant.now();
        req.setStatus(targetStatus);
        if (TERMINAL_REQUEST_STATUSES.contains(targetStatus)) {
            req.setCompletedAt(now);
            req.setCompletedByUser(actor);
        } else {
            req.setCompletedAt(null);
            req.setCompletedByUser(null);
        }
        req = requestRepository.save(req);

        requestHistoryRepository.save(PersonalMessageRequestHistory.builder()
                .organization(ctx.organization())
                .request(req)
                .actorUser(actor)
                .previousStatus(currentStatus)
                .newStatus(targetStatus)
                .comment(comment)
                .build());

        // Append timeline note inside conversation
        PersonalConversation conv = req.getConversation();
        String statusLabel = targetStatus.replace("_", " ").toLowerCase(Locale.ROOT);
        String sysBody = actor.getFullName() + " updated request \"" + req.getTitle() + "\" to " + statusLabel
                + (comment != null && !comment.isBlank() ? ": " + comment : ".");
        messageRepository.save(PersonalMessage.builder()
                .organization(ctx.organization())
                .conversation(conv)
                .senderUser(actor)
                .subject(conv.getSubject())
                .messageBody(sysBody)
                .messageType("SYSTEM_EVENT")
                .relatedEntityType(conv.getRelatedEntityType())
                .relatedEntityId(conv.getRelatedEntityId())
                .createdAt(now)
                .build());
        conv.setLastMessagePreview(buildPreview(sysBody));
        conv.setLastSenderUser(actor);
        conv.setLastActivityAt(now);
        conversationRepository.save(conv);

        // Sync linked InboxAction & InboxItems
        syncLinkedInboxActionAndNotifications(ctx, req, actor, currentStatus, targetStatus, comment, sysBody, now);

        auditLogService.record(ctx.organization(), actor, ctx.role(),
                "PERSONAL_REQUEST_" + targetStatus,
                "PERSONAL_REQUEST", req.getId(),
                Map.of("status", currentStatus),
                Map.of("status", targetStatus, "comment", comment != null ? comment : ""),
                comment);

        sseService.notifyUser(orgId, req.getAssignedToUser().getId(), "personal-request-updated",
                Map.of("requestId", req.getId().toString(), "conversationId", conv.getId().toString(), "status", targetStatus));
        sseService.notifyUser(orgId, req.getRequestedByUser().getId(), "personal-request-updated",
                Map.of("requestId", req.getId().toString(), "conversationId", conv.getId().toString(), "status", targetStatus));

        List<PersonalMessageRequestHistory> history = requestHistoryRepository.findByRequestIdsOrderByCreatedAtAsc(orgId, List.of(req.getId()));
        return toRequestDto(req, history, ctx);
    }

    @Transactional(readOnly = true)
    public PersonalComposeOptionsDto getComposeOptions(String employeeQuery, String relatedType, String relatedQuery) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID currentUserId = ctx.user().getId();
        String empNeedle = employeeQuery != null && !employeeQuery.isBlank() ? employeeQuery.trim().toLowerCase(Locale.ROOT) : null;
        String relNeedle = relatedQuery != null && !relatedQuery.isBlank() ? relatedQuery.trim().toLowerCase(Locale.ROOT) : null;

        Map<UUID, Employee> empByUser = buildEmployeeByUserMap(orgId);
        List<PersonalParticipantDto> employees = membershipRepository
                .findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE).stream()
                .map(OrganizationMembership::getUser)
                .filter(u -> u != null && u.getStatus() == UserStatus.ACTIVE)
                .filter(u -> !u.getId().equals(currentUserId))
                .filter(u -> accessService.canViewUserInHierarchy(ctx, u))
                .map(u -> toParticipantDto(u, empByUser.get(u.getId()), currentUserId))
                .filter(p -> empNeedle == null
                        || containsIgnoreCase(p.getFullName(), empNeedle)
                        || containsIgnoreCase(p.getEmail(), empNeedle)
                        || containsIgnoreCase(p.getJobTitle(), empNeedle)
                        || containsIgnoreCase(p.getDepartmentName(), empNeedle))
                .sorted(Comparator.comparing(PersonalParticipantDto::getFullName, String.CASE_INSENSITIVE_ORDER))
                .limit(50)
                .toList();

        List<PersonalComposeOptionsDto.RelatedRecordOption> relatedRecords = loadRelatedRecordOptions(
                ctx, relatedType, relNeedle);

        return PersonalComposeOptionsDto.builder()
                .employees(employees)
                .relatedRecords(relatedRecords)
                .build();
    }

    private void validateTransitionPermission(
            String currentStatus,
            String targetStatus,
            boolean isAssignee,
            boolean isRequester,
            boolean isAdmin,
            String comment) {

        if ("REJECTED".equals(targetStatus) && (comment == null || comment.isBlank())) {
            throw new BadRequestException("A reason is required when rejecting a personal request");
        }
        if ("CHANGES_REQUESTED".equals(targetStatus) && (comment == null || comment.isBlank())) {
            throw new BadRequestException("Please describe the requested changes");
        }

        switch (targetStatus) {
            case "ACCEPTED", "IN_PROGRESS", "SUBMITTED", "REJECTED" -> {
                if (!isAssignee && !isAdmin) {
                    throw new ForbiddenException("Only the request recipient can set status to " + targetStatus);
                }
                if ("SUBMITTED".equals(currentStatus)) {
                    throw new ConflictException("Request is already submitted and awaiting sender review");
                }
                if ("ACCEPTED".equals(targetStatus) && !Set.of("PENDING", "OVERDUE", "CHANGES_REQUESTED").contains(currentStatus)) {
                    throw new ConflictException("Cannot accept request from status: " + currentStatus);
                }
            }
            case "COMPLETED", "CHANGES_REQUESTED", "CANCELLED" -> {
                if (!isRequester && !isAdmin) {
                    throw new ForbiddenException("Only the sender or workspace administrator can mark request as " + targetStatus);
                }
                if ("CHANGES_REQUESTED".equals(targetStatus) && !"SUBMITTED".equals(currentStatus) && !"IN_PROGRESS".equals(currentStatus)) {
                    throw new ConflictException("Changes can only be requested on submitted or active requests");
                }
            }
            default -> throw new BadRequestException("Unsupported personal request status: " + targetStatus);
        }
    }

    private void syncLinkedInboxActionAndNotifications(
            OrganizationAccessService.AccessContext ctx,
            PersonalMessageRequest req,
            User actor,
            String previousStatus,
            String targetStatus,
            String comment,
            String sysBody,
            Instant now) {

        UUID orgId = ctx.organization().getId();
        InboxAction action = req.getInboxAction();
        boolean terminal = TERMINAL_REQUEST_STATUSES.contains(targetStatus);
        boolean leavesAssigneeNeedsAction = terminal || "SUBMITTED".equals(targetStatus);

        if (action != null) {
            String mappedActionStatus = switch (targetStatus) {
                case "COMPLETED" -> "APPROVED";
                case "REJECTED" -> "REJECTED";
                case "CANCELLED" -> "CANCELLED";
                case "SUBMITTED" -> "SUBMITTED";
                case "CHANGES_REQUESTED" -> "PENDING"; // re-enters recipient queue
                default -> "PENDING";
            };
            action.setStatus(mappedActionStatus);
            if (terminal || "SUBMITTED".equals(targetStatus)) {
                action.setCompletedAt(now);
                action.setCompletedByUser(actor);
                action.setDecisionComment(comment);
            } else {
                action.setCompletedAt(null);
                action.setCompletedByUser(null);
            }
            inboxActionRepository.save(action);

            inboxActionHistoryRepository.save(InboxActionHistory.builder()
                    .organization(ctx.organization())
                    .inboxAction(action)
                    .actorUser(actor)
                    .actionName(targetStatus)
                    .previousStatus(previousStatus)
                    .newStatus(mappedActionStatus)
                    .comment(comment)
                    .build());

            List<InboxItem> linkedItems = inboxItemRepository.findByInboxActionIdAndOrganizationId(action.getId(), orgId);
            for (InboxItem item : linkedItems) {
                if (leavesAssigneeNeedsAction) {
                    item.setRead(true);
                    item.setReadAt(now);
                    item.setInboxSection("UPDATES");
                    item.setCategory("UPDATES");
                    item.setSection("REGISTER_TODAY");
                    item.setSubtitle("Personal request " + targetStatus.replace("_", " ").toLowerCase(Locale.ROOT));
                } else if ("CHANGES_REQUESTED".equals(targetStatus)) {
                    item.setRead(false);
                    item.setReadAt(null);
                    item.setArchived(false);
                    item.setInboxSection("NEEDS_ACTION");
                    item.setCategory("NEEDS_ACTION");
                    item.setSection("ATTENTION_QUEUE");
                    item.setSubtitle("Changes requested by " + actor.getFullName());
                    item.setDescription(comment != null && !comment.isBlank() ? comment : req.getDescription());
                } else {
                    item.setSubtitle("Personal request · " + targetStatus.replace("_", " ").toLowerCase(Locale.ROOT));
                }
            }
            if (!linkedItems.isEmpty()) {
                inboxItemRepository.saveAll(linkedItems);
            }
        }

        // Notify counterpart with an Updates notification & mark conversation unread for them
        User counterpart = actor.getId().equals(req.getAssignedToUser().getId())
                ? req.getRequestedByUser()
                : req.getAssignedToUser();
        if (counterpart != null && !counterpart.getId().equals(actor.getId())) {
            memberRepository.findActiveMembership(orgId, req.getConversation().getId(), counterpart.getId())
                    .ifPresent(m -> {
                        m.setArchivedAt(null);
                        m.setUnreadMarked(true);
                        memberRepository.save(m);
                    });

            String actorInitials = mapper.computeInitials(actor.getFullName());
            InboxItem counterpartUpdate = InboxItem.builder()
                    .id(UUID.randomUUID())
                    .organization(ctx.organization())
                    .user(counterpart)
                    .eventId(UUID.randomUUID())
                    .notificationType("PERSONAL_REQUEST_" + targetStatus)
                    .structuredCategory("PERSONAL")
                    .inboxSection("UPDATES")
                    .section("REGISTER_TODAY")
                    .category("UPDATES")
                    .filterType("ALL")
                    .itemType("UPDATE")
                    .priority(req.getPriority())
                    .actorUser(actor)
                    .entityType("PERSONAL_REQUEST")
                    .entityId(req.getId())
                    .threadId(req.getConversation().getId())
                    .title(req.getTitle())
                    .subtitle("Personal request " + targetStatus.replace("_", " ").toLowerCase(Locale.ROOT))
                    .quote(comment != null && !comment.isBlank() ? comment : null)
                    .description(sysBody)
                    .requesterName(truncate(actor.getFullName(), 100))
                    .requesterInitials(actorInitials)
                    .actionLabel("View Request")
                    .actionUrl("/pages/inbox/inbox.html?tab=personal&conversationId=" + req.getConversation().getId())
                    .isRead(false)
                    .build();
            inboxItemRepository.save(counterpartUpdate);

            sseService.notifyUser(orgId, counterpart.getId(), "inbox-item-created",
                    Map.of("conversationId", req.getConversation().getId().toString(), "section", "UPDATES"));
        }
    }

    private PersonalConversationDetailDto buildConversationDetail(
            UUID orgId,
            UUID currentUserId,
            PersonalConversation conv,
            Map<UUID, Employee> employeeByUserId,
            Instant now) {

        List<PersonalConversationMember> members = memberRepository.findByConversationWithUsers(orgId, conv.getId());
        PersonalConversationMember myMember = members.stream()
                .filter(m -> m.getUser().getId().equals(currentUserId))
                .findFirst()
                .orElse(null);

        List<PersonalMessage> msgs = messageRepository.findByConversationOrderByCreatedAtAsc(orgId, conv.getId());
        List<PersonalMessageAttachment> atts = attachmentRepository.findByConversation(orgId, conv.getId());
        Map<UUID, List<PersonalAttachmentDto>> attsByMsg = atts.stream()
                .map(attachmentService::toDto)
                .collect(Collectors.groupingBy(PersonalAttachmentDto::getMessageId));

        List<PersonalMessageRequest> reqs = requestRepository.findByConversationWithUsers(orgId, conv.getId());
        List<UUID> reqIds = reqs.stream().map(PersonalMessageRequest::getId).toList();
        Map<UUID, List<PersonalMessageRequestHistory>> historyByReq = reqIds.isEmpty()
                ? Collections.emptyMap()
                : requestHistoryRepository.findByRequestIdsOrderByCreatedAtAsc(orgId, reqIds).stream()
                        .collect(Collectors.groupingBy(h -> h.getRequest().getId()));

        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Map<UUID, PersonalRequestDto> reqByMsg = new HashMap<>();
        List<PersonalRequestDto> reqDtos = new ArrayList<>();
        for (PersonalMessageRequest r : reqs) {
            PersonalRequestDto rDto = toRequestDto(r, historyByReq.getOrDefault(r.getId(), Collections.emptyList()), ctx);
            reqDtos.add(rDto);
            // If 1 request on message, attach inline; for multi-recipient preserve list in reqDtos
            reqByMsg.putIfAbsent(r.getMessage().getId(), rDto);
        }

        List<PersonalMessageDto> msgDtos = msgs.stream()
                .map(m -> toMessageDto(
                        m,
                        employeeByUserId.get(m.getSenderUser().getId()),
                        attsByMsg.getOrDefault(m.getId(), Collections.emptyList()),
                        reqByMsg.get(m.getId()),
                        currentUserId
                ))
                .toList();

        boolean archived = myMember != null && myMember.getArchivedAt() != null;
        boolean muted = myMember != null && isMemberMuted(myMember, now);
        long msgUnread = myMember != null ? countUnreadMessages(myMember, msgs, currentUserId) : 0L;
        boolean unread = myMember != null && (myMember.isUnreadMarked() || msgUnread > 0);

        PersonalConversationSummaryDto summary = toSummaryDto(
                conv, myMember, members, msgs, reqs, atts.size(),
                unread, msgUnread, archived, muted, employeeByUserId, currentUserId
        );

        List<PersonalParticipantDto> participantDtos = members.stream()
                .filter(m -> m.getDeletedAt() == null)
                .map(m -> toParticipantDto(m.getUser(), employeeByUserId.get(m.getUser().getId()), currentUserId))
                .toList();

        return PersonalConversationDetailDto.builder()
                .conversation(summary)
                .messages(msgDtos)
                .requests(reqDtos)
                .participants(participantDtos)
                .attachments(atts.stream().map(attachmentService::toDto).toList())
                .build();
    }

    private PersonalConversationSummaryDto toSummaryDto(
            PersonalConversation conv,
            PersonalConversationMember myMember,
            List<PersonalConversationMember> members,
            List<PersonalMessage> msgs,
            List<PersonalMessageRequest> reqs,
            long attachmentCount,
            boolean unread,
            long unreadCount,
            boolean archived,
            boolean muted,
            Map<UUID, Employee> employeeByUserId,
            UUID currentUserId) {

        User displaySender = resolveDisplayCounterpart(conv, members, msgs, currentUserId);
        Employee senderEmp = displaySender != null ? employeeByUserId.get(displaySender.getId()) : null;
        String senderName = displaySender != null ? displaySender.getFullName() : "Workspace Member";

        PersonalMessageRequest primaryReq = reqs.stream()
                .filter(r -> r.getAssignedToUser().getId().equals(currentUserId))
                .findFirst()
                .orElse(reqs.isEmpty() ? null : reqs.get(0));

        List<PersonalParticipantDto> participantDtos = members.stream()
                .filter(m -> m.getDeletedAt() == null)
                .map(m -> toParticipantDto(m.getUser(), employeeByUserId.get(m.getUser().getId()), currentUserId))
                .toList();

        String typeLabel = primaryReq != null
                ? "Personal Request"
                : (conv.getRelatedEntityType() != null ? formatEntityLabel(conv.getRelatedEntityType()) : "Direct Message");

        return PersonalConversationSummaryDto.builder()
                .id(conv.getId())
                .subject(conv.getSubject())
                .conversationType(conv.getConversationType())
                .messageTypeLabel(typeLabel)
                .senderUserId(displaySender != null ? displaySender.getId() : null)
                .senderName(senderName)
                .senderInitials(mapper.computeInitials(senderName))
                .senderAvatarUrl(senderEmp != null ? senderEmp.getAvatarUrl() : null)
                .preview(conv.getLastMessagePreview())
                .relatedEntityType(conv.getRelatedEntityType())
                .relatedEntityId(conv.getRelatedEntityId())
                .relatedEntityTitle(conv.getRelatedEntityTitle())
                .relatedEntityUrl(buildEntityUrl(conv.getRelatedEntityType(), conv.getRelatedEntityId()))
                .unread(unread)
                .unreadCount(unreadCount)
                .archived(archived)
                .muted(muted)
                .hasAttachments(attachmentCount > 0)
                .attachmentCount(attachmentCount)
                .hasRequest(primaryReq != null)
                .requestStatus(primaryReq != null ? primaryReq.getStatus() : null)
                .requestPriority(primaryReq != null ? primaryReq.getPriority() : null)
                .requestDueAt(primaryReq != null ? primaryReq.getDueAt() : null)
                .requestDueStr(primaryReq != null && primaryReq.getDueAt() != null ? DUE_FMT.format(primaryReq.getDueAt()) : null)
                .participants(participantDtos)
                .lastActivityAt(conv.getLastActivityAt())
                .timeAgo(mapper.formatTimeAgo(conv.getLastActivityAt()))
                .createdAt(conv.getCreatedAt())
                .build();
    }

    private PersonalMessageDto toMessageDto(
            PersonalMessage m,
            Employee senderEmp,
            List<PersonalAttachmentDto> attachments,
            PersonalRequestDto request,
            UUID currentUserId) {
        User s = m.getSenderUser();
        return PersonalMessageDto.builder()
                .id(m.getId())
                .conversationId(m.getConversation().getId())
                .senderUserId(s.getId())
                .senderName(s.getFullName())
                .senderEmail(s.getEmail())
                .senderInitials(mapper.computeInitials(s.getFullName()))
                .senderAvatarUrl(senderEmp != null ? senderEmp.getAvatarUrl() : null)
                .sentByMe(s.getId().equals(currentUserId))
                .subject(m.getSubject())
                .messageBody(m.getMessageBody())
                .messageType(m.getMessageType())
                .relatedEntityType(m.getRelatedEntityType())
                .relatedEntityId(m.getRelatedEntityId())
                .attachments(attachments)
                .request(request)
                .createdAt(m.getCreatedAt())
                .editedAt(m.getEditedAt())
                .timeAgo(mapper.formatTimeAgo(m.getCreatedAt()))
                .build();
    }

    private PersonalRequestDto toRequestDto(
            PersonalMessageRequest r,
            List<PersonalMessageRequestHistory> history,
            OrganizationAccessService.AccessContext ctx) {

        UUID userId = ctx.user().getId();
        boolean isAssignee = r.getAssignedToUser().getId().equals(userId);
        boolean isRequester = r.getRequestedByUser().getId().equals(userId);
        boolean isAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;

        List<String> transitions = computeAvailableTransitions(r.getStatus(), isAssignee, isRequester, isAdmin);
        PersonalConversation conv = r.getConversation();

        return PersonalRequestDto.builder()
                .id(r.getId())
                .conversationId(conv.getId())
                .messageId(r.getMessage().getId())
                .inboxActionId(r.getInboxAction() != null ? r.getInboxAction().getId() : null)
                .title(r.getTitle())
                .description(r.getDescription())
                .status(r.getStatus())
                .priority(r.getPriority())
                .dueAt(r.getDueAt())
                .dueDateStr(r.getDueAt() != null ? DUE_FMT.format(r.getDueAt()) : null)
                .requestedByUserId(r.getRequestedByUser().getId())
                .requestedByName(r.getRequestedByUser().getFullName())
                .requestedByInitials(mapper.computeInitials(r.getRequestedByUser().getFullName()))
                .assignedToUserId(r.getAssignedToUser().getId())
                .assignedToName(r.getAssignedToUser().getFullName())
                .assignedToInitials(mapper.computeInitials(r.getAssignedToUser().getFullName()))
                .completedAt(r.getCompletedAt())
                .completedByName(r.getCompletedByUser() != null ? r.getCompletedByUser().getFullName() : null)
                .relatedEntityType(conv.getRelatedEntityType())
                .relatedEntityId(conv.getRelatedEntityId())
                .relatedEntityTitle(conv.getRelatedEntityTitle())
                .relatedEntityUrl(buildEntityUrl(conv.getRelatedEntityType(), conv.getRelatedEntityId()))
                .availableTransitions(transitions)
                .history(history.stream().map(h -> PersonalRequestHistoryDto.builder()
                        .id(h.getId())
                        .previousStatus(h.getPreviousStatus())
                        .newStatus(h.getNewStatus())
                        .actorUserId(h.getActorUser() != null ? h.getActorUser().getId() : null)
                        .actorName(h.getActorUser() != null ? h.getActorUser().getFullName() : "System")
                        .actorInitials(mapper.computeInitials(h.getActorUser() != null ? h.getActorUser().getFullName() : "System"))
                        .comment(h.getComment())
                        .createdAt(h.getCreatedAt())
                        .timeAgo(mapper.formatTimeAgo(h.getCreatedAt()))
                        .build()).toList())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .timeAgo(mapper.formatTimeAgo(r.getCreatedAt()))
                .build();
    }

    private List<String> computeAvailableTransitions(
            String status, boolean isAssignee, boolean isRequester, boolean isAdmin) {
        if (TERMINAL_REQUEST_STATUSES.contains(status)) {
            return Collections.emptyList();
        }
        List<String> list = new ArrayList<>();
        if (isAssignee || isAdmin) {
            if ("PENDING".equals(status) || "OVERDUE".equals(status) || "CHANGES_REQUESTED".equals(status)) {
                list.add("ACCEPTED");
            }
            if (!"SUBMITTED".equals(status)) {
                list.add("IN_PROGRESS");
                list.add("SUBMITTED");
                list.add("REJECTED");
            }
        }
        if (isRequester || isAdmin) {
            if ("SUBMITTED".equals(status)) {
                list.add("COMPLETED");
                list.add("CHANGES_REQUESTED");
            } else {
                list.add("COMPLETED");
            }
            list.add("CANCELLED");
        }
        return list.stream().distinct().toList();
    }

    private List<User> resolveAuthorizedRecipients(UUID orgId, UUID senderUserId, List<UUID> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            throw new BadRequestException("At least one active employee recipient is required");
        }
        LinkedHashMap<UUID, User> resolved = new LinkedHashMap<>();
        for (UUID candidateId : rawIds) {
            if (candidateId == null) continue;
            User targetUser = resolveOrgUser(orgId, candidateId);
            if (!targetUser.getId().equals(senderUserId)) {
                resolved.put(targetUser.getId(), targetUser);
            }
        }
        if (resolved.isEmpty()) {
            throw new BadRequestException("Please select at least one other active employee in your organization");
        }
        return new ArrayList<>(resolved.values());
    }

    private User resolveOrgUser(UUID orgId, UUID userOrEmployeeId) {
        Optional<OrganizationMembership> memberByUser = membershipRepository
                .findByOrganizationIdAndUserId(orgId, userOrEmployeeId);
        if (memberByUser.isPresent()) {
            OrganizationMembership m = memberByUser.get();
            if (m.getStatus() != MembershipStatus.ACTIVE || m.getUser().getStatus() != UserStatus.ACTIVE) {
                throw new BadRequestException("Selected recipient is not active in this organization");
            }
            return m.getUser();
        }

        Optional<Employee> empOpt = employeeRepository.findByIdAndOrganizationId(userOrEmployeeId, orgId);
        if (empOpt.isPresent() && empOpt.get().getUser() != null) {
            User u = empOpt.get().getUser();
            Optional<OrganizationMembership> empMember = membershipRepository.findByOrganizationIdAndUserId(orgId, u.getId());
            if (empMember.isPresent() && empMember.get().getStatus() == MembershipStatus.ACTIVE
                    && u.getStatus() == UserStatus.ACTIVE) {
                return u;
            }
            throw new BadRequestException("Selected employee account is not active in this organization");
        }
        throw new BadRequestException("Recipient does not belong to your active organization");
    }

    private ResolvedRelatedRecord resolveAndValidateRelatedRecord(
            OrganizationAccessService.AccessContext ctx,
            String rawType,
            UUID entityId) {

        if (rawType == null || rawType.isBlank() || "NONE".equalsIgnoreCase(rawType) || entityId == null) {
            return null;
        }
        String type = rawType.trim().toUpperCase(Locale.ROOT);
        if (!VALID_RELATED_TYPES.contains(type)) {
            throw new BadRequestException("Unsupported related record type: " + rawType);
        }
        UUID orgId = ctx.organization().getId();

        return switch (type) {
            case "PROJECT" -> {
                Project project = projectRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Related project not found"));
                if (!accessService.canViewProject(ctx, project)) {
                    throw new ForbiddenException("You do not have permission to link this project");
                }
                yield new ResolvedRelatedRecord("PROJECT", project.getId(), project.getName(), project,
                        buildEntityUrl("PROJECT", project.getId()));
            }
            case "TASK" -> {
                Task task = taskRepository.findById(entityId)
                        .filter(t -> t.getOrganization().getId().equals(orgId))
                        .orElseThrow(() -> new ResourceNotFoundException("Related task not found"));
                if (!accessService.canViewTask(ctx, task)) {
                    throw new ForbiddenException("You do not have permission to link this task");
                }
                yield new ResolvedRelatedRecord("TASK", task.getId(), task.getTitle(), task.getProject(),
                        buildEntityUrl("TASK", task.getId()));
            }
            case "DEPARTMENT" -> {
                Department dept = departmentRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Related department not found"));
                accessService.requireCanViewDepartment(ctx, dept);
                yield new ResolvedRelatedRecord("DEPARTMENT", dept.getId(), dept.getName(), null,
                        buildEntityUrl("DEPARTMENT", dept.getId()));
            }
            case "TEAM" -> {
                Team team = teamRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Related team not found"));
                accessService.requireCanViewTeam(ctx, team);
                yield new ResolvedRelatedRecord("TEAM", team.getId(), team.getName(), null,
                        buildEntityUrl("TEAM", team.getId()));
            }
            case "EMPLOYEE" -> {
                Employee emp = employeeRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Related employee not found"));
                accessService.requireCanViewEmployee(ctx, emp);
                yield new ResolvedRelatedRecord("EMPLOYEE", emp.getId(), emp.getFullName(), null,
                        buildEntityUrl("EMPLOYEE", emp.getId()));
            }
            default -> null;
        };
    }

    private void requireCanAccessRelatedRecord(
            OrganizationAccessService.AccessContext ctx,
            String entityType,
            UUID entityId) {
        if (entityType == null || entityId == null) return;
        UUID orgId = ctx.organization().getId();
        switch (entityType.toUpperCase(Locale.ROOT)) {
            case "PROJECT" -> projectRepository.findByIdAndOrganizationId(entityId, orgId)
                    .ifPresent(p -> {
                        if (!accessService.canViewProject(ctx, p)) {
                            throw new ForbiddenException("You do not have access to the project linked to this conversation");
                        }
                    });
            case "TASK" -> taskRepository.findById(entityId)
                    .filter(t -> t.getOrganization().getId().equals(orgId))
                    .ifPresent(t -> {
                        if (!accessService.canViewTask(ctx, t)) {
                            throw new ForbiddenException("You do not have access to the task linked to this conversation");
                        }
                    });
            case "EMPLOYEE" -> employeeRepository.findByIdAndOrganizationId(entityId, orgId)
                    .ifPresent(e -> accessService.requireCanViewEmployee(ctx, e));
            case "DEPARTMENT" -> departmentRepository.findByIdAndOrganizationId(entityId, orgId)
                    .ifPresent(d -> accessService.requireCanViewDepartment(ctx, d));
            case "TEAM" -> teamRepository.findByIdAndOrganizationId(entityId, orgId)
                    .ifPresent(t -> accessService.requireCanViewTeam(ctx, t));
            default -> { }
        }
    }

    private boolean canAccessRelatedRecordSilently(OrganizationAccessService.AccessContext ctx, PersonalConversation conv) {
        try {
            requireCanAccessRelatedRecord(ctx, conv.getRelatedEntityType(), conv.getRelatedEntityId());
            return true;
        } catch (ForbiddenException ex) {
            return false;
        }
    }

    private List<PersonalComposeOptionsDto.RelatedRecordOption> loadRelatedRecordOptions(
            OrganizationAccessService.AccessContext ctx,
            String relatedType,
            String needle) {
        if (relatedType == null || relatedType.isBlank() || "NONE".equalsIgnoreCase(relatedType)) {
            return Collections.emptyList();
        }
        UUID orgId = ctx.organization().getId();
        String norm = relatedType.trim().toUpperCase(Locale.ROOT);
        return switch (norm) {
            case "PROJECT" -> projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                    .filter(p -> accessService.canViewProject(ctx, p))
                    .filter(p -> needle == null || containsIgnoreCase(p.getName(), needle))
                    .limit(40)
                    .map(p -> PersonalComposeOptionsDto.RelatedRecordOption.builder()
                            .entityType("PROJECT")
                            .entityId(p.getId())
                            .title(p.getName())
                            .subtitle(p.getStatus() != null ? p.getStatus().name() : "Project")
                            .build())
                    .toList();
            case "TASK" -> taskRepository.findByOrganizationId(orgId).stream()
                    .filter(t -> accessService.canViewTask(ctx, t))
                    .filter(t -> needle == null || containsIgnoreCase(t.getTitle(), needle))
                    .limit(40)
                    .map(t -> PersonalComposeOptionsDto.RelatedRecordOption.builder()
                            .entityType("TASK")
                            .entityId(t.getId())
                            .title(t.getTitle())
                            .subtitle(t.getProject() != null ? t.getProject().getName() : "Task")
                            .build())
                    .toList();
            case "DEPARTMENT" -> departmentRepository.findByOrganizationIdOrderBySortOrderAsc(orgId).stream()
                    .filter(d -> accessService.canViewDepartment(ctx, d))
                    .filter(d -> needle == null || containsIgnoreCase(d.getName(), needle))
                    .limit(40)
                    .map(d -> PersonalComposeOptionsDto.RelatedRecordOption.builder()
                            .entityType("DEPARTMENT")
                            .entityId(d.getId())
                            .title(d.getName())
                            .subtitle("Department")
                            .build())
                    .toList();
            case "TEAM" -> teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                    .filter(t -> accessService.canViewTeam(ctx, t))
                    .filter(t -> needle == null || containsIgnoreCase(t.getName(), needle))
                    .limit(40)
                    .map(t -> PersonalComposeOptionsDto.RelatedRecordOption.builder()
                            .entityType("TEAM")
                            .entityId(t.getId())
                            .title(t.getName())
                            .subtitle(t.getDepartment() != null ? t.getDepartment().getName() : "Team")
                            .build())
                    .toList();
            case "EMPLOYEE" -> employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId).stream()
                    .filter(e -> accessService.canViewEmployee(ctx, e))
                    .filter(e -> needle == null || containsIgnoreCase(e.getFullName(), needle) || containsIgnoreCase(e.getEmail(), needle))
                    .limit(40)
                    .map(e -> PersonalComposeOptionsDto.RelatedRecordOption.builder()
                            .entityType("EMPLOYEE")
                            .entityId(e.getId())
                            .title(e.getFullName())
                            .subtitle(e.getJobTitle() != null ? e.getJobTitle() : e.getDepartmentName())
                            .build())
                    .toList();
            default -> Collections.emptyList();
        };
    }

    private Map<UUID, Employee> buildEmployeeByUserMap(UUID orgId) {
        Map<UUID, Employee> map = new HashMap<>();
        for (Employee emp : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (emp.getUser() != null) {
                map.putIfAbsent(emp.getUser().getId(), emp);
            }
        }
        return map;
    }

    private PersonalParticipantDto toParticipantDto(User u, Employee emp, UUID currentUserId) {
        return PersonalParticipantDto.builder()
                .userId(u.getId())
                .employeeId(emp != null ? emp.getId() : null)
                .fullName(u.getFullName())
                .email(u.getEmail())
                .initials(mapper.computeInitials(u.getFullName()))
                .avatarUrl(emp != null ? emp.getAvatarUrl() : null)
                .jobTitle(emp != null ? emp.getJobTitle() : "Member")
                .departmentName(emp != null ? emp.getDepartmentName() : null)
                .currentUser(u.getId().equals(currentUserId))
                .build();
    }

    private User resolveDisplayCounterpart(
            PersonalConversation conv,
            List<PersonalConversationMember> members,
            List<PersonalMessage> msgs,
            UUID currentUserId) {
        if (conv.getLastSenderUser() != null && !conv.getLastSenderUser().getId().equals(currentUserId)) {
            return conv.getLastSenderUser();
        }
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if (!msgs.get(i).getSenderUser().getId().equals(currentUserId)) {
                return msgs.get(i).getSenderUser();
            }
        }
        for (PersonalConversationMember m : members) {
            if (!m.getUser().getId().equals(currentUserId)) {
                return m.getUser();
            }
        }
        return conv.getCreatedByUser();
    }

    private long countUnreadMessages(
            PersonalConversationMember myMember,
            List<PersonalMessage> msgs,
            UUID currentUserId) {
        Instant lastReadAt = myMember.getLastReadAt();
        return msgs.stream()
                .filter(m -> !m.getSenderUser().getId().equals(currentUserId))
                .filter(m -> !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType()))
                .filter(m -> lastReadAt == null || m.getCreatedAt().isAfter(lastReadAt))
                .count();
    }

    private boolean isMemberMuted(PersonalConversationMember member, Instant now) {
        if (member.isMuted()) return true;
        return member.getMutedUntil() != null && member.getMutedUntil().isAfter(now);
    }

    private boolean isThreadMuted(UUID orgId, UUID userId, UUID threadId, Instant now) {
        return inboxMuteRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId)
                .map(m -> m.getMutedUntil() == null || m.getMutedUntil().isAfter(now))
                .orElse(false);
    }

    private boolean matchesConversationQuery(
            PersonalConversationSummaryDto s,
            List<PersonalMessage> msgs,
            String needle) {
        if (containsIgnoreCase(s.getSubject(), needle)
                || containsIgnoreCase(s.getSenderName(), needle)
                || containsIgnoreCase(s.getPreview(), needle)
                || containsIgnoreCase(s.getRelatedEntityTitle(), needle)
                || containsIgnoreCase(s.getRelatedEntityType(), needle)) {
            return true;
        }
        for (PersonalParticipantDto p : s.getParticipants()) {
            if (containsIgnoreCase(p.getFullName(), needle) || containsIgnoreCase(p.getEmail(), needle)) {
                return true;
            }
        }
        for (PersonalMessage m : msgs) {
            if (containsIgnoreCase(m.getMessageBody(), needle)) {
                return true;
            }
        }
        return false;
    }

    private String buildEntityUrl(String type, UUID entityId) {
        if (type == null || entityId == null) return null;
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "PROJECT" -> "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + entityId;
            case "TASK" -> "/pages/tasks/create.html?taskId=" + entityId;
            case "TEAM" -> "/workspace/teams/" + entityId;
            case "DEPARTMENT" -> "/workspace/departments/" + entityId;
            case "EMPLOYEE" -> "/workspace/employees/" + entityId;
            default -> null;
        };
    }

    private String formatEntityLabel(String type) {
        if (type == null) return "Related Message";
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "PROJECT" -> "Project Message";
            case "TASK" -> "Task Message";
            case "EMPLOYEE" -> "Employee Message";
            case "DEPARTMENT" -> "Department Message";
            case "TEAM" -> "Team Message";
            default -> "Related Message";
        };
    }

    private String normalizeMessageType(String raw) {
        if (raw == null || raw.isBlank()) return "MESSAGE";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if ("REQUEST".equals(upper) || "PERSONAL_REQUEST".equals(upper)) return "REQUEST";
        return "MESSAGE";
    }

    private String normalizePriority(String raw) {
        if (raw == null || raw.isBlank()) return "NORMAL";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (Set.of("NORMAL", "HIGH", "URGENT").contains(upper)) return upper;
        return "NORMAL";
    }

    private String normalizeRequestStatus(String raw) {
        return raw != null ? raw.trim().toUpperCase(Locale.ROOT) : "PENDING";
    }

    private String normalizeOrDefault(String raw, String fallback) {
        return (raw != null && !raw.isBlank()) ? raw.trim().toUpperCase(Locale.ROOT) : fallback;
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private String buildPreview(String body) {
        if (body == null) return "";
        String singleLine = body.replaceAll("\\s+", " ").trim();
        return singleLine.length() <= 140 ? singleLine : singleLine.substring(0, 137) + "...";
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
