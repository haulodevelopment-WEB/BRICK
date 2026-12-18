package com.brick.meeting.service;

import com.brick.activity.service.AuditLogService;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Employee;
import com.brick.inbox.entity.InboxAction;
import com.brick.inbox.entity.InboxActionHistory;
import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.repository.InboxActionHistoryRepository;
import com.brick.inbox.repository.InboxActionRepository;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.inbox.service.InboxActionService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.inbox.service.InboxSseService;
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
public class MeetingResponseService {

    private final OrganizationAccessService accessService;
    private final MeetingPermissionService permissionService;
    private final MeetingMapperHelper mapper;
    private final MeetingService meetingService;
    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository participantRepository;
    private final MeetingAgendaItemRepository agendaItemRepository;
    private final MeetingReminderRepository reminderRepository;
    private final MeetingRescheduleRequestRepository rescheduleRepository;
    private final InboxActionRepository inboxActionRepository;
    private final InboxActionHistoryRepository inboxActionHistoryRepository;
    private final InboxItemRepository inboxItemRepository;
    private final InboxActionService inboxActionService;
    private final InboxSseService sseService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public MeetingParticipantDto respondToMeeting(UUID meetingId, ParticipantResponseStatus targetStatus, MeetingResponseActionRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cannot respond to a cancelled meeting.");
        }

        MeetingParticipant mp = participantRepository.findActiveByMeetingIdAndUserIdForUpdate(meeting.getId(), actor.getId())
                .orElseThrow(() -> new ForbiddenException("Only invited participants can respond to this meeting."));

        if (mp.getParticipantRole() == ParticipantRole.ORGANIZER) {
            throw new BadRequestException("The meeting organizer is automatically marked as attending.");
        }

        String previousStatus = mp.getResponseStatus().name();
        String message = req != null && req.getMessage() != null && !req.getMessage().isBlank()
                ? req.getMessage().trim()
                : null;
        boolean notifyOrganizer = req == null || req.getNotifyOrganizer() == null || req.getNotifyOrganizer();

        mp.setResponseStatus(targetStatus);
        mp.setResponseMessage(message);
        mp.setRespondedAt(Instant.now());
        mp = participantRepository.save(mp);

        meetingService.recordHistory(org, meeting, mp, actor, previousStatus, targetStatus.name(), message);

        String verb = switch (targetStatus) {
            case ACCEPTED -> "accepted";
            case REJECTED -> "rejected";
            case TENTATIVE -> "marked tentative";
            default -> "updated response to " + targetStatus.name().toLowerCase(Locale.ROOT);
        };
        meetingService.recordActivity(org, meeting, actor, "PARTICIPANT_" + targetStatus.name(),
                actor.getFullName() + " " + verb + " the meeting invitation.");

        // Sync linked InboxAction/InboxItem status cleanly if this response came from meeting page
        resolveMatchingInviteInboxActions(org, meeting.getId(), actor, targetStatus, message);

        // Update linked CalendarEvent attendeesJson & trigger Google Calendar sync
        List<MeetingParticipant> allActive = participantRepository.findActiveByMeetingId(meeting.getId());
        List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
        CalendarEvent linked = meetingService.createOrUpdateLinkedCalendarEvent(meeting, allActive, null, agendaItems);
        if (targetStatus == ParticipantResponseStatus.REJECTED) {
            reminderRepository.findByMeetingIdAndUserId(meeting.getId(), actor.getId()).ifPresent(rem -> {
                if (rem.getStatus() == MeetingReminderStatus.SCHEDULED) {
                    rem.setStatus(MeetingReminderStatus.CANCELLED);
                    reminderRepository.save(rem);
                }
            });
        } else {
            meetingService.syncRemindersForMeeting(meeting, List.of(mp));
        }

