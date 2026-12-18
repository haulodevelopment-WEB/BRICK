package com.brick.inbox.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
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
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InboxService {

    private final OrganizationAccessService accessService;
    private final InboxItemRepository inboxItemRepository;
    private final InboxActionRepository inboxActionRepository;
    private final InboxActionHistoryRepository inboxActionHistoryRepository;
    private final InboxMuteRepository inboxMuteRepository;
    private final InboxFollowRepository inboxFollowRepository;
    private final PersonalConversationRepository personalConversationRepository;
    private final PersonalConversationMemberRepository personalMemberRepository;
    private final PersonalMessageRepository personalMessageRepository;
    private final PersonalMessageRequestRepository personalRequestRepository;
    private final UserRepository userRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final InboxDtoMapper mapper;
    private final InboxSseService sseService;

    @Transactional(readOnly = true)
    public InboxCountsDto getSummaryCounts() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Instant now = Instant.now();
        List<InboxItem> allItems = loadVisibleItemsForUser(ctx);
        Set<String> followedKeys = buildFollowedKeySet(ctx.organization().getId(), ctx.user().getId());
        long unreadCount = countActiveUnreadInList(allItems, now);
        return computeCounts(ctx.organization().getId(), ctx.user().getId(), allItems, followedKeys, unreadCount, now);
    }

    @Transactional(readOnly = true)
    public InboxResponseDto getInbox(
            String tab,
            String filter,
            String q,
            String structuredCategory,
            String priority,
            String sort,
            int page,
            int size,
            UUID activeItemId) {

        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant now = Instant.now();

        List<InboxItem> allUserItems = loadVisibleItemsForUser(ctx);
        Set<UUID> mutedThreadIds = inboxMuteRepository.findByOrganizationIdAndUserIdOrderByCreatedAtDesc(orgId, userId)
                .stream()
                .filter(m -> m.getMutedUntil() == null || m.getMutedUntil().isAfter(now))
                .map(InboxMute::getThreadId)
                .collect(Collectors.toSet());
        Set<String> followedKeys = buildFollowedKeySet(orgId, userId);

        long unreadCount = countActiveUnreadInList(allUserItems, now);
        InboxCountsDto counts = computeCounts(orgId, userId, allUserItems, followedKeys, unreadCount, now);

        List<InboxItem> filtered = filterItems(
                allUserItems, followedKeys, now, tab, filter, q, structuredCategory, priority);

        Comparator<InboxItem> comparator = buildComparator(sort);
        filtered.sort(comparator);

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size > 0 ? size : 25, 100));
        long totalElements = filtered.size();
        int totalPages = (int) Math.max(1, Math.ceil((double) totalElements / safeSize));
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        List<InboxItem> paged = filtered.subList(fromIdx, toIdx);
        boolean hasMore = toIdx < filtered.size();

        List<InboxItemDto> attentionQueue = new ArrayList<>();
        List<InboxItemDto> updatesToday = new ArrayList<>();
        List<InboxItemDto> updatesEarlier = new ArrayList<>();
        List<InboxItemDto> flatItems = new ArrayList<>();

        Instant todayCutoff = now.minus(24, ChronoUnit.HOURS);

        for (InboxItem item : paged) {
            InboxItemDto dto = toDto(item, ctx, mutedThreadIds, followedKeys);
            flatItems.add(dto);
            String resolvedSection = mapper.resolveInboxSection(item);
            if ("NEEDS_ACTION".equalsIgnoreCase(resolvedSection) && !item.isArchived()) {
                attentionQueue.add(dto);
            } else if (item.getCreatedAt() != null
                    ? item.getCreatedAt().isAfter(todayCutoff)
                    : "REGISTER_TODAY".equalsIgnoreCase(item.getSection())) {
                updatesToday.add(dto);
            } else {
                updatesEarlier.add(dto);
            }
        }

        InboxItemDto activeDto = null;
        if (activeItemId != null) {
            Optional<InboxItem> activeOpt = allUserItems.stream()
                    .filter(i -> i.getId().equals(activeItemId))
                    .findFirst();
            if (activeOpt.isPresent()) {
                requireProjectAccessIfLinked(ctx, activeOpt.get());
                activeDto = toDtoWithHistory(activeOpt.get(), ctx, mutedThreadIds, followedKeys);
            }
        }
        if (activeDto == null && !flatItems.isEmpty()) {
            InboxItem firstEntity = !attentionQueue.isEmpty()
                    ? findByIdInList(paged, attentionQueue.get(0).getId())
                    : paged.get(0);
            if (firstEntity != null) {
                activeDto = toDtoWithHistory(firstEntity, ctx, mutedThreadIds, followedKeys);
            }
        }

        return InboxResponseDto.builder()
                .attentionQueue(attentionQueue)
                .updatesToday(updatesToday)
                .updatesEarlier(updatesEarlier)
                .items(flatItems)
                .activeItem(activeDto)
                .counts(counts)
                .page(safePage)
                .size(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .hasMore(hasMore)
                .build();
    }

    @Transactional(readOnly = true)
    public InboxItemDto getNotificationDetail(UUID id) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        requireProjectAccessIfLinked(ctx, item);

        Set<UUID> mutedThreadIds = inboxMuteRepository
                .findByOrganizationIdAndUserIdOrderByCreatedAtDesc(ctx.organization().getId(), ctx.user().getId())
                .stream()
                .filter(m -> m.getMutedUntil() == null || m.getMutedUntil().isAfter(Instant.now()))
                .map(InboxMute::getThreadId)
                .collect(Collectors.toSet());
        Set<String> followedKeys = buildFollowedKeySet(ctx.organization().getId(), ctx.user().getId());
        return toDtoWithHistory(item, ctx, mutedThreadIds, followedKeys);
    }

    @Transactional
    public InboxItemDto createInboxItem(CreateInboxItemRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Notification title is required");
        }

        Organization org = ctx.organization();
        User recipient = ctx.user();
        if (req.getTargetUserId() != null && !req.getTargetUserId().equals(ctx.user().getId())) {
            OrganizationMembership targetMembership = membershipRepository
                    .findByOrganizationIdAndUserId(org.getId(), req.getTargetUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target recipient is not a member of this organization"));
            if (targetMembership.getStatus() != MembershipStatus.ACTIVE) {
                throw new BadRequestException("Target recipient membership is not active");
            }
            recipient = userRepository.findById(req.getTargetUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target user not found"));
        }

        Project project = null;
        if (req.getProjectId() != null) {
            project = projectRepository.findByIdAndOrganizationId(req.getProjectId(), org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found in organization"));
            if (!accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
        }

        UUID eventId = req.getEventId();
        String notificationType = nonBlankOrDefault(req.getNotificationType(),
                nonBlankOrDefault(req.getItemType(), "UPDATE")).toUpperCase(Locale.ROOT);
        if (eventId != null && inboxItemRepository.existsByOrganizationIdAndUserIdAndEventIdAndNotificationType(
                org.getId(), recipient.getId(), eventId, notificationType)) {
            throw new BadRequestException("Duplicate event notification skipped");
        }

        String requestedSection = nonBlankOrDefault(req.getInboxSection(),
                nonBlankOrDefault(req.getCategory(), "UPDATES")).toUpperCase(Locale.ROOT);
        if (!"NEEDS_ACTION".equals(requestedSection) && !"ARCHIVED".equals(requestedSection)) {
            requestedSection = "UPDATES";
        }
        String structuredCategory = normalizeStructuredCategory(
                nonBlankOrDefault(req.getStructuredCategory(), req.getCategory()),
                nonBlankOrDefault(req.getItemType(), "UPDATE"));
        String section = nonBlankOrDefault(req.getSection(),
                "NEEDS_ACTION".equals(requestedSection) ? "ATTENTION_QUEUE" : "REGISTER_TODAY").toUpperCase(Locale.ROOT);
        String filterType = nonBlankOrDefault(req.getFilterType(), "ALL").toUpperCase(Locale.ROOT);
        String itemType = nonBlankOrDefault(req.getItemType(), "UPDATE").toUpperCase(Locale.ROOT);
        String priority = nonBlankOrDefault(req.getPriority(), "NORMAL").toUpperCase(Locale.ROOT);

        boolean targetingOther = !recipient.getId().equals(ctx.user().getId());
        String requesterName = targetingOther
                ? ctx.user().getFullName()
                : nonBlankOrDefault(req.getRequesterName(), ctx.user().getFullName());
        String requesterInitials = targetingOther
                ? mapper.computeInitials(requesterName)
                : nonBlankOrDefault(req.getRequesterInitials(), mapper.computeInitials(requesterName));
        String sanitizedActionUrl = sanitizeActionUrl(req.getActionUrl());

        UUID itemId = UUID.randomUUID();
        UUID entityId = req.getEntityId() != null ? req.getEntityId() : (project != null ? project.getId() : null);
        String entityType = req.getEntityType() != null ? req.getEntityType().toUpperCase(Locale.ROOT)
                : (project != null ? "PROJECT" : null);
        UUID threadId = req.getThreadId() != null ? req.getThreadId() : (entityId != null ? entityId : itemId);

        InboxAction createdAction = null;
        if ("NEEDS_ACTION".equals(requestedSection)) {
            createdAction = InboxAction.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .inboxItemId(itemId)
                    .actionType(nonBlankOrDefault(req.getActionType(), resolveDefaultActionType(itemType)))
                    .status("PENDING")
                    .title(req.getTitle().trim())
                    .description(req.getDescription())
                    .assignedToUser(recipient)
                    .requestedByUser(ctx.user())
                    .relatedEntityType(entityType)
                    .relatedEntityId(entityId)
                    .dueAt(req.getDueAt())
                    .build();
            createdAction = inboxActionRepository.save(createdAction);

            inboxActionHistoryRepository.save(InboxActionHistory.builder()
                    .organization(org)
                    .inboxAction(createdAction)
                    .actorUser(ctx.user())
                    .actionName("CREATED")
                    .previousStatus(null)
                    .newStatus("PENDING")
                    .comment("Action requested")
                    .build());
        }

        InboxItem item = InboxItem.builder()
                .id(itemId)
                .organization(org)
                .user(recipient)
                .eventId(eventId)
                .notificationType(notificationType)
                .structuredCategory(structuredCategory)
                .inboxSection(requestedSection)
                .section(section)
                .category(requestedSection)
                .filterType(filterType)
                .itemType(itemType)
                .priority(priority)
                .actorUser(ctx.user())
                .entityType(entityType)
                .entityId(entityId)
                .threadId(threadId)
                .inboxAction(createdAction)
                .title(req.getTitle().trim())
                .subtitle(req.getSubtitle())
                .quote(req.getQuote())
                .description(req.getDescription())
                .projectTitle(req.getProjectTitle() != null ? req.getProjectTitle() : (project != null ? project.getName() : null))
                .project(project)
                .requesterName(requesterName)
                .requesterInitials(requesterInitials)
                .supportingDocTitle(req.getSupportingDocTitle())
                .supportingDocId(req.getSupportingDocId())
                .dueDateStr(req.getDueDateStr())
                .actionLabel(nonBlankOrDefault(req.getActionLabel(), "NEEDS_ACTION".equals(requestedSection) ? "Review" : "View"))
                .actionUrl(sanitizedActionUrl)
                .isRead(false)
                .isArchived("ARCHIVED".equals(requestedSection))
                .archivedAt("ARCHIVED".equals(requestedSection) ? Instant.now() : null)
                .isSnoozed(false)
                .isMuted(false)
                .sortOrder(0)
                .build();

        item = inboxItemRepository.save(item);
        sseService.notifyUser(org.getId(), recipient.getId(), "inbox-item-created",
                Map.of("itemId", item.getId().toString()));
        return mapper.mapItem(item, false, false, canUserAct(ctx, item), Collections.emptyList());
    }

    @Transactional
    public InboxItemDto markAsRead(UUID id) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        if (!item.isRead()) {
            item.setRead(true);
            item.setReadAt(Instant.now());
            item = inboxItemRepository.save(item);
            sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                    Map.of("itemId", item.getId().toString(), "action", "read"));
        }
        return getNotificationDetail(item.getId());
    }

    @Transactional
    public InboxItemDto markAsUnread(UUID id) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        if (item.isRead()) {
            item.setRead(false);
            item.setReadAt(null);
            item = inboxItemRepository.save(item);
            sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                    Map.of("itemId", item.getId().toString(), "action", "unread"));
        }
        return getNotificationDetail(item.getId());
    }

    @Transactional
    public int markAllAsRead(String tab, String filter, String q, String structuredCategory, String priority) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant now = Instant.now();

        List<InboxItem> allItems = loadVisibleItemsForUser(ctx);
        Set<String> followedKeys = buildFollowedKeySet(orgId, userId);

        List<InboxItem> targets = filterItems(
                allItems, followedKeys, now,
                nonBlankOrDefault(tab, "ALL"),
                nonBlankOrDefault(filter, "ALL"),
                q, structuredCategory, priority
        ).stream().filter(i -> !i.isRead()).collect(Collectors.toList());

        for (InboxItem item : targets) {
            item.setRead(true);
            item.setReadAt(now);
        }
        if (!targets.isEmpty()) {
            inboxItemRepository.saveAll(targets);
            sseService.notifyUser(orgId, userId, "inbox-updated",
                    Map.of("action", "read-all", "updatedCount", targets.size()));
        }
        return targets.size();
    }

    @Transactional
    public InboxItemDto setArchived(UUID id, boolean archive) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        item.setArchived(archive);
        item.setArchivedAt(archive ? Instant.now() : null);
        if (archive) {
            item.setInboxSection("ARCHIVED");
            item.setCategory("ARCHIVED");
        } else {
            String restoredSection = (item.getInboxAction() != null && "PENDING".equalsIgnoreCase(item.getInboxAction().getStatus()))
                    ? "NEEDS_ACTION"
                    : ("PERSONAL".equalsIgnoreCase(item.getStructuredCategory()) && item.getInboxAction() == null
                        ? "PERSONAL"
                        : "UPDATES");
            item.setInboxSection(restoredSection);
            item.setCategory(restoredSection);
        }
        inboxItemRepository.save(item);
        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("itemId", item.getId().toString(), "action", archive ? "archive" : "restore"));
        return getNotificationDetail(item.getId());
    }

    @Transactional
    public InboxItemDto toggleArchive(UUID id) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        return setArchived(id, !item.isArchived());
    }

    @Transactional
    public int archiveAllRead() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant now = Instant.now();

        List<InboxItem> allItems = loadVisibleItemsForUser(ctx);
        List<InboxItem> toArchive = allItems.stream()
                .filter(i -> !i.isArchived() && i.isRead())
                .filter(i -> !"NEEDS_ACTION".equalsIgnoreCase(mapper.resolveInboxSection(i)))
                .collect(Collectors.toList());

        for (InboxItem item : toArchive) {
            item.setArchived(true);
            item.setArchivedAt(now);
            item.setInboxSection("ARCHIVED");
            item.setCategory("ARCHIVED");
        }
        if (!toArchive.isEmpty()) {
            inboxItemRepository.saveAll(toArchive);
            sseService.notifyUser(orgId, userId, "inbox-updated",
                    Map.of("action", "archive-read", "updatedCount", toArchive.size()));
        }
        return toArchive.size();
    }

    public InboxItem requireUserOwnedItem(UUID id, UUID orgId, UUID userId) {
        InboxItem item = inboxItemRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inbox item not found: " + id));
        if (item.getUser() == null || !item.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Inbox item not found for user: " + id);
        }
        return item;
    }

    private InboxCountsDto computeCounts(
            UUID orgId,
            UUID userId,
            List<InboxItem> items,
            Set<String> followedKeys,
            long dbUnread,
            Instant now) {
        long allCount = 0;
        long needsAction = 0;
        long updates = 0;
        long archived = 0;
        long mentions = 0;
        long following = 0;
        long snoozed = 0;

        for (InboxItem i : items) {
            if (i.isArchived()) {
                archived++;
                continue;
            }
            if (mapper.isEffectivelySnoozed(i, now)) {
                snoozed++;
                continue;
            }
            allCount++;
            String sec = mapper.resolveInboxSection(i);
            if ("NEEDS_ACTION".equalsIgnoreCase(sec)) {
                needsAction++;
            } else if (!"PERSONAL".equalsIgnoreCase(sec)) {
                updates++;
            }
            if ("MENTIONS".equalsIgnoreCase(i.getFilterType()) || "MENTION".equalsIgnoreCase(i.getItemType())
                    || "MENTION".equalsIgnoreCase(i.getNotificationType())) {
                mentions++;
            }
            if (isFollowingItem(i, followedKeys)) {
                following++;
            }
        }

        long personalAll = 0;
        long personalUnread = 0;
        long personalRequests = 0;
        long personalSent = 0;
        List<PersonalConversation> convs = personalConversationRepository.findAllForUser(orgId, userId);
        if (!convs.isEmpty()) {
            List<UUID> convIds = convs.stream().map(PersonalConversation::getId).toList();
            Map<UUID, PersonalConversationMember> myMembers = personalMemberRepository
                    .findActiveMembershipsForUser(orgId, userId).stream()
                    .collect(Collectors.toMap(m -> m.getConversation().getId(), m -> m, (a, b) -> a));
            Map<UUID, List<PersonalMessage>> msgsByConv = personalMessageRepository
                    .findByConversationIdsOrderByCreatedAtAsc(orgId, convIds).stream()
                    .collect(Collectors.groupingBy(m -> m.getConversation().getId()));
            Map<UUID, List<PersonalMessageRequest>> reqsByConv = personalRequestRepository
                    .findByConversationIdsWithUsers(orgId, convIds).stream()
                    .collect(Collectors.groupingBy(r -> r.getConversation().getId()));

            for (PersonalConversation conv : convs) {
                PersonalConversationMember member = myMembers.get(conv.getId());
                if (member == null || member.getArchivedAt() != null || member.getDeletedAt() != null) {
                    continue;
                }
                List<PersonalMessage> msgs = msgsByConv.getOrDefault(conv.getId(), Collections.emptyList());
                List<PersonalMessageRequest> reqs = reqsByConv.getOrDefault(conv.getId(), Collections.emptyList());
                boolean hasReceived = msgs.stream()
                        .anyMatch(m -> !m.getSenderUser().getId().equals(userId) && !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType()));
                boolean hasSent = msgs.stream()
                        .anyMatch(m -> m.getSenderUser().getId().equals(userId) && !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType()));
                boolean hasAssignedReq = reqs.stream().anyMatch(r -> r.getAssignedToUser().getId().equals(userId));
                boolean isReceivedView = hasReceived || hasAssignedReq || !conv.getCreatedByUser().getId().equals(userId);
                boolean unreadConv = member.isUnreadMarked() || msgs.stream()
                        .anyMatch(m -> !m.getSenderUser().getId().equals(userId)
                                && !"SYSTEM_EVENT".equalsIgnoreCase(m.getMessageType())
                                && (member.getLastReadAt() == null || m.getCreatedAt().isAfter(member.getLastReadAt())));
                if (isReceivedView) personalAll++;
                if (unreadConv) personalUnread++;
                if (!reqs.isEmpty()) personalRequests++;
                if (hasSent) personalSent++;
            }
        }

        return InboxCountsDto.builder()
                .all(allCount)
                .needsAction(needsAction)
                .updates(updates)
                .personal(personalAll)
                .personalUnread(personalUnread)
                .personalRequests(personalRequests)
                .personalSent(personalSent)
                .archived(archived)
                .unread(dbUnread)
                .mentions(mentions)
                .following(following)
                .snoozed(snoozed)
                .build();
    }

    private List<InboxItem> filterItems(
            List<InboxItem> items,
            Set<String> followedKeys,
            Instant now,
            String tab,
            String filter,
            String q,
            String structuredCategory,
            String priority) {

        String needle = q != null && !q.isBlank() ? q.trim().toLowerCase(Locale.ROOT) : null;
        String normTab = tab != null && !tab.isBlank() ? tab.trim().toUpperCase(Locale.ROOT) : "ALL";
        String normFilter = filter != null && !filter.isBlank() ? filter.trim().toUpperCase(Locale.ROOT) : "ALL";
        String normCat = structuredCategory != null && !structuredCategory.isBlank() && !"ALL".equalsIgnoreCase(structuredCategory)
                ? structuredCategory.trim().toUpperCase(Locale.ROOT) : null;
        String normPriority = priority != null && !priority.isBlank() && !"ALL".equalsIgnoreCase(priority)
                ? priority.trim().toUpperCase(Locale.ROOT) : null;

        return items.stream().filter(item -> {
            if ("SNOOZED".equals(normFilter)) {
                if (item.isArchived() || !mapper.isEffectivelySnoozed(item, now)) {
                    return false;
                }
            } else if ("ARCHIVED".equals(normTab)) {
                if (!item.isArchived()) {
                    return false;
                }
            } else {
                if (item.isArchived() || mapper.isEffectivelySnoozed(item, now)) {
                    return false;
                }
                String sec = mapper.resolveInboxSection(item);
                if ("NEEDS_ACTION".equals(normTab) && !"NEEDS_ACTION".equalsIgnoreCase(sec)) {
                    return false;
                }
                if ("UPDATES".equals(normTab) && !"UPDATES".equalsIgnoreCase(sec)) {
                    return false;
                }
                if ("PERSONAL".equals(normTab)
                        && !"PERSONAL".equalsIgnoreCase(sec)
                        && !"PERSONAL".equalsIgnoreCase(item.getStructuredCategory())) {
                    return false;
                }
            }

            if ("UNREAD".equals(normFilter) && item.isRead()) {
                return false;
            }
            if ("MENTIONS".equals(normFilter)) {
                boolean isMention = "MENTIONS".equalsIgnoreCase(item.getFilterType())
                        || "MENTION".equalsIgnoreCase(item.getItemType())
                        || "MENTION".equalsIgnoreCase(item.getNotificationType());
                if (!isMention) return false;
            }
            if ("FOLLOWING".equals(normFilter) && !isFollowingItem(item, followedKeys)) {
                return false;
            }
            if (normCat != null && !normCat.equalsIgnoreCase(item.getStructuredCategory())) {
                return false;
            }
            if (normPriority != null && !normPriority.equalsIgnoreCase(item.getPriority())) {
                return false;
            }
            if (needle != null && !matchesQuery(item, needle)) {
                return false;
            }
            return true;
        }).collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean matchesQuery(InboxItem i, String needle) {
        return containsIgnoreCase(i.getTitle(), needle)
                || containsIgnoreCase(i.getSubtitle(), needle)
                || containsIgnoreCase(i.getDescription(), needle)
                || containsIgnoreCase(i.getQuote(), needle)
                || containsIgnoreCase(i.getProjectTitle(), needle)
                || containsIgnoreCase(i.getRequesterName(), needle)
                || containsIgnoreCase(i.getSupportingDocTitle(), needle)
                || containsIgnoreCase(i.getStructuredCategory(), needle)
                || containsIgnoreCase(i.getEntityType(), needle)
                || containsIgnoreCase(i.getNotificationType(), needle);
    }

    private boolean containsIgnoreCase(String field, String needle) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(needle);
    }

    private Comparator<InboxItem> buildComparator(String sort) {
        if ("OLDEST".equalsIgnoreCase(sort)) {
            return Comparator.comparing(InboxItem::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        }
        if ("PRIORITY".equalsIgnoreCase(sort)) {
            return Comparator.comparingInt((InboxItem i) -> priorityRank(i.getPriority()))
                    .thenComparing(InboxItem::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        return Comparator.comparing(InboxItem::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparingInt(InboxItem::getSortOrder);
    }

    private int priorityRank(String p) {
        if ("URGENT".equalsIgnoreCase(p)) return 0;
        if ("HIGH".equalsIgnoreCase(p)) return 1;
        if ("NORMAL".equalsIgnoreCase(p)) return 2;
        return 3;
    }

    private InboxItemDto toDto(
            InboxItem item,
            OrganizationAccessService.AccessContext ctx,
            Set<UUID> mutedThreadIds,
            Set<String> followedKeys) {
        boolean threadMuted = item.getThreadId() != null && mutedThreadIds.contains(item.getThreadId());
        boolean following = isFollowingItem(item, followedKeys);
        boolean canAct = canUserAct(ctx, item);
        return mapper.mapItem(item, threadMuted, following, canAct, Collections.emptyList());
    }

    private InboxItemDto toDtoWithHistory(
            InboxItem item,
            OrganizationAccessService.AccessContext ctx,
            Set<UUID> mutedThreadIds,
            Set<String> followedKeys) {
        boolean threadMuted = item.getThreadId() != null && mutedThreadIds.contains(item.getThreadId());
        boolean following = isFollowingItem(item, followedKeys);
        boolean canAct = canUserAct(ctx, item);
        List<InboxActionHistory> history = item.getInboxAction() != null
                ? inboxActionHistoryRepository.findHistoryForAction(item.getInboxAction().getId(), ctx.organization().getId())
                : Collections.emptyList();
        return mapper.mapItem(item, threadMuted, following, canAct, history);
    }

    private boolean canUserAct(OrganizationAccessService.AccessContext ctx, InboxItem item) {
        if (item.getInboxAction() != null) {
            InboxAction action = item.getInboxAction();
            if (!"PENDING".equalsIgnoreCase(action.getStatus()) || action.getDeletedAt() != null) {
                return false;
            }
            if (action.getAssignedToUser() != null && action.getAssignedToUser().getId().equals(ctx.user().getId())) {
                return true;
            }
            return ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
        }
        return item.getUser() != null && item.getUser().getId().equals(ctx.user().getId());
    }

    private Set<String> buildFollowedKeySet(UUID orgId, UUID userId) {
        return inboxFollowRepository.findByOrganizationIdAndUserIdOrderByCreatedAtDesc(orgId, userId).stream()
                .map(f -> followKey(f.getEntityType(), f.getEntityId()))
                .collect(Collectors.toSet());
    }

    private boolean isFollowingItem(InboxItem item, Set<String> followedKeys) {
        if ("FOLLOWING".equalsIgnoreCase(item.getFilterType())) {
            return true;
        }
        if (item.getEntityType() != null && item.getEntityId() != null
                && followedKeys.contains(followKey(item.getEntityType(), item.getEntityId()))) {
            return true;
        }
        return item.getProject() != null && followedKeys.contains(followKey("PROJECT", item.getProject().getId()));
    }

    private String followKey(String entityType, UUID entityId) {
        return (entityType != null ? entityType.toUpperCase(Locale.ROOT) : "") + ":" + entityId;
    }

    private InboxItem findByIdInList(List<InboxItem> list, UUID id) {
        return list.stream().filter(i -> i.getId().equals(id)).findFirst().orElse(null);
    }

    private String resolveDefaultActionType(String itemType) {
        if ("DECISION".equalsIgnoreCase(itemType)) return "DECISION";
        if ("APPROVAL".equalsIgnoreCase(itemType)) return "APPROVAL";
        if ("FEEDBACK".equalsIgnoreCase(itemType)) return "REVIEW";
        return "REQUEST";
    }

    private String normalizeStructuredCategory(String candidate, String itemType) {
        if (candidate != null) {
            String upper = candidate.trim().toUpperCase(Locale.ROOT);
            if (Set.of("TASKS", "PROJECTS", "DEADLINES", "MILESTONES", "CALENDAR", "COMMENTS",
                            "TEAMS", "DEPARTMENTS", "EMPLOYEES", "DOCUMENTS", "APPROVALS", "SYSTEM")
                    .contains(upper)) {
                return upper;
            }
        }
        String t = itemType != null ? itemType.trim().toUpperCase(Locale.ROOT) : "";
        return switch (t) {
            case "APPROVAL", "DECISION" -> "APPROVALS";
            case "ASSIGNMENT", "FEEDBACK", "HANDOFF" -> "TASKS";
            case "MENTION" -> "COMMENTS";
            default -> "SYSTEM";
        };
    }

    private List<InboxItem> loadVisibleItemsForUser(OrganizationAccessService.AccessContext ctx) {
        List<InboxItem> raw = inboxItemRepository.findAllForUser(ctx.organization().getId(), ctx.user().getId());
        Map<UUID, Boolean> projectAccessCache = new HashMap<>();
        List<InboxItem> visible = new ArrayList<>(raw.size());
        for (InboxItem item : raw) {
            if (item.getProject() != null) {
                boolean allowed = projectAccessCache.computeIfAbsent(
                        item.getProject().getId(),
                        pid -> accessService.canViewProject(ctx, item.getProject()));
                if (!allowed) {
                    boolean taskAssigneeAllowed = "TASK".equalsIgnoreCase(item.getEntityType()) && item.getEntityId() != null
                            && taskRepository.findById(item.getEntityId())
                                    .filter(t -> t.getOrganization().getId().equals(ctx.organization().getId()))
                                    .map(t -> accessService.canViewTask(ctx, t))
                                    .orElse(false);
                    if (!taskAssigneeAllowed) continue;
                }
            } else if ("PROJECT".equalsIgnoreCase(item.getEntityType()) && item.getEntityId() != null) {
                UUID pid = item.getEntityId();
                boolean allowed = projectAccessCache.computeIfAbsent(pid, id ->
                        projectRepository.findByIdAndOrganizationId(id, ctx.organization().getId())
                                .map(p -> accessService.canViewProject(ctx, p))
                                .orElse(true));
                if (!allowed) continue;
            }
            visible.add(item);
        }
        return visible;
    }

    private long countActiveUnreadInList(List<InboxItem> items, Instant now) {
        return items.stream()
                .filter(i -> !i.isRead() && !i.isArchived() && !mapper.isEffectivelySnoozed(i, now))
                .count();
    }

    private boolean hasLinkedEntityAccess(OrganizationAccessService.AccessContext ctx, InboxItem item) {
        if (item.getProject() != null && !accessService.canViewProject(ctx, item.getProject())) {
            if ("TASK".equalsIgnoreCase(item.getEntityType()) && item.getEntityId() != null) {
                return taskRepository.findById(item.getEntityId())
                        .filter(t -> t.getOrganization().getId().equals(ctx.organization().getId()))
                        .map(t -> accessService.canViewTask(ctx, t))
                        .orElse(false);
            }
            return false;
        }
        if ("PROJECT".equalsIgnoreCase(item.getEntityType()) && item.getEntityId() != null) {
            return projectRepository.findByIdAndOrganizationId(item.getEntityId(), ctx.organization().getId())
                    .map(p -> accessService.canViewProject(ctx, p))
                    .orElse(true);
        }
        return true;
    }

    private void requireProjectAccessIfLinked(OrganizationAccessService.AccessContext ctx, InboxItem item) {
        if (!hasLinkedEntityAccess(ctx, item)) {
            throw new ForbiddenException("You no longer have access to the related project.");
        }
    }

    private String sanitizeActionUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("/") || lower.startsWith("https://") || lower.startsWith("http://")) {
            return trimmed;
        }
        throw new BadRequestException("Unsupported action URL scheme");
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }
}
