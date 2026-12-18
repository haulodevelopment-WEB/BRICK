package com.brick.meeting.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Employee;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.meeting.dto.*;
import com.brick.meeting.entity.*;
import com.brick.meeting.enums.*;
import com.brick.meeting.repository.*;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MeetingCommentService {

    private final OrganizationAccessService accessService;
    private final MeetingPermissionService permissionService;
    private final MeetingMapperHelper mapper;
    private final MeetingService meetingService;
    private final MeetingCommentRepository commentRepository;
    private final MeetingCommentRecipientRepository recipientRepository;
    private final MeetingParticipantRepository participantRepository;
    private final MeetingAttachmentRepository attachmentRepository;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<MeetingCommentDto> listComments(UUID meetingId, String commentTypeFilter) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        UUID viewerId = ctx.user().getId();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanViewMeeting(ctx, meeting);

        // Fetch DB-filtered comments and apply strict service-level visibility defense-in-depth
        List<MeetingComment> rawVisible = commentRepository.findVisibleCommentsForUser(meeting.getId(), org.getId(), viewerId);
        if (rawVisible.isEmpty()) {
            return Collections.emptyList();
        }

        List<UUID> commentIds = rawVisible.stream().map(MeetingComment::getId).toList();
        Map<UUID, List<MeetingCommentRecipient>> recipientsByComment = new HashMap<>();
        for (MeetingCommentRecipient r : recipientRepository.findByCommentIdIn(commentIds)) {
            recipientsByComment.computeIfAbsent(r.getComment().getId(), k -> new ArrayList<>()).add(r);
        }

        Map<UUID, List<MeetingAttachment>> attachmentsByComment = new HashMap<>();
        for (MeetingAttachment att : attachmentRepository.findByCommentIdIn(commentIds)) {
            if (permissionService.canViewAttachment(ctx, meeting, att)) {
                attachmentsByComment.computeIfAbsent(att.getCommentId(), k -> new ArrayList<>()).add(att);
            }
        }

        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(org.getId());
        boolean isOrganizerOrAdmin = permissionService.isOrganizer(meeting, viewerId) || permissionService.isAdmin(ctx);

        String requestedType = commentTypeFilter != null && !commentTypeFilter.isBlank()
                ? commentTypeFilter.trim().toUpperCase(Locale.ROOT)
                : "ALL";

        Map<UUID, MeetingCommentDto> dtoMap = new LinkedHashMap<>();
        List<MeetingCommentDto> topLevel = new ArrayList<>();

        for (MeetingComment c : rawVisible) {
            List<MeetingCommentRecipient> recList = recipientsByComment.getOrDefault(c.getId(), List.of());
            boolean isExplicitRecipient = recList.stream().anyMatch(r -> Objects.equals(r.getRecipient().getId(), viewerId));
            if (!permissionService.canViewComment(viewerId, meeting, c, isExplicitRecipient)) {
                continue;
            }
            if (!"ALL".equals(requestedType) && !c.getCommentType().name().equals(requestedType)) {
                continue;
            }
            MeetingCommentDto dto = toDto(c, recList, attachmentsByComment.getOrDefault(c.getId(), List.of()),
                    empMap, viewerId, isOrganizerOrAdmin);
            dtoMap.put(c.getId(), dto);
        }

        for (MeetingCommentDto dto : dtoMap.values()) {
            if (dto.getParentCommentId() != null && dtoMap.containsKey(dto.getParentCommentId())) {
                dtoMap.get(dto.getParentCommentId()).getReplies().add(dto);
            } else if (dto.getParentCommentId() == null) {
                topLevel.add(dto);
            } else {
                // Orphaned visible reply edge case: still display safely under top level
                topLevel.add(dto);
            }
        }
        return topLevel;
    }

    @Transactional
    public MeetingCommentDto createComment(UUID meetingId, UUID parentCommentId, CreateMeetingCommentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User author = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanViewMeeting(ctx, meeting);

        if (req == null || req.getContent() == null || req.getContent().isBlank()) {
            throw new BadRequestException("Comment content cannot be blank.");
        }
        String content = req.getContent().trim();

        MeetingComment parent = null;
        if (parentCommentId != null) {
            parent = commentRepository.findByIdAndMeetingIdAndOrganizationId(parentCommentId, meeting.getId(), org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent comment not found: " + parentCommentId));
            boolean isParentRecipient = recipientRepository.existsByCommentIdAndRecipientId(parent.getId(), author.getId());
            if (!permissionService.canViewComment(author.getId(), meeting, parent, isParentRecipient)) {
                throw new ForbiddenException("You do not have permission to reply to this comment.");
            }
        }

        MeetingCommentType type = resolveCommentType(req.getCommentType(), parent);
        if (parent != null && parent.getCommentType() == MeetingCommentType.PRIVATE && type == MeetingCommentType.PUBLIC) {
            throw new BadRequestException("Replies inside a private comment thread must remain PRIVATE.");
        }

        if (type == MeetingCommentType.PUBLIC && !permissionService.canCommentPublic(ctx, meeting)) {
            throw new ForbiddenException("Public comments are disabled or only active meeting participants can comment.");
        }
        if (type == MeetingCommentType.PRIVATE && !permissionService.canCommentPrivate(ctx, meeting)) {
            throw new ForbiddenException("Private comments are disabled or only active meeting participants can send them.");
        }

        List<MeetingParticipant> activeParticipants = participantRepository.findActiveByMeetingId(meeting.getId());
        Set<UUID> activeParticipantIds = new HashSet<>();
        Map<UUID, User> activeParticipantUserMap = new HashMap<>();
        for (MeetingParticipant p : activeParticipants) {
            activeParticipantIds.add(p.getUser().getId());
            activeParticipantUserMap.put(p.getUser().getId(), p.getUser());
        }

        Set<UUID> resolvedRecipientIds = new LinkedHashSet<>();
        if (type == MeetingCommentType.PRIVATE) {
            if (parent != null) {
                // Reply inherits authorized private conversation circle (parent author + parent recipients minus current author)
                Set<UUID> parentCircle = new LinkedHashSet<>();
                parentCircle.add(parent.getAuthor().getId());
                for (MeetingCommentRecipient r : recipientRepository.findByCommentIdIn(List.of(parent.getId()))) {
                    parentCircle.add(r.getRecipient().getId());
                }
                List<UUID> requested = req.getRecipientUserIds();
                if (requested != null && !requested.isEmpty()) {
                    for (UUID uid : requested) {
                        if (uid != null && !uid.equals(author.getId())) {
                            if (!parentCircle.contains(uid)) {
                                throw new ForbiddenException("Replies in a private thread cannot expose the thread to uninvited users.");
                            }
                            resolvedRecipientIds.add(uid);
                        }
                    }
                } else {
                    for (UUID uid : parentCircle) {
                        if (!uid.equals(author.getId())) {
                            resolvedRecipientIds.add(uid);
                        }
                    }
                }
            } else {
                List<UUID> rawRecipients = req.getRecipientUserIds();
                if (rawRecipients != null) {
                    for (UUID uid : rawRecipients) {
                        if (uid == null || uid.equals(author.getId())) continue;
                        if (!activeParticipantIds.contains(uid)) {
                            throw new BadRequestException("Private comment recipients must be active participants of this meeting.");
                        }
                        resolvedRecipientIds.add(uid);
                    }
                }
            }
            if (resolvedRecipientIds.isEmpty()) {
                throw new BadRequestException("Private comments require at least one valid meeting participant recipient.");
            }
            permissionService.requireActiveOrgUsers(org.getId(), resolvedRecipientIds);
        }

        List<MentionTokenDto> mentions = meetingService.sanitizeMentions(org.getId(), req.getMentions());

        MeetingComment saved = commentRepository.save(MeetingComment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .author(author)
                .parentCommentId(parent != null ? parent.getId() : null)
                .commentType(type)
                .content(content)
                .mentionsJson(mapper.toJson(mentions))
                .build());

        List<MeetingCommentRecipient> savedRecipients = new ArrayList<>();
        if (type == MeetingCommentType.PRIVATE) {
            for (UUID uid : resolvedRecipientIds) {
                User recUser = activeParticipantUserMap.get(uid);
                if (recUser != null) {
                    savedRecipients.add(recipientRepository.save(MeetingCommentRecipient.builder()
                            .id(UUID.randomUUID())
                            .comment(saved)
                            .recipient(recUser)
                            .build()));
                }
            }
        }

        meetingService.saveMentionsForSource(org, meeting, author, MeetingMentionSourceType.COMMENT, saved.getId(), mentions);

        String meetingUrl = "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId()
                + "&tab=comments&type=" + type.name() + "&commentId=" + saved.getId();

        if (type == MeetingCommentType.PUBLIC) {
            meetingService.recordActivity(org, meeting, author, "PUBLIC_COMMENT_ADDED",
                    author.getFullName() + " posted a public comment.");

            // Notify active participants (except author & already-mentioned recipients below)
            Set<UUID> mentionedIds = new LinkedHashSet<>();
            for (MentionTokenDto m : mentions) {
                if (m.getUserId() != null && !m.getUserId().equals(author.getId())) {
                    mentionedIds.add(m.getUserId());
                }
            }
            List<UUID> participantNotifyIds = activeParticipantIds.stream()
                    .filter(id -> !id.equals(author.getId()) && !mentionedIds.contains(id))
                    .toList();
            if (!participantNotifyIds.isEmpty()) {
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(), org.getId(), participantNotifyIds, author.getId(), author.getFullName(),
                        "MEETING_PUBLIC_COMMENT", "MEETING", "UPDATES", "COMMENT", "NORMAL",
                        author.getFullName() + " commented on " + meeting.getTitle(),
                        "Public comment", content.length() > 140 ? content.substring(0, 140) + "..." : content,
                        content, null, null, "MEETING", meeting.getId(), meeting.getId(),
                        null, null, meeting.getMeetingDate().toString(),
                        "View Comment", meetingUrl, false, null, null
                ));
            }
            if (!mentionedIds.isEmpty()) {
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(), org.getId(), new ArrayList<>(mentionedIds), author.getId(), author.getFullName(),
                        "MEETING_COMMENT_MENTION", "MEETING", "UPDATES", "MENTION", "NORMAL",
                        author.getFullName() + " mentioned you in " + meeting.getTitle(),
                        "Comment mention", content.length() > 140 ? content.substring(0, 140) + "..." : content,
                        content, null, null, "MEETING", meeting.getId(), meeting.getId(),
                        null, null, meeting.getMeetingDate().toString(),
                        "Reply in Meeting", meetingUrl, false, null, null
                ));
            }
        } else {
            // PRIVATE comments NEVER write content into meeting_activity or Google Calendar; route to Inbox PERSONAL
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), new ArrayList<>(resolvedRecipientIds), author.getId(), author.getFullName(),
                    "MEETING_PRIVATE_COMMENT", "PERSONAL", "UPDATES", "PRIVATE_COMMENT", "NORMAL",
                    "Private meeting note from " + author.getFullName(),
                    meeting.getTitle(),
                    null, // do not expose full private text in shared cards unless clicked into authorized context
                    "You received a private meeting comment in \"" + meeting.getTitle() + "\". Only selected participants can view it.",
                    null, null, "MEETING_PRIVATE_COMMENT", saved.getId(), meeting.getId(),
                    null, null, meeting.getMeetingDate().toString(),
                    "Open Private Comment", meetingUrl, false, null, null
            ));
        }

        auditLogService.record(org, author, ctx.role(),
                type == MeetingCommentType.PRIVATE ? "MEETING_PRIVATE_COMMENT_CREATED" : "MEETING_PUBLIC_COMMENT_CREATED",
                "MEETING", meeting.getId(), null,
                Map.of("commentId", saved.getId().toString(), "commentType", type.name()), null);

        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(org.getId());
        boolean isOrgOrAdmin = permissionService.isOrganizer(meeting, author.getId()) || permissionService.isAdmin(ctx);
        return toDto(saved, savedRecipients, List.of(), empMap, author.getId(), isOrgOrAdmin);
    }

    @Transactional
    public MeetingCommentDto updateComment(UUID meetingId, UUID commentId, UpdateMeetingCommentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        MeetingComment comment = commentRepository.findByIdAndMeetingIdAndOrganizationId(commentId, meeting.getId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
        if (comment.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Comment has been deleted.");
        }
        if (!Objects.equals(comment.getAuthor().getId(), actor.getId())) {
            throw new ForbiddenException("Only the comment author can edit this comment.");
        }
        if (req == null || req.getContent() == null || req.getContent().isBlank()) {
            throw new BadRequestException("Comment content cannot be blank.");
        }

        comment.setContent(req.getContent().trim());
        if (req.getMentions() != null) {
            List<MentionTokenDto> mentions = meetingService.sanitizeMentions(org.getId(), req.getMentions());
            comment.setMentionsJson(mapper.toJson(mentions));
        }
        comment.setEditedAt(Instant.now());
        comment = commentRepository.save(comment);

        List<MeetingCommentRecipient> recList = recipientRepository.findByCommentIdIn(List.of(comment.getId()));
        List<MeetingAttachment> attList = attachmentRepository.findByCommentIdIn(List.of(comment.getId()));
        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(org.getId());
        boolean isOrgOrAdmin = permissionService.isOrganizer(meeting, actor.getId()) || permissionService.isAdmin(ctx);
        return toDto(comment, recList, attList, empMap, actor.getId(), isOrgOrAdmin);
    }

    @Transactional
    public void softDeleteComment(UUID meetingId, UUID commentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        MeetingComment comment = commentRepository.findByIdAndMeetingIdAndOrganizationId(commentId, meeting.getId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));

        boolean isAuthor = Objects.equals(comment.getAuthor().getId(), actor.getId());
        boolean allowedPublicModerator = comment.getCommentType() == MeetingCommentType.PUBLIC
                && (permissionService.isOrganizer(meeting, actor.getId()) || permissionService.isAdmin(ctx));
        if (!isAuthor && !allowedPublicModerator) {
            throw new ForbiddenException("You do not have permission to delete this comment.");
        }
        comment.setDeletedAt(Instant.now());
        commentRepository.save(comment);

        auditLogService.record(org, actor, ctx.role(), "MEETING_COMMENT_DELETED", "MEETING", meeting.getId(),
                Map.of("commentId", comment.getId().toString(), "type", comment.getCommentType().name()), null, "Soft deleted");
    }

    private MeetingCommentType resolveCommentType(String rawType, MeetingComment parent) {
        if (rawType == null || rawType.isBlank()) {
            return parent != null ? parent.getCommentType() : MeetingCommentType.PUBLIC;
        }
        try {
            return MeetingCommentType.valueOf(rawType.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BadRequestException("Unsupported comment type: " + rawType);
        }
    }

    private MeetingCommentDto toDto(
            MeetingComment c,
            List<MeetingCommentRecipient> recList,
            List<MeetingAttachment> attList,
            Map<UUID, Employee> empMap,
            UUID viewerId,
            boolean isOrganizerOrAdmin) {
        User author = c.getAuthor();
        Employee emp = empMap.get(author.getId());
        String authorName = emp != null ? emp.getFullName() : author.getFullName();

        List<MeetingCommentDto.ParticipantRefDto> recipientDtos = recList.stream()
                .map(r -> {
                    User ru = r.getRecipient();
                    Employee remp = empMap.get(ru.getId());
                    String rn = remp != null ? remp.getFullName() : ru.getFullName();
                    return MeetingCommentDto.ParticipantRefDto.builder()
                            .userId(ru.getId())
                            .fullName(rn)
                            .initials(remp != null ? remp.getInitials() : mapper.computeInitials(rn))
                            .avatarUrl(remp != null ? remp.getAvatarUrl() : null)
                            .build();
                })
                .toList();

        boolean isAuthor = Objects.equals(author.getId(), viewerId);
        boolean deletable = isAuthor || (c.getCommentType() == MeetingCommentType.PUBLIC && isOrganizerOrAdmin);

        return MeetingCommentDto.builder()
                .id(c.getId())
                .meetingId(c.getMeeting().getId())
                .parentCommentId(c.getParentCommentId())
                .commentType(c.getCommentType().name())
                .content(c.getContent())
                .mentions(mapper.parseMentions(c.getMentionsJson()))
                .authorUserId(author.getId())
                .authorName(authorName)
                .authorInitials(emp != null ? emp.getInitials() : mapper.computeInitials(authorName))
                .authorAvatarUrl(emp != null ? emp.getAvatarUrl() : null)
                .recipients(recipientDtos)
                .attachments(attList.stream().map(mapper::toAttachmentDto).toList())
                .replies(new ArrayList<>())
                .createdAt(c.getCreatedAt())
                .editedAt(c.getEditedAt())
                .editable(isAuthor)
                .deletable(deletable)
                .build();
    }
}