        if (notifyOrganizer && !meeting.getOrganizer().getId().equals(actor.getId())) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(meeting.getOrganizer().getId()),
                    actor.getId(), actor.getFullName(),
                    "MEETING_RESPONSE_" + targetStatus.name(), "MEETING", "UPDATES", "UPDATE",
                    targetStatus == ParticipantResponseStatus.REJECTED ? "HIGH" : "NORMAL",
                    actor.getFullName() + " " + verb + ": " + meeting.getTitle(),
                    "Participant response: " + targetStatus.name(),
                    message,
                    actor.getFullName() + " " + verb + " your invitation for \"" + meeting.getTitle() + "\"."
                            + (message != null ? " Reason: " + message : ""),
                    null, null, "MEETING", meeting.getId(), meeting.getId(),
                    null, null, meeting.getMeetingDate().toString(),
                    "View Responses", "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId() + "&tab=participants",
                    false, null, null
            ));
        }

        if (linked != null) {
            eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                    org.getId(),
                    meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING,
                    linked.getId(),
                    false
            ));
        }

        auditLogService.record(org, actor, ctx.role(), "MEETING_RESPONSE_" + targetStatus.name(), "MEETING", meeting.getId(),
                Map.of("status", previousStatus), Map.of("status", targetStatus.name()), message);

        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(org.getId());
        return mapper.toParticipantDto(mp, empMap);
    }

    /**
     * Called atomically by InboxActionService when user approves/rejects an invitation card directly in Inbox.
     */
    @Transactional
    public void syncParticipantDecisionFromInboxAction(
            UUID orgId, UUID meetingId, User actor, String targetActionStatus, String comment) {
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, orgId);
        MeetingParticipant mp = participantRepository.findActiveByMeetingIdAndUserIdForUpdate(meeting.getId(), actor.getId())
                .orElseThrow(() -> new ForbiddenException("Only active invited participants can respond to this meeting invitation."));
        if (mp.getParticipantRole() == ParticipantRole.ORGANIZER) {
            throw new BadRequestException("The meeting organizer cannot reject their own meeting invitation.");
        }
        ParticipantResponseStatus targetResp = switch (targetActionStatus) {
            case "APPROVED" -> ParticipantResponseStatus.ACCEPTED;
            case "REJECTED" -> ParticipantResponseStatus.REJECTED;
            case "CHANGES_REQUESTED" -> ParticipantResponseStatus.TENTATIVE;
            default -> throw new BadRequestException("Unsupported meeting action decision: " + targetActionStatus);
        };
        String prev = mp.getResponseStatus().name();
        mp.setResponseStatus(targetResp);
        mp.setResponseMessage(comment != null && !comment.isBlank() ? comment.trim() : null);
        mp.setRespondedAt(Instant.now());
        participantRepository.save(mp);

        meetingService.recordHistory(meeting.getOrganization(), meeting, mp, actor, prev, targetResp.name(), comment);
        meetingService.recordActivity(meeting.getOrganization(), meeting, actor, "PARTICIPANT_" + targetResp.name(),
                actor.getFullName() + " responded " + targetResp.name().toLowerCase(Locale.ROOT) + " from Inbox.");

        List<MeetingParticipant> allActive = participantRepository.findActiveByMeetingId(meeting.getId());
        List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
        CalendarEvent linked = meetingService.createOrUpdateLinkedCalendarEvent(meeting, allActive, null, agendaItems);
        if (linked != null) {
            eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                    orgId, meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING, linked.getId(), false));
        }
    }

    @Transactional
    public MeetingResponseSummaryDto addParticipants(UUID meetingId, AddMeetingParticipantsRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanManageParticipants(ctx, meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cannot invite participants to a cancelled meeting.");
        }

        Set<UUID> requiredIds = new LinkedHashSet<>(req.getRequiredUserIds() != null ? req.getRequiredUserIds() : List.of());
        requiredIds.addAll(permissionService.resolveActiveUserIdsFromGroups(
                org.getId(), req.getRequiredTeamIds(), req.getRequiredDepartmentIds()));
        Set<UUID> optionalIds = new LinkedHashSet<>(req.getOptionalUserIds() != null ? req.getOptionalUserIds() : List.of());
        optionalIds.addAll(permissionService.resolveActiveUserIdsFromGroups(
                org.getId(), req.getOptionalTeamIds(), req.getOptionalDepartmentIds()));
        requiredIds.remove(null);
        optionalIds.remove(null);
        optionalIds.removeAll(requiredIds);

        Set<UUID> combined = new LinkedHashSet<>(requiredIds);
        combined.addAll(optionalIds);
        combined.remove(meeting.getOrganizer().getId());
        if (combined.isEmpty()) {
            throw new BadRequestException("Select at least one active employee to invite.");
        }

        Map<UUID, User> activeUsers = permissionService.requireActiveOrgUsers(org.getId(), combined);
        List<MeetingParticipant> existingActive = participantRepository.findActiveByMeetingId(meeting.getId());
        Set<UUID> alreadyInvitedIds = new HashSet<>();
        for (MeetingParticipant ep : existingActive) {
            alreadyInvitedIds.add(ep.getUser().getId());
        }

        Instant now = Instant.now();
        List<MeetingParticipant> newlyAdded = new ArrayList<>();
        for (UUID uid : combined) {
            if (alreadyInvitedIds.contains(uid)) {
                continue; // Duplicate prevention
            }
            ParticipantRole role = requiredIds.contains(uid) ? ParticipantRole.REQUIRED : ParticipantRole.OPTIONAL;
            MeetingParticipant mp = participantRepository.save(MeetingParticipant.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .meeting(meeting)
                    .user(activeUsers.get(uid))
                    .participantRole(role)
                    .responseStatus(ParticipantResponseStatus.PENDING)
                    .invitedBy(actor)
                    .invitedAt(now)
                    .build());
            newlyAdded.add(mp);
            meetingService.recordHistory(org, meeting, mp, actor, null, ParticipantResponseStatus.PENDING.name(),
                    req.getNote() != null ? req.getNote() : "Added to meeting");
        }

        if (!newlyAdded.isEmpty()) {
            meetingService.syncRemindersForMeeting(meeting, newlyAdded);
            List<MeetingParticipant> allActive = participantRepository.findActiveByMeetingId(meeting.getId());
            List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
            CalendarEvent linked = meetingService.createOrUpdateLinkedCalendarEvent(meeting, allActive, null, agendaItems);
            meetingService.recordActivity(org, meeting, actor, "PARTICIPANTS_ADDED",
                    actor.getFullName() + " invited " + newlyAdded.size() + " additional participant(s).");

            String url = "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId();
            String whenLabel = meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime() + " (" + meeting.getTimezone() + ")";
            for (MeetingParticipant mp : newlyAdded) {
                boolean needsAction = meeting.isRequireAttendeeResponse();
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(), org.getId(), List.of(mp.getUser().getId()),
                        actor.getId(), actor.getFullName(),
                        "MEETING_INVITATION", "MEETING",
                        needsAction ? "NEEDS_ACTION" : "UPDATES",
                        needsAction ? "APPROVAL" : "UPDATE",
                        mp.getParticipantRole() == ParticipantRole.REQUIRED ? "HIGH" : "NORMAL",
                        "Meeting Invitation: " + meeting.getTitle(),
                        (mp.getParticipantRole() == ParticipantRole.REQUIRED ? "Required" : "Optional") + " · " + whenLabel,
                        meeting.getLocation(), meeting.getDescription(),
                        null, null, "MEETING", meeting.getId(), meeting.getId(),
                        null, null, meeting.getMeetingDate().toString(),
                        needsAction ? "Respond to Invite" : "View Meeting", url,
                        needsAction, "MEETING_INVITATION", meeting.getStartAt()
                ));
            }
            if (linked != null) {
                eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                        org.getId(), meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING, linked.getId(), false));
            }
        }

        return getResponseSummary(meeting.getId());
    }

    @Transactional
    public MeetingResponseSummaryDto removeParticipant(UUID meetingId, UUID targetUserId, String reason) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanManageParticipants(ctx, meeting);

        if (Objects.equals(meeting.getOrganizer().getId(), targetUserId)) {
            throw new BadRequestException("The meeting organizer cannot be removed from the meeting.");
        }

        MeetingParticipant mp = participantRepository.findActiveByMeetingIdAndUserIdForUpdate(meeting.getId(), targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Active participant not found for user: " + targetUserId));

        String prev = mp.getResponseStatus().name();
        mp.setResponseStatus(ParticipantResponseStatus.REMOVED);
        mp.setRemovedAt(Instant.now());
        mp.setResponseMessage(reason);
        participantRepository.save(mp);

        meetingService.recordHistory(org, meeting, mp, actor, prev, ParticipantResponseStatus.REMOVED.name(), reason);
        meetingService.recordActivity(org, meeting, actor, "PARTICIPANT_REMOVED",
                actor.getFullName() + " removed " + mp.getUser().getFullName() + " from the meeting.");

        reminderRepository.findByMeetingIdAndUserId(meeting.getId(), targetUserId).ifPresent(rem -> {
            rem.setStatus(MeetingReminderStatus.CANCELLED);
            reminderRepository.save(rem);
        });
        cancelPendingActionsForParticipant(org.getId(), meeting.getId(), targetUserId, "Participant removed from meeting");

        List<MeetingParticipant> allActive = participantRepository.findActiveByMeetingId(meeting.getId());
        List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
        CalendarEvent linked = meetingService.createOrUpdateLinkedCalendarEvent(meeting, allActive, null, agendaItems);
        if (linked != null) {
            eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                    org.getId(), meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING, linked.getId(), false));
        }

        return getResponseSummary(meeting.getId());
    }

    @Transactional(readOnly = true)
    public MeetingResponseSummaryDto getResponseSummary(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanViewMeeting(ctx, meeting);
        List<MeetingParticipant> active = participantRepository.findActiveByMeetingId(meeting.getId());
        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(ctx.organization().getId());
        return mapper.toResponseSummary(active, empMap);
    }

    @Transactional
    public Map<String, Object> remindPendingAttendees(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanManageParticipants(ctx, meeting);

        List<UUID> pendingIds = participantRepository.findActiveByMeetingId(meeting.getId()).stream()
                .filter(p -> p.getParticipantRole() != ParticipantRole.ORGANIZER)
                .filter(p -> p.getResponseStatus() == ParticipantResponseStatus.PENDING)
                .map(p -> p.getUser().getId())
                .toList();

        if (!pendingIds.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), pendingIds, actor.getId(), actor.getFullName(),
                    "MEETING_RESPONSE_REMINDER", "MEETING", "UPDATES", "UPDATE", "HIGH",
                    "Reminder: RSVP requested for " + meeting.getTitle(),
                    meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime(),
                    null,
                    actor.getFullName() + " sent a reminder to respond to this meeting invitation.",
                    null, null, "MEETING", meeting.getId(), meeting.getId(),
                    null, null, meeting.getMeetingDate().toString(),
                    "Respond Now", "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId(),
                    false, null, meeting.getStartAt()
            ));
            meetingService.recordActivity(org, meeting, actor, "PENDING_REMINDED",
                    actor.getFullName() + " sent RSVP reminders to " + pendingIds.size() + " pending attendee(s).");
        }
        return Map.of("remindedCount", pendingIds.size());
    }

    @Transactional
    public MeetingRescheduleRequestDto createRescheduleRequest(UUID meetingId, CreateRescheduleRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cannot reschedule a cancelled meeting.");
        }
        MeetingParticipant mp = permissionService.requireActiveParticipant(meeting.getId(), actor.getId());
        if (req == null || req.getReason() == null || req.getReason().isBlank()) {
            throw new BadRequestException("Please provide a reason for the reschedule proposal.");
        }

        String tz = (req.getProposedTimezone() != null && !req.getProposedTimezone().isBlank())
                ? req.getProposedTimezone()
                : meeting.getTimezone();
        MeetingService.ParsedSchedule proposed = meetingService.parseAndValidateSchedule(
                req.getProposedDate(), req.getProposedStartTime(), req.getProposedEndTime(), tz, true);

        MeetingRescheduleRequest rr = rescheduleRepository.save(MeetingRescheduleRequest.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .participantId(mp.getId())
                .requestedBy(actor)
                .proposedDate(proposed.date())
                .proposedStartTime(proposed.startTime())
                .proposedEndTime(proposed.endTime())
                .proposedStartAt(proposed.startAt())
                .proposedEndAt(proposed.endAt())
                .proposedTimezone(proposed.timezone())
                .reason(req.getReason().trim())
                .status(RescheduleRequestStatus.PENDING)
                .build());

        if (mp.getParticipantRole() != ParticipantRole.ORGANIZER) {
            String prev = mp.getResponseStatus().name();
            mp.setResponseStatus(ParticipantResponseStatus.RESCHEDULE_REQUESTED);
            mp.setResponseMessage(req.getReason().trim());
            mp.setRespondedAt(Instant.now());
            participantRepository.save(mp);
            meetingService.recordHistory(org, meeting, mp, actor, prev,
                    ParticipantResponseStatus.RESCHEDULE_REQUESTED.name(), req.getReason().trim());
        }

        meetingService.recordActivity(org, meeting, actor, "RESCHEDULE_REQUESTED",
                actor.getFullName() + " proposed rescheduling to " + proposed.date() + " (" + proposed.startTime() + "–" + proposed.endTime() + ").");

        if (!meeting.getOrganizer().getId().equals(actor.getId())) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(meeting.getOrganizer().getId()),
                    actor.getId(), actor.getFullName(),
                    "MEETING_RESCHEDULE_REQUEST", "MEETING", "NEEDS_ACTION", "APPROVAL", "HIGH",
                    "Reschedule Request: " + meeting.getTitle(),
                    "Proposed: " + proposed.date() + " · " + proposed.startTime() + "–" + proposed.endTime() + " (" + proposed.timezone() + ")",
                    req.getReason().trim(),
                    actor.getFullName() + " requested a reschedule for \"" + meeting.getTitle() + "\".",
                    null, null, "MEETING_RESCHEDULE", rr.getId(), meeting.getId(),
                    null, null, proposed.date().toString(),
                    "Review Proposal", "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId() + "&tab=participants",
                    true, "MEETING_RESCHEDULE", proposed.startAt()
            ));
        }

        return mapper.toRescheduleDto(rr);
    }

    @Transactional
    public MeetingDetailDto reviewRescheduleRequest(UUID meetingId, UUID rescheduleId, ReviewRescheduleRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = meetingRepository.findByIdAndOrgForUpdate(meetingId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + meetingId));
        permissionService.requireCanEditMeeting(ctx, meeting);

        MeetingRescheduleRequest rr = rescheduleRepository
                .findByIdAndMeetingIdAndOrganizationId(rescheduleId, meeting.getId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Reschedule request not found: " + rescheduleId));
        if (rr.getStatus() != RescheduleRequestStatus.PENDING) {
            throw new ConflictException("Reschedule request has already been reviewed.");
        }

        boolean approve = req != null && "APPROVE".equalsIgnoreCase(req.getDecision());
        rr.setStatus(approve ? RescheduleRequestStatus.APPROVED : RescheduleRequestStatus.DECLINED);
        rr.setReviewedBy(actor);
        rr.setReviewedAt(Instant.now());
        rr.setReviewNote(req != null && req.getReviewNote() != null ? req.getReviewNote().trim() : null);
        rescheduleRepository.save(rr);

        inboxActionService.cancelPendingActionsForEntity(org.getId(), "MEETING_RESCHEDULE", rr.getId(),
                approve ? "Reschedule approved" : "Reschedule declined");

        if (approve) {
            UpdateMeetingRequestDto updateReq = UpdateMeetingRequestDto.builder()
                    .meetingDate(rr.getProposedDate().toString())
                    .startTime(rr.getProposedStartTime())
                    .endTime(rr.getProposedEndTime())
                    .timezone(rr.getProposedTimezone())
                    .requireReconfirmation(req.getRequireReconfirmation() == null || req.getRequireReconfirmation())
                    .changeReason("Approved reschedule request from " + rr.getRequestedBy().getFullName())
                    .build();
            return meetingService.updateMeeting(meeting.getId(), updateReq);
        }

        meetingService.recordActivity(org, meeting, actor, "RESCHEDULE_DECLINED",
                actor.getFullName() + " declined reschedule request from " + rr.getRequestedBy().getFullName() + ".");
        if (!rr.getRequestedBy().getId().equals(actor.getId())) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(rr.getRequestedBy().getId()),
                    actor.getId(), actor.getFullName(),
                    "MEETING_RESCHEDULE_DECLINED", "MEETING", "UPDATES", "UPDATE", "NORMAL",
                    "Reschedule Proposal Declined: " + meeting.getTitle(),
                    "Original time kept: " + meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime(),
                    rr.getReviewNote(),
                    actor.getFullName() + " declined the proposed reschedule time.",
                    null, null, "MEETING", meeting.getId(), meeting.getId(),
                    null, null, meeting.getMeetingDate().toString(),
                    "View Meeting", "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId(),
                    false, null, null
            ));
        }
        return meetingService.getMeetingDetail(meeting.getId());
    }

    private void resolveMatchingInviteInboxActions(
            Organization org, UUID meetingId, User actor, ParticipantResponseStatus targetStatus, String comment) {
        String actionStatus = switch (targetStatus) {
            case ACCEPTED -> "APPROVED";
            case REJECTED -> "REJECTED";
            default -> "CHANGES_REQUESTED";
        };
        List<InboxAction> pending = inboxActionRepository
                .findByOrganizationIdAndRelatedEntityTypeAndRelatedEntityIdAndStatusAndDeletedAtIsNull(
                        org.getId(), "MEETING", meetingId, "PENDING");
        Instant now = Instant.now();
        for (InboxAction action : pending) {
            if (action.getAssignedToUser() != null && Objects.equals(action.getAssignedToUser().getId(), actor.getId())) {
                action.setStatus(actionStatus);
                action.setCompletedAt(now);
                action.setCompletedByUser(actor);
                action.setDecisionComment(comment);
                inboxActionRepository.save(action);

                inboxActionHistoryRepository.save(InboxActionHistory.builder()
                        .organization(org)
                        .inboxAction(action)
                        .actorUser(actor)
                        .actionName(actionStatus)
                        .previousStatus("PENDING")
                        .newStatus(actionStatus)
                        .comment(comment)
                        .build());

                List<InboxItem> linkedItems = inboxItemRepository.findByInboxActionIdAndOrganizationId(action.getId(), org.getId());
                for (InboxItem item : linkedItems) {
                    item.setRead(true);
                    item.setReadAt(now);
                    item.setInboxSection("UPDATES");
                    item.setCategory("UPDATES");
                    item.setSection("REGISTER_TODAY");
                    item.setSubtitle("Responded: " + targetStatus.name());
                }
                if (!linkedItems.isEmpty()) {
                    inboxItemRepository.saveAll(linkedItems);
                }
                sseService.notifyUser(org.getId(), actor.getId(), "inbox-updated",
                        Map.of("actionId", action.getId().toString(), "status", actionStatus));
            }
        }
    }

    private void cancelPendingActionsForParticipant(UUID orgId, UUID meetingId, UUID userId, String reason) {
        List<InboxAction> pending = inboxActionRepository
                .findByOrganizationIdAndRelatedEntityTypeAndRelatedEntityIdAndStatusAndDeletedAtIsNull(
                        orgId, "MEETING", meetingId, "PENDING");
        Instant now = Instant.now();
        for (InboxAction action : pending) {
            if (action.getAssignedToUser() != null && Objects.equals(action.getAssignedToUser().getId(), userId)) {
                action.setStatus("CANCELLED");
                action.setCompletedAt(now);
                action.setDecisionComment(reason);
                inboxActionRepository.save(action);
                List<InboxItem> items = inboxItemRepository.findByInboxActionIdAndOrganizationId(action.getId(), orgId);
                for (InboxItem item : items) {
                    item.setInboxSection("UPDATES");
                    item.setCategory("UPDATES");
                    item.setSection("REGISTER_TODAY");
                    item.setSubtitle(reason);
                }
                if (!items.isEmpty()) {
                    inboxItemRepository.saveAll(items);
                }
            }
        }
    }
}
