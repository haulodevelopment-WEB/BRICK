package com.brick.meeting.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.inbox.service.InboxActionService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.meeting.dto.*;
import com.brick.meeting.entity.*;
import com.brick.meeting.enums.*;
import com.brick.meeting.repository.*;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeetingService {

    private static final long PAST_GRACE_SECONDS = 300; // 5-minute clock-skew allowance

    private final OrganizationAccessService accessService;
    private final MeetingPermissionService permissionService;
    private final MeetingMapperHelper mapper;
    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository participantRepository;
    private final MeetingMentionRepository mentionRepository;
    private final MeetingInvitationHistoryRepository invitationHistoryRepository;
    private final MeetingActivityRepository activityRepository;
    private final MeetingAttachmentRepository attachmentRepository;
    private final MeetingAgendaItemRepository agendaItemRepository;
    private final MeetingReminderRepository reminderRepository;
    private final MeetingRescheduleRequestRepository rescheduleRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TeamRepository teamRepository;
    private final DepartmentRepository departmentRepository;
    private final ActivityEventRepository activityEventRepository;
    private final AuditLogService auditLogService;
    private final InboxActionService inboxActionService;
    private final ApplicationEventPublisher eventPublisher;

    public record ParsedSchedule(
            LocalDate date,
            String startTime,
            String endTime,
            int startMinutes,
            int endMinutes,
            String timezone,
            Instant startAt,
            Instant endAt
    ) {}

    public record RelatedEntityInfo(String type, UUID id, String title, Project linkedProject) {}

    @Transactional
    public MeetingDetailDto createMeeting(CreateMeetingRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User organizer = ctx.user();

        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Meeting title is required.");
        }
        String title = req.getTitle().trim();
        if (title.length() > 255) {
            throw new BadRequestException("Meeting title cannot exceed 255 characters.");
        }

        ParsedSchedule schedule = parseAndValidateSchedule(
                req.getMeetingDate(), req.getStartTime(), req.getEndTime(), req.getTimezone(), true);

        boolean personal = Boolean.TRUE.equals(req.getPersonal());
        Set<UUID> requiredSet = new LinkedHashSet<>(safeList(req.getRequiredAttendeeIds()));
        requiredSet.addAll(permissionService.resolveActiveUserIdsFromGroups(
                org.getId(), req.getRequiredTeamIds(), req.getRequiredDepartmentIds()));
        requiredSet.remove(null);
        requiredSet.remove(organizer.getId());

        Set<UUID> optionalSet = new LinkedHashSet<>(safeList(req.getOptionalAttendeeIds()));
        optionalSet.addAll(permissionService.resolveActiveUserIdsFromGroups(
                org.getId(), req.getOptionalTeamIds(), req.getOptionalDepartmentIds()));
        optionalSet.remove(null);
        optionalSet.remove(organizer.getId());
        optionalSet.removeAll(requiredSet); // Required takes precedence

        if (!personal && requiredSet.isEmpty()) {
            throw new BadRequestException("Select at least one required attendee, or mark this as a personal calendar event.");
        }

        Set<UUID> allAttendeeIds = new LinkedHashSet<>(requiredSet);
        allAttendeeIds.addAll(optionalSet);
        Map<UUID, User> activeAttendees = permissionService.requireActiveOrgUsers(org.getId(), allAttendeeIds);

        List<MentionTokenDto> descMentions = sanitizeMentions(org.getId(), req.getDescriptionMentions());
        List<MentionTokenDto> agendaMentions = sanitizeMentions(org.getId(), req.getAgendaMentions());

        RelatedEntityInfo related = resolveRelatedEntity(ctx, req.getRelatedEntityType(), req.getRelatedEntityId());
        int reminderMinutes = req.getReminderMinutes() != null ? Math.max(0, req.getReminderMinutes()) : 15;
        String meetingType = (req.getMeetingType() != null && !req.getMeetingType().isBlank())
                ? req.getMeetingType().trim().toUpperCase(Locale.ROOT)
                : "TEAM_SYNC";

        Meeting meeting = Meeting.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .title(title)
                .description(req.getDescription() != null ? req.getDescription().trim() : null)
                .descriptionMentionsJson(mapper.toJson(descMentions))
                .agendaSummary(req.getAgendaSummary() != null ? req.getAgendaSummary().trim() : null)
                .agendaMentionsJson(mapper.toJson(agendaMentions))
                .meetingType(meetingType)
                .organizer(organizer)
                .startAt(schedule.startAt())
                .endAt(schedule.endAt())
                .meetingDate(schedule.date())
                .startTime(schedule.startTime())
                .endTime(schedule.endTime())
                .timezone(schedule.timezone())
                .location(trimToNull(req.getLocation()))
                .meetingUrl(trimToNull(req.getMeetingUrl()))
                .status(MeetingStatus.SCHEDULED)
                .relatedEntityType(related != null ? related.type() : null)
                .relatedEntityId(related != null ? related.id() : null)
                .relatedEntityTitle(related != null ? related.title() : null)
                .requireAttendeeResponse(req.getRequireAttendeeResponse() == null || req.getRequireAttendeeResponse())
                .allowPublicComments(req.getAllowPublicComments() == null || req.getAllowPublicComments())
                .allowPrivateComments(req.getAllowPrivateComments() == null || req.getAllowPrivateComments())
                .reminderMinutes(reminderMinutes)
                .personal(personal)
                .build();
        meeting = meetingRepository.save(meeting);

        // Save participants (Organizer automatically added with ORGANIZER role + ACCEPTED)
        Instant now = Instant.now();
        List<MeetingParticipant> savedParticipants = new ArrayList<>();
        MeetingParticipant organizerParticipant = participantRepository.save(MeetingParticipant.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .user(organizer)
                .participantRole(ParticipantRole.ORGANIZER)
                .responseStatus(ParticipantResponseStatus.ACCEPTED)
                .invitedBy(organizer)
                .invitedAt(now)
                .respondedAt(now)
                .build());
        savedParticipants.add(organizerParticipant);

        List<MeetingParticipant> invitees = new ArrayList<>();
        for (UUID uid : requiredSet) {
            User attendee = activeAttendees.get(uid);
            MeetingParticipant mp = participantRepository.save(MeetingParticipant.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .meeting(meeting)
                    .user(attendee)
                    .participantRole(ParticipantRole.REQUIRED)
                    .responseStatus(ParticipantResponseStatus.PENDING)
                    .invitedBy(organizer)
                    .invitedAt(now)
                    .build());
            savedParticipants.add(mp);
            invitees.add(mp);
            recordHistory(org, meeting, mp, organizer, null, ParticipantResponseStatus.PENDING.name(), "Invited as required attendee");
        }
        for (UUID uid : optionalSet) {
            User attendee = activeAttendees.get(uid);
            MeetingParticipant mp = participantRepository.save(MeetingParticipant.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .meeting(meeting)
                    .user(attendee)
                    .participantRole(ParticipantRole.OPTIONAL)
                    .responseStatus(ParticipantResponseStatus.PENDING)
                    .invitedBy(organizer)
                    .invitedAt(now)
                    .build());
            savedParticipants.add(mp);
            invitees.add(mp);
            recordHistory(org, meeting, mp, organizer, null, ParticipantResponseStatus.PENDING.name(), "Invited as optional attendee");
        }

        // Save agenda items
        List<MeetingAgendaItem> savedAgenda = saveInitialAgendaItems(org, meeting, req.getAgendaItems(), req.getAgendaSummary());

        // Save structured @mentions (never auto-invite)
        List<MeetingMention> savedMentions = new ArrayList<>();
        savedMentions.addAll(saveMentionsForSource(org, meeting, organizer, MeetingMentionSourceType.DESCRIPTION, meeting.getId(), descMentions));
        savedMentions.addAll(saveMentionsForSource(org, meeting, organizer, MeetingMentionSourceType.AGENDA, meeting.getId(), agendaMentions));

        // Create linked CalendarEvent so BRICK Calendar views & Google Calendar sync stay unified
        CalendarEvent linkedEvent = createOrUpdateLinkedCalendarEvent(meeting, savedParticipants, related, savedAgenda);
        meeting.setCalendarEventId(linkedEvent.getId());
        meeting = meetingRepository.save(meeting);

        // Schedule meeting reminders
        syncRemindersForMeeting(meeting, savedParticipants);

        // Activity & Audit
        recordActivity(org, meeting, organizer, "MEETING_CREATED",
                organizer.getFullName() + " created meeting \"" + meeting.getTitle() + "\" with "
                        + invitees.size() + " attendee" + (invitees.size() == 1 ? "" : "s") + ".");
        activityEventRepository.save(ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .actor(organizer)
                .eventType(ActivityEventType.CALENDAR_EVENT_CREATED)
                .entityType("MEETING")
                .entityId(meeting.getId())
                .title("scheduled a meeting")
                .description(String.format("'%s' on %s (%s - %s)",
                        meeting.getTitle(), meeting.getMeetingDate(), meeting.getStartTime(), meeting.getEndTime()))
                .build());
        auditLogService.record(org, organizer, ctx.role(), "MEETING_CREATED", "MEETING", meeting.getId(),
                null, Map.of("title", meeting.getTitle(), "attendees", invitees.size()), "Meeting created");

        // Publish formal invitations (AFTER_COMMIT via InboxEventService)
        String actionUrl = "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId();
        String whenLabel = meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime() + " (" + meeting.getTimezone() + ")";
        for (MeetingParticipant mp : invitees) {
            boolean needsAction = meeting.isRequireAttendeeResponse();
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    org.getId(),
                    List.of(mp.getUser().getId()),
                    organizer.getId(),
                    organizer.getFullName(),
                    "MEETING_INVITATION",
                    "MEETING",
                    needsAction ? "NEEDS_ACTION" : "UPDATES",
                    needsAction ? "APPROVAL" : "UPDATE",
                    mp.getParticipantRole() == ParticipantRole.REQUIRED ? "HIGH" : "NORMAL",
                    "Meeting Invitation: " + meeting.getTitle(),
                    (mp.getParticipantRole() == ParticipantRole.REQUIRED ? "Required" : "Optional") + " · " + whenLabel,
                    meeting.getLocation() != null ? meeting.getLocation() : meeting.getMeetingUrl(),
                    meeting.getDescription(),
                    related != null && related.linkedProject() != null ? related.linkedProject().getName() : null,
                    related != null && related.linkedProject() != null ? related.linkedProject().getId() : null,
                    "MEETING",
                    meeting.getId(),
                    meeting.getId(),
                    null,
                    null,
                    meeting.getMeetingDate().toString(),
                    needsAction ? "Respond to Invite" : "View Meeting",
                    actionUrl,
                    needsAction,
                    "MEETING_INVITATION",
                    meeting.getStartAt()
            ));
        }

        // Notify @mentioned employees who are NOT already invited attendees (prevents duplicate notifications)
        Set<UUID> mentionedNotified = new LinkedHashSet<>();
        for (MeetingMention mm : savedMentions) {
            UUID mentionedId = mm.getMentionedUser().getId();
            if (!mentionedId.equals(organizer.getId()) && !allAttendeeIds.contains(mentionedId) && mentionedNotified.add(mentionedId)) {
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(),
                        org.getId(),
                        List.of(mentionedId),
                        organizer.getId(),
                        organizer.getFullName(),
                        "MEETING_MENTION",
                        "MEETING",
                        "UPDATES",
                        "MENTION",
                        "NORMAL",
                        organizer.getFullName() + " mentioned you in: " + meeting.getTitle(),
                        "Mentioned in meeting " + mm.getSourceType().name().toLowerCase(Locale.ROOT) + " · " + whenLabel,
                        meeting.getDescription(),
                        "You were @mentioned in this meeting. Formal attendance is separate unless invited.",
                        related != null && related.linkedProject() != null ? related.linkedProject().getName() : null,
                        related != null && related.linkedProject() != null ? related.linkedProject().getId() : null,
                        "MEETING",
                        meeting.getId(),
                        meeting.getId(),
                        null,
                        null,
                        meeting.getMeetingDate().toString(),
                        "View Mention",
                        actionUrl,
                        false,
                        null,
                        null
                ));
            }
        }

        if (req.getSyncToGoogleCalendar() == null || req.getSyncToGoogleCalendar()) {
            eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                    org.getId(),
                    meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING,
                    linkedEvent.getId(),
                    false
            ));
        }

        return getMeetingDetail(meeting.getId());
    }

    @Transactional(readOnly = true)
    public List<MeetingDetailDto> listMeetings(LocalDate fromDate, LocalDate toDate) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        List<Meeting> meetings;
        if (fromDate != null && toDate != null) {
            Instant fromTs = fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant toTs = toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            meetings = meetingRepository.findAccessibleMeetingsInRange(orgId, userId, fromTs, toTs);
        } else {
            meetings = meetingRepository.findAccessibleMeetings(orgId, userId);
        }

        return meetings.stream()
                .filter(m -> permissionService.canViewMeeting(ctx, m))
                .map(m -> buildDetail(ctx, m))
                .toList();
    }

    @Transactional(readOnly = true)
    public MeetingDetailDto getMeetingDetail(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanViewMeeting(ctx, meeting);
        return buildDetail(ctx, meeting);
    }

    @Transactional
    public MeetingDetailDto updateMeeting(UUID meetingId, UpdateMeetingRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = meetingRepository.findByIdAndOrgForUpdate(meetingId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + meetingId));
        permissionService.requireCanEditMeeting(ctx, meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cancelled meetings cannot be edited.");
        }

        Instant prevStart = meeting.getStartAt();
        Instant prevEnd = meeting.getEndAt();

        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            String t = req.getTitle().trim();
            if (t.length() > 255) throw new BadRequestException("Meeting title cannot exceed 255 characters.");
            meeting.setTitle(t);
        }
        if (req.getDescription() != null) {
            meeting.setDescription(trimToNull(req.getDescription()));
        }
        if (req.getDescriptionMentions() != null) {
            List<MentionTokenDto> dm = sanitizeMentions(org.getId(), req.getDescriptionMentions());
            meeting.setDescriptionMentionsJson(mapper.toJson(dm));
            mentionRepository.deleteByMeetingIdAndSourceType(meeting.getId(), MeetingMentionSourceType.DESCRIPTION);
            saveMentionsForSource(org, meeting, actor, MeetingMentionSourceType.DESCRIPTION, meeting.getId(), dm);
        }
        if (req.getAgendaSummary() != null) {
            meeting.setAgendaSummary(trimToNull(req.getAgendaSummary()));
        }
        if (req.getAgendaMentions() != null) {
            List<MentionTokenDto> am = sanitizeMentions(org.getId(), req.getAgendaMentions());
            meeting.setAgendaMentionsJson(mapper.toJson(am));
            mentionRepository.deleteByMeetingIdAndSourceType(meeting.getId(), MeetingMentionSourceType.AGENDA);
            saveMentionsForSource(org, meeting, actor, MeetingMentionSourceType.AGENDA, meeting.getId(), am);
        }
        if (req.getMeetingType() != null && !req.getMeetingType().isBlank()) {
            meeting.setMeetingType(req.getMeetingType().trim().toUpperCase(Locale.ROOT));
        }

        String dateStr = req.getMeetingDate() != null ? req.getMeetingDate() : meeting.getMeetingDate().toString();
        String startStr = req.getStartTime() != null ? req.getStartTime() : meeting.getStartTime();
        String endStr = req.getEndTime() != null ? req.getEndTime() : meeting.getEndTime();
        String tzStr = req.getTimezone() != null ? req.getTimezone() : meeting.getTimezone();

        boolean scheduleProvided = req.getMeetingDate() != null || req.getStartTime() != null
                || req.getEndTime() != null || req.getTimezone() != null;
        if (scheduleProvided) {
            ParsedSchedule sched = parseAndValidateSchedule(dateStr, startStr, endStr, tzStr, false);
            meeting.setMeetingDate(sched.date());
            meeting.setStartTime(sched.startTime());
            meeting.setEndTime(sched.endTime());
            meeting.setTimezone(sched.timezone());
            meeting.setStartAt(sched.startAt());
            meeting.setEndAt(sched.endAt());
        }

        if (req.getLocation() != null) {
            meeting.setLocation(trimToNull(req.getLocation()));
        }
        if (req.getMeetingUrl() != null) {
            meeting.setMeetingUrl(trimToNull(req.getMeetingUrl()));
        }
        if (req.getRequireAttendeeResponse() != null) {
            meeting.setRequireAttendeeResponse(req.getRequireAttendeeResponse());
        }
        if (req.getAllowPublicComments() != null) {
            meeting.setAllowPublicComments(req.getAllowPublicComments());
        }
        if (req.getAllowPrivateComments() != null) {
            meeting.setAllowPrivateComments(req.getAllowPrivateComments());
        }
        if (req.getReminderMinutes() != null) {
            meeting.setReminderMinutes(Math.max(0, req.getReminderMinutes()));
        }
        if (req.getDecisionSummary() != null) {
            meeting.setDecisionSummary(trimToNull(req.getDecisionSummary()));
        }
        if (req.getRelatedEntityType() != null && req.getRelatedEntityId() != null) {
            RelatedEntityInfo related = resolveRelatedEntity(ctx, req.getRelatedEntityType(), req.getRelatedEntityId());
            if (related != null) {
                meeting.setRelatedEntityType(related.type());
                meeting.setRelatedEntityId(related.id());
                meeting.setRelatedEntityTitle(related.title());
            }
        }

        boolean timeChanged = !Objects.equals(prevStart, meeting.getStartAt()) || !Objects.equals(prevEnd, meeting.getEndAt());
        meeting = meetingRepository.save(meeting);

        List<MeetingParticipant> activeParticipants = participantRepository.findActiveByMeetingId(meeting.getId());
        if (timeChanged && Boolean.TRUE.equals(req.getRequireReconfirmation())) {
            for (MeetingParticipant mp : activeParticipants) {
                if (mp.getParticipantRole() != ParticipantRole.ORGANIZER) {
                    String prev = mp.getResponseStatus().name();
                    mp.setResponseStatus(ParticipantResponseStatus.PENDING);
                    mp.setRespondedAt(null);
                    participantRepository.save(mp);
                    recordHistory(org, meeting, mp, actor, prev, ParticipantResponseStatus.PENDING.name(),
                            req.getChangeReason() != null ? req.getChangeReason() : "Meeting schedule changed; reconfirmation required");
                }
            }
        }

        List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
        RelatedEntityInfo relInfo = resolveExistingRelatedInfo(ctx, meeting);
        CalendarEvent linkedEvent = createOrUpdateLinkedCalendarEvent(meeting, activeParticipants, relInfo, agendaItems);
        if (meeting.getCalendarEventId() == null && linkedEvent != null) {
            meeting.setCalendarEventId(linkedEvent.getId());
            meetingRepository.save(meeting);
        }

        syncRemindersForMeeting(meeting, activeParticipants);

        recordActivity(org, meeting, actor, timeChanged ? "MEETING_RESCHEDULED" : "MEETING_UPDATED",
                actor.getFullName() + (timeChanged ? " updated the meeting schedule." : " updated meeting details."));

        List<UUID> notifyUserIds = activeParticipants.stream()
                .map(p -> p.getUser().getId())
                .filter(id -> !id.equals(actor.getId()))
                .toList();
        if (!notifyUserIds.isEmpty()) {
            boolean reconfirm = timeChanged && Boolean.TRUE.equals(req.getRequireReconfirmation());
            String url = "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId();
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    org.getId(),
                    notifyUserIds,
                    actor.getId(),
                    actor.getFullName(),
                    reconfirm ? "MEETING_INVITATION" : "MEETING_UPDATED",
                    "MEETING",
                    reconfirm ? "NEEDS_ACTION" : "UPDATES",
                    reconfirm ? "APPROVAL" : "UPDATE",
                    reconfirm ? "HIGH" : "NORMAL",
                    (timeChanged ? "Meeting Rescheduled: " : "Meeting Updated: ") + meeting.getTitle(),
                    meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime() + " (" + meeting.getTimezone() + ")",
                    req.getChangeReason(),
                    meeting.getDescription(),
                    null, null,
                    "MEETING", meeting.getId(), meeting.getId(),
                    null, null,
                    meeting.getMeetingDate().toString(),
                    reconfirm ? "Reconfirm Invite" : "View Update",
                    url,
                    reconfirm,
                    reconfirm ? "MEETING_INVITATION" : null,
                    meeting.getStartAt()
            ));
        }

        if (linkedEvent != null) {
            eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                    org.getId(),
                    meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING,
                    linkedEvent.getId(),
                    false
            ));
        }
        return getMeetingDetail(meeting.getId());
    }

    @Transactional
    public MeetingDetailDto cancelMeeting(UUID meetingId, String reason) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User actor = ctx.user();
        Meeting meeting = meetingRepository.findByIdAndOrgForUpdate(meetingId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + meetingId));
        permissionService.requireCanEditMeeting(ctx, meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            return getMeetingDetail(meeting.getId());
        }

        meeting.setStatus(MeetingStatus.CANCELLED);
        meeting.setCancelledAt(Instant.now());
        meetingRepository.save(meeting);

        List<MeetingParticipant> participants = participantRepository.findActiveByMeetingId(meeting.getId());
        for (MeetingParticipant mp : participants) {
            if (mp.getParticipantRole() != ParticipantRole.ORGANIZER) {
                String prev = mp.getResponseStatus().name();
                mp.setResponseStatus(ParticipantResponseStatus.CANCELLED);
                participantRepository.save(mp);
                recordHistory(org, meeting, mp, actor, prev, ParticipantResponseStatus.CANCELLED.name(), reason);
            }
        }

        // Cancel pending scheduled reminders & inbox actions
        for (MeetingReminder mr : reminderRepository.findByMeetingId(meeting.getId())) {
            if (mr.getStatus() == MeetingReminderStatus.SCHEDULED) {
                mr.setStatus(MeetingReminderStatus.CANCELLED);
                reminderRepository.save(mr);
            }
        }
        inboxActionService.cancelPendingActionsForEntity(org.getId(), "MEETING", meeting.getId(),
                reason != null && !reason.isBlank() ? reason : "Meeting cancelled by organizer");

        if (meeting.getCalendarEventId() != null) {
            UUID ceId = meeting.getCalendarEventId();
            calendarEventRepository.findByIdAndOrganizationId(ceId, org.getId()).ifPresent(ce -> {
                ce.setRsvpStatus("Cancelled");
                calendarEventRepository.save(ce);
                eventPublisher.publishEvent(new CalendarSyncDomainEvent(
                        org.getId(),
                        meeting.isPersonal() ? SyncEntityType.PERSONAL_EVENT : SyncEntityType.MEETING,
                        ce.getId(),
                        true
                ));
            });
        }

        recordActivity(org, meeting, actor, "MEETING_CANCELLED",
                actor.getFullName() + " cancelled the meeting" + (reason != null && !reason.isBlank() ? ": " + reason.trim() : "."));

        List<UUID> notifyIds = participants.stream()
                .map(p -> p.getUser().getId())
                .filter(id -> !id.equals(actor.getId()))
                .toList();
        if (!notifyIds.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), notifyIds, actor.getId(), actor.getFullName(),
                    "MEETING_CANCELLED", "MEETING", "UPDATES", "UPDATE", "HIGH",
                    "Meeting Cancelled: " + meeting.getTitle(),
                    meeting.getMeetingDate() + " · " + meeting.getStartTime() + "–" + meeting.getEndTime(),
                    reason,
                    "This meeting has been cancelled by " + actor.getFullName() + ".",
                    null, null, "MEETING", meeting.getId(), meeting.getId(),
                    null, null, meeting.getMeetingDate().toString(),
                    "View Details", "/pages/calendar/meetings/meeting-details.html?meetingId=" + meeting.getId(),
                    false, null, null
            ));
        }

        return getMeetingDetail(meeting.getId());
    }

    @Transactional
    public MeetingAgendaItemDto addAgendaItem(UUID meetingId, CreateAgendaItemRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanEditMeeting(ctx, meeting);
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Agenda topic title is required.");
        }

        User owner = null;
        if (req.getOwnerUserId() != null) {
            owner = permissionService.requireActiveOrgUsers(ctx.organization().getId(), List.of(req.getOwnerUserId()))
                    .get(req.getOwnerUserId());
        }
        int nextSort = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId()).size();
        MeetingAgendaItem item = agendaItemRepository.save(MeetingAgendaItem.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .meeting(meeting)
                .title(req.getTitle().trim())
                .description(trimToNull(req.getDescription()))
                .sortOrder(req.getSortOrder() != null ? req.getSortOrder() : nextSort)
                .decisionText(trimToNull(req.getDecisionText()))
                .owner(owner)
                .build());
        recordActivity(ctx.organization(), meeting, ctx.user(), "AGENDA_ADDED",
                ctx.user().getFullName() + " added agenda topic \"" + item.getTitle() + "\".");
        return mapper.toAgendaDto(item);
    }

    @Transactional
    public MeetingAgendaItemDto updateAgendaItem(UUID meetingId, UUID agendaId, UpdateAgendaItemRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanEditMeeting(ctx, meeting);

        MeetingAgendaItem item = agendaItemRepository
                .findByIdAndMeetingIdAndOrganizationId(agendaId, meeting.getId(), ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Agenda item not found: " + agendaId));

        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            item.setTitle(req.getTitle().trim());
        }
        if (req.getDescription() != null) {
            item.setDescription(trimToNull(req.getDescription()));
        }
        if (req.getCompleted() != null) {
            item.setCompleted(req.getCompleted());
        }
        if (req.getDecisionText() != null) {
            item.setDecisionText(trimToNull(req.getDecisionText()));
        }
        if (req.getOwnerUserId() != null) {
            User owner = permissionService.requireActiveOrgUsers(ctx.organization().getId(), List.of(req.getOwnerUserId()))
                    .get(req.getOwnerUserId());
            item.setOwner(owner);
        }
        item = agendaItemRepository.save(item);
        return mapper.toAgendaDto(item);
    }

    @Transactional
    public MeetingAgendaItemDto convertAgendaItemToTask(UUID meetingId, UUID agendaId, ConvertActionItemTaskRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanEditMeeting(ctx, meeting);

        MeetingAgendaItem item = agendaItemRepository
                .findByIdAndMeetingIdAndOrganizationId(agendaId, meeting.getId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Agenda item not found: " + agendaId));

        if (item.getLinkedTask() != null) {
            return mapper.toAgendaDto(item);
        }

        User assignee = ctx.user();
        boolean isPersonalOrg = "PERSONAL".equalsIgnoreCase(org.getAccountType());
        if (!isPersonalOrg) {
            if (req != null && req.getAssigneeUserId() != null) {
                assignee = permissionService.requireActiveOrgUsers(org.getId(), List.of(req.getAssigneeUserId()))
                        .get(req.getAssigneeUserId());
            } else if (item.getOwner() != null) {
                assignee = item.getOwner();
            }
        }

        Project project = null;
        if (req != null && req.getProjectId() != null) {
            project = projectRepository.findByIdAndOrganizationId(req.getProjectId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Selected project does not belong to this organization."));
        } else if ("PROJECT".equals(meeting.getRelatedEntityType()) && meeting.getRelatedEntityId() != null) {
            project = projectRepository.findByIdAndOrganizationId(meeting.getRelatedEntityId(), org.getId()).orElse(null);
        }

        LocalDate dueDate = meeting.getMeetingDate();
        if (req != null && req.getDueDate() != null && !req.getDueDate().isBlank()) {
            dueDate = LocalDate.parse(req.getDueDate().trim());
        }
        TaskPriority prio = TaskPriority.MEDIUM;
        if (req != null && req.getPriority() != null && !req.getPriority().isBlank()) {
            try {
                prio = TaskPriority.valueOf(req.getPriority().trim().toUpperCase(Locale.ROOT));
            } catch (Exception ignored) {}
        }

        String taskTitle = req != null && req.getTitle() != null && !req.getTitle().isBlank()
                ? req.getTitle().trim()
                : item.getTitle();
        String taskDesc = req != null && req.getDescription() != null && !req.getDescription().isBlank()
                ? req.getDescription().trim()
                : "Created from meeting \"" + meeting.getTitle() + "\""
                  + (item.getDecisionText() != null ? "\nDecision: " + item.getDecisionText() : "");

        Task task = taskRepository.save(Task.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .title(taskTitle)
                .description(taskDesc)
                .assignee(assignee)
                .creator(ctx.user())
                .priority(prio)
                .status(TaskStatus.TODO)
                .startDate(LocalDate.now())
                .dueDate(dueDate)
                .taskCode("MT-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT))
                .sourceType("MEETING_AGENDA")
                .sourceId(item.getId())
                .build());

        item.setLinkedTask(task);
        item.setCompleted(true);
        item = agendaItemRepository.save(item);

        recordActivity(org, meeting, ctx.user(), "ACTION_ITEM_CONVERTED",
                ctx.user().getFullName() + " converted \"" + taskTitle + "\" into BRICK task " + task.getTaskCode() + ".");
        return mapper.toAgendaDto(item);
    }

    @Transactional(readOnly = true)
    public List<MeetingActivityDto> listActivity(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanViewMeeting(ctx, meeting);
        return activityRepository.findByMeetingIdOrderByCreatedAtDesc(meeting.getId()).stream()
                .map(mapper::toActivityDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MeetingInvitationHistoryDto> listInvitationHistory(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanViewMeeting(ctx, meeting);
        return invitationHistoryRepository.findByMeetingIdOrderByCreatedAtDesc(meeting.getId()).stream()
                .map(mapper::toInvitationHistoryDto)
                .toList();
    }

    public ParsedSchedule parseAndValidateSchedule(
            String dateStr, String startTimeStr, String endTimeStr, String tzStr, boolean rejectPast) {
        if (dateStr == null || dateStr.isBlank()) {
            throw new BadRequestException("Meeting date is required.");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(dateStr.trim());
        } catch (Exception e) {
            throw new BadRequestException("Invalid meeting date format (expected YYYY-MM-DD).");
        }

        if (startTimeStr == null || startTimeStr.isBlank() || endTimeStr == null || endTimeStr.isBlank()) {
            throw new BadRequestException("Start time and end time are required.");
        }
        LocalTime start;
        LocalTime end;
        try {
            start = LocalTime.parse(startTimeStr.trim());
            end = LocalTime.parse(endTimeStr.trim());
        } catch (Exception e) {
            throw new BadRequestException("Invalid time format (expected HH:mm).");
        }
        if (!end.isAfter(start)) {
            throw new BadRequestException("End time must be strictly after start time.");
        }

        String effectiveTz = (tzStr != null && !tzStr.isBlank()) ? tzStr.trim() : "Asia/Kolkata";
        ZoneId zone;
        try {
            zone = ZoneId.of(effectiveTz);
        } catch (Exception e) {
            throw new BadRequestException("Invalid timezone identifier: " + effectiveTz);
        }

        Instant startAt = ZonedDateTime.of(date, start, zone).toInstant();
        Instant endAt = ZonedDateTime.of(date, end, zone).toInstant();
        if (rejectPast && startAt.isBefore(Instant.now().minusSeconds(PAST_GRACE_SECONDS))) {
            throw new BadRequestException("Cannot create a meeting scheduled in the past.");
        }

        int startMin = start.getHour() * 60 + start.getMinute();
        int endMin = end.getHour() * 60 + end.getMinute();
        return new ParsedSchedule(
                date,
                String.format("%02d:%02d", start.getHour(), start.getMinute()),
                String.format("%02d:%02d", end.getHour(), end.getMinute()),
                startMin,
                endMin,
                zone.getId(),
                startAt,
                endAt
        );
    }

    public List<MentionTokenDto> sanitizeMentions(UUID orgId, List<MentionTokenDto> rawMentions) {
        if (rawMentions == null || rawMentions.isEmpty()) {
            return Collections.emptyList();
        }
        List<UUID> ids = rawMentions.stream()
                .map(MentionTokenDto::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Collections.emptyList();
        }
        Map<UUID, User> activeUsers = permissionService.requireActiveOrgUsers(orgId, ids);
        Map<UUID, Employee> empMap = mapper.loadEmployeeMapByUserId(orgId);

        List<MentionTokenDto> sanitized = new ArrayList<>();
        for (MentionTokenDto token : rawMentions) {
            if (token == null || token.getUserId() == null) continue;
            User u = activeUsers.get(token.getUserId());
            Employee emp = empMap.get(u.getId());
            String name = emp != null ? emp.getFullName() : u.getFullName();
            sanitized.add(MentionTokenDto.builder()
                    .userId(u.getId())
                    .fullName(name)
                    .initials(emp != null ? emp.getInitials() : mapper.computeInitials(name))
                    .avatarUrl(emp != null ? emp.getAvatarUrl() : null)
                    .email(u.getEmail())
                    .startOffset(token.getStartOffset())
                    .endOffset(token.getEndOffset())
                    .build());
        }
        return sanitized;
    }

    public List<MeetingMention> saveMentionsForSource(
            Organization org,
            Meeting meeting,
            User actor,
            MeetingMentionSourceType sourceType,
            UUID sourceRecordId,
            List<MentionTokenDto> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return Collections.emptyList();
        }
        List<UUID> ids = tokens.stream().map(MentionTokenDto::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, User> users = permissionService.requireActiveOrgUsers(org.getId(), ids);
        List<MeetingMention> saved = new ArrayList<>();
        for (UUID uid : ids) {
            User mentioned = users.get(uid);
            saved.add(mentionRepository.save(MeetingMention.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .meeting(meeting)
                    .mentionedUser(mentioned)
                    .mentionedBy(actor)
                    .sourceType(sourceType)
                    .sourceRecordId(sourceRecordId)
                    .displayName(mentioned.getFullName())
                    .build()));
        }
        return saved;
    }

    public CalendarEvent createOrUpdateLinkedCalendarEvent(
            Meeting meeting,
            List<MeetingParticipant> activeParticipants,
            RelatedEntityInfo related,
            List<MeetingAgendaItem> agendaItems) {
        CalendarEvent event = null;
        if (meeting.getCalendarEventId() != null) {
            event = calendarEventRepository
                    .findByIdAndOrganizationId(meeting.getCalendarEventId(), meeting.getOrganization().getId())
                    .orElse(null);
        }
        if (event == null) {
            event = CalendarEvent.builder()
                    .id(UUID.randomUUID())
                    .organization(meeting.getOrganization())
                    .user(meeting.getOrganizer())
                    .meetingId(meeting.getId())
                    .sourceEntityType("MEETING")
                    .sourceEntityId(meeting.getId())
                    .build();
        }

        int startMin = parseMinutes(meeting.getStartTime());
        int endMin = parseMinutes(meeting.getEndTime());
        int dayOfWeek = (meeting.getMeetingDate().getDayOfWeek().getValue() - 1 + 7) % 7;

        List<String> attendeeNames = activeParticipants.stream()
                .filter(p -> p.getParticipantRole() != ParticipantRole.ORGANIZER)
                .map(p -> p.getUser().getFullName())
                .toList();

        List<Map<String, Object>> structuredAttendees = activeParticipants.stream()
                .map(p -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("userId", p.getUser().getId().toString());
                    m.put("name", p.getUser().getFullName());
                    m.put("email", p.getUser().getEmail());
                    m.put("role", p.getParticipantRole().name());
                    m.put("status", p.getResponseStatus().name());
                    return m;
                })
                .toList();

        List<String> agendaStrings = agendaItems.stream().map(MeetingAgendaItem::getTitle).toList();

        event.setMeetingId(meeting.getId());
        event.setTitle(meeting.getTitle());
        event.setDescription(meeting.getDescription());
        event.setEventDate(meeting.getMeetingDate());
        event.setStartTime(meeting.getStartTime());
        event.setEndTime(meeting.getEndTime());
        event.setStartMinutes(startMin);
        event.setEndMinutes(endMin);
        event.setDayOfWeek(dayOfWeek);
        event.setProject(related != null ? related.title() : "Workspace");
        event.setSubtitle(meeting.getMeetingType() + " · " + meeting.getTimezone());
        event.setCategory(meeting.isPersonal() ? "personal" : "meeting");
        event.setColorTheme(meeting.isPersonal() ? "cream" : "lavender");
        event.setCalendarSource("brick");
        event.setIcon("calendar");
        event.setLocation(meeting.getLocation());
        event.setMeetingUrl(meeting.getMeetingUrl() != null ? meeting.getMeetingUrl() : meeting.getLocation());
        event.setAttendees(String.join(", ", attendeeNames));
        event.setAttendeesJson(mapper.toJson(structuredAttendees));
        event.setAgendaText(!agendaStrings.isEmpty() ? mapper.toJson(agendaStrings) : meeting.getAgendaSummary());
        event.setOrganizerName(meeting.getOrganizer().getFullName());
        event.setOrganizerRole("Organizer");
        event.setRsvpStatus(meeting.getStatus() == MeetingStatus.CANCELLED ? "Cancelled" : "Accepted");
        event.setSourceEntityType("MEETING");
        event.setSourceEntityId(meeting.getId());

        return calendarEventRepository.save(event);
    }

    public void syncRemindersForMeeting(Meeting meeting, List<MeetingParticipant> activeParticipants) {
        if (meeting.getStatus() == MeetingStatus.CANCELLED || meeting.getReminderMinutes() <= 0) {
            return;
        }
        Instant remindAt = meeting.getStartAt().minus(meeting.getReminderMinutes(), ChronoUnit.MINUTES);
        for (MeetingParticipant mp : activeParticipants) {
            if (mp.getResponseStatus() == ParticipantResponseStatus.REJECTED
                    || mp.getResponseStatus() == ParticipantResponseStatus.REMOVED) {
                continue;
            }
            MeetingReminder rem = reminderRepository.findByMeetingIdAndUserId(meeting.getId(), mp.getUser().getId())
                    .orElseGet(() -> MeetingReminder.builder()
                            .id(UUID.randomUUID())
                            .organization(meeting.getOrganization())
                            .meeting(meeting)
                            .user(mp.getUser())
                            .build());
            rem.setRemindAt(remindAt);
            if (rem.getStatus() != MeetingReminderStatus.SENT) {
                rem.setStatus(MeetingReminderStatus.SCHEDULED);
            }
            reminderRepository.save(rem);
        }
    }

    public void recordHistory(
            Organization org, Meeting meeting, MeetingParticipant mp, User actor,
            String prevStatus, String newStatus, String reason) {
        invitationHistoryRepository.save(MeetingInvitationHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .participantId(mp != null ? mp.getId() : null)
                .targetUser(mp != null ? mp.getUser() : null)
                .actor(actor)
                .previousStatus(prevStatus)
                .newStatus(newStatus)
                .reason(trimToNull(reason))
                .build());
    }

    public void recordActivity(Organization org, Meeting meeting, User actor, String type, String description) {
        activityRepository.save(MeetingActivity.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .actor(actor)
                .activityType(type)
                .description(description)
                .build());
    }

    private MeetingDetailDto buildDetail(AccessContext ctx, Meeting meeting) {
        List<MeetingParticipant> participants = participantRepository.findActiveByMeetingId(meeting.getId());
        List<MeetingMention> mentions = mentionRepository.findByMeetingIdOrderByCreatedAtAsc(meeting.getId());
        List<MeetingAgendaItem> agendaItems = agendaItemRepository.findByMeetingIdOrderBySortOrderAscCreatedAtAsc(meeting.getId());
        List<MeetingAttachment> attachments = attachmentRepository.findByMeetingIdOrderByCreatedAtDesc(meeting.getId());
        List<MeetingRescheduleRequest> reschedules = rescheduleRepository.findByMeetingIdOrderByCreatedAtDesc(meeting.getId());
        return mapper.toMeetingDetailDto(ctx, permissionService, meeting, participants, mentions, agendaItems, attachments, reschedules);
    }

    private List<MeetingAgendaItem> saveInitialAgendaItems(
            Organization org, Meeting meeting, List<CreateAgendaItemRequestDto> reqItems, String agendaSummary) {
        List<MeetingAgendaItem> saved = new ArrayList<>();
        if (reqItems != null && !reqItems.isEmpty()) {
            int idx = 0;
            for (CreateAgendaItemRequestDto dto : reqItems) {
                if (dto == null || dto.getTitle() == null || dto.getTitle().isBlank()) continue;
                User owner = null;
                if (dto.getOwnerUserId() != null) {
                    owner = permissionService.requireActiveOrgUsers(org.getId(), List.of(dto.getOwnerUserId()))
                            .get(dto.getOwnerUserId());
                }
                saved.add(agendaItemRepository.save(MeetingAgendaItem.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .meeting(meeting)
                        .title(dto.getTitle().trim())
                        .description(trimToNull(dto.getDescription()))
                        .sortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : idx++)
                        .decisionText(trimToNull(dto.getDecisionText()))
                        .owner(owner)
                        .build()));
            }
        } else if (agendaSummary != null && !agendaSummary.isBlank()) {
            String[] lines = agendaSummary.split("\\r?\\n");
            int idx = 0;
            for (String line : lines) {
                String trimmed = line.trim().replaceFirst("^[-*•]\\s*", "");
                if (!trimmed.isBlank()) {
                    saved.add(agendaItemRepository.save(MeetingAgendaItem.builder()
                            .id(UUID.randomUUID())
                            .organization(org)
                            .meeting(meeting)
                            .title(trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed)
                            .sortOrder(idx++)
                            .build()));
                }
            }
        }
        return saved;
    }

    private RelatedEntityInfo resolveExistingRelatedInfo(AccessContext ctx, Meeting m) {
        if (m.getRelatedEntityType() == null || m.getRelatedEntityId() == null) return null;
        try {
            return resolveRelatedEntity(ctx, m.getRelatedEntityType(), m.getRelatedEntityId());
        } catch (Exception e) {
            return new RelatedEntityInfo(m.getRelatedEntityType(), m.getRelatedEntityId(), m.getRelatedEntityTitle(), null);
        }
    }

    private RelatedEntityInfo resolveRelatedEntity(AccessContext ctx, String rawType, UUID id) {
        if (rawType == null || rawType.isBlank() || id == null) {
            return null;
        }
        UUID orgId = ctx.organization().getId();
        String type = rawType.trim().toUpperCase(Locale.ROOT);
        return switch (type) {
            case "PROJECT" -> {
                Project p = projectRepository.findByIdAndOrganizationId(id, orgId)
                        .orElseThrow(() -> new BadRequestException("Selected project was not found in this organization."));
                if (!accessService.canViewProject(ctx, p)) {
                    throw new BadRequestException("You do not have access to the selected project.");
                }
                yield new RelatedEntityInfo("PROJECT", p.getId(), p.getName(), p);
            }
            case "TASK" -> {
                Task t = taskRepository.findById(id)
                        .filter(task -> Objects.equals(task.getOrganization().getId(), orgId))
                        .orElseThrow(() -> new BadRequestException("Selected task was not found in this organization."));
                if (!accessService.canViewTask(ctx, t)) {
                    throw new BadRequestException("You do not have access to the selected task.");
                }
                yield new RelatedEntityInfo("TASK", t.getId(), t.getTitle(), t.getProject());
            }
            case "TEAM" -> {
                Team tm = teamRepository.findByIdAndOrganizationId(id, orgId)
                        .orElseThrow(() -> new BadRequestException("Selected team was not found in this organization."));
                accessService.requireCanViewTeam(ctx, tm);
                yield new RelatedEntityInfo("TEAM", tm.getId(), tm.getName(), null);
            }
            case "DEPARTMENT" -> {
                Department dept = departmentRepository.findByIdAndOrganizationId(id, orgId)
                        .orElseThrow(() -> new BadRequestException("Selected department was not found in this organization."));
                accessService.requireCanViewDepartment(ctx, dept);
                yield new RelatedEntityInfo("DEPARTMENT", dept.getId(), dept.getName(), null);
            }
            default -> throw new BadRequestException("Unsupported related entity type: " + rawType);
        };
    }

    private int parseMinutes(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0].trim()) * 60 + Integer.parseInt(p[1].trim());
        } catch (Exception e) {
            return 540;
        }
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private <T> List<T> safeList(List<T> input) {
        return input == null ? Collections.emptyList() : input;
    }
}
