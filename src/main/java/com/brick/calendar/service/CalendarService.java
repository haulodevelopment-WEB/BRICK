package com.brick.calendar.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.calendar.dto.*;
import com.brick.calendar.entity.*;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.repository.*;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CalendarService {

    private final CalendarEventRepository calendarEventRepository;
    private final CalendarCommitmentRepository calendarCommitmentRepository;
    private final CalendarNeedsSchedulingRepository calendarNeedsSchedulingRepository;
    private final CalendarSourceRepository calendarSourceRepository;
    private final CalendarTeamAvailabilityRepository calendarTeamAvailabilityRepository;
    private final ProjectRepository projectRepository;
    private final OrganizationAccessService accessService;
    private final ActivityEventRepository activityEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final CalendarEventMapper eventMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional(readOnly = true)
    public CalendarPageDataDto getCalendarPageData() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();

        List<CalendarEvent> events = calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(org.getId())
                .stream()
                .filter(e -> accessService.canViewCalendarEvent(ctx, e))
                .toList();
        List<CalendarEventDto> eventDtos = events.stream().map(this::toDto).collect(Collectors.toList());

        Set<String> visibleProjectNames = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .map(p -> p.getName() != null ? p.getName().trim().toLowerCase(Locale.ROOT) : "")
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());

        List<CalendarCommitment> commitments = calendarCommitmentRepository.findByOrganizationIdOrderByDisplayOrderAsc(org.getId())
                .stream()
                .filter(c -> c.getTargetEvent() == null || accessService.canViewCalendarEvent(ctx, c.getTargetEvent()))
                .toList();
        List<UpcomingCommitmentDto> commitmentDtos = commitments.stream().map(c -> UpcomingCommitmentDto.builder()
                .id(c.getId().toString())
                .dayText(c.getDayText())
                .title(c.getTitle())
                .sub(c.getSubtitle() != null ? c.getSubtitle() : "")
                .theme(c.getTheme())
                .icon(c.getIcon())
                .targetEventId(c.getTargetEvent() != null ? c.getTargetEvent().getId().toString() : "")
                .build()).collect(Collectors.toList());

        boolean isOrgWideViewer = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
        List<CalendarNeedsScheduling> schedulingList = calendarNeedsSchedulingRepository.findByOrganizationIdAndIsResolvedFalse(org.getId())
                .stream()
                .filter(s -> isOrgWideViewer || s.getProject() == null || s.getProject().isBlank()
                        || visibleProjectNames.contains(s.getProject().trim().toLowerCase(Locale.ROOT)))
                .toList();
        List<NeedsSchedulingDto> schedulingDtos = schedulingList.stream().map(s -> NeedsSchedulingDto.builder()
                .id(s.getId().toString())
                .title(s.getTitle())
                .desc(s.getDescription())
                .project(s.getProject())
                .actionLabel(s.getActionLabel())
                .build()).collect(Collectors.toList());

        List<CalendarSource> sources = calendarSourceRepository.findByOrganizationId(org.getId());
        List<ConnectedCalendarDto> sourceDtos = sources.stream().map(src -> ConnectedCalendarDto.builder()
                .id(src.getId().toString())
                .code(src.getCode())
                .name(src.getName())
                .accountEmail(src.getAccountEmail())
                .colorDot(src.getColorDot())
                .active(src.getIsActive())
                .isDefault(src.getIsDefault())
                .build()).collect(Collectors.toList());

        List<CalendarTeamAvailability> teamList = calendarTeamAvailabilityRepository.findByOrganizationIdOrderByDisplayOrderAsc(org.getId())
                .stream()
                .filter(t -> isOrgWideViewer
                        || (t.getUser() != null && accessService.canViewUserInHierarchy(ctx, t.getUser())))
                .toList();
        List<TeamMemberAvailabilityDto> teamDtos = teamList.stream().map(t -> TeamMemberAvailabilityDto.builder()
                .id(t.getId().toString())
                .initials(t.getMemberInitials())
                .name(t.getMemberName())
                .role(t.getMemberRole())
                .theme(t.getAvatarTheme())
                .status(t.getAvailabilityStatus())
                .build()).collect(Collectors.toList());

        // Resolve next commitment card (prefer Thu 11:00 Design review or first meeting)
        CalendarEvent nextEvt = events.stream()
                .filter(e -> "meeting".equalsIgnoreCase(e.getCategory()) || "review".equalsIgnoreCase(e.getCategory()))
                .findFirst()
                .orElse(events.isEmpty() ? null : events.get(0));

        NextCommitmentDto nextDto = null;
        if (nextEvt != null) {
            nextDto = NextCommitmentDto.builder()
                    .title(nextEvt.getTitle())
                    .project(nextEvt.getProject() != null ? nextEvt.getProject() : "Workspace")
                    .timeText(String.format("Today · %s – %s", nextEvt.getStartTime(), nextEvt.getEndTime()))
                    .targetEventId(nextEvt.getId().toString())
                    .meetingUrl(nextEvt.getMeetingUrl() != null ? nextEvt.getMeetingUrl() : "")
                    .build();
        }

        return CalendarPageDataDto.builder()
                .events(eventDtos)
                .upcomingCommitments(commitmentDtos)
                .nextCommitment(nextDto)
                .needsScheduling(schedulingDtos)
                .calendars(sourceDtos)
                .teamAvailability(teamDtos)
                .build();
    }

    @Transactional(readOnly = true)
    public List<CalendarEventDto> getCalendarEvents(String startDateStr, String endDateStr) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();

        List<CalendarEvent> events;
        if (startDateStr != null && !startDateStr.isBlank() && endDateStr != null && !endDateStr.isBlank()) {
            LocalDate start = LocalDate.parse(startDateStr.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
            LocalDate end = LocalDate.parse(endDateStr.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
            events = calendarEventRepository.findByOrganizationIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(
                    org.getId(), start, end);
        } else {
            events = calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(org.getId());
        }

        return events.stream()
                .filter(e -> accessService.canViewCalendarEvent(ctx, e))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public CalendarEventDto createEvent(CreateCalendarEventRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();
        if (!accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_CALENDAR, OrganizationAccessService.ACTION_CREATE)) {
            throw new ForbiddenException("You do not have permission to create calendar events");
        }

        LocalDate eventDate = request.getDate() != null && !request.getDate().isBlank()
                ? LocalDate.parse(request.getDate().trim(), DateTimeFormatter.ISO_LOCAL_DATE)
                : LocalDate.now();

        String startTime = request.getStartTime() != null && !request.getStartTime().isBlank()
                ? request.getStartTime().trim()
                : "09:00";
        String endTime = request.getEndTime() != null && !request.getEndTime().isBlank()
                ? request.getEndTime().trim()
                : "10:00";

        int startMin = parseMinutes(startTime);
        int endMin = parseMinutes(endTime);
        if (endMin <= startMin) {
            endMin = Math.min(24 * 60 - 1, startMin + 60);
            endTime = formatMinutes(endMin);
        }

        int dayOfWeek = (eventDate.getDayOfWeek().getValue() - 1 + 7) % 7; // 0 = Monday, 6 = Sunday

        String attendeesJoined = request.getAttendees() != null
                ? String.join(", ", request.getAttendees())
                : "";

        CalendarEvent event = CalendarEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(user)
                .title(request.getTitle() != null ? request.getTitle().trim() : "Untitled Event")
                .description(request.getDesc())
                .eventDate(eventDate)
                .startTime(startTime)
                .endTime(endTime)
                .startMinutes(startMin)
                .endMinutes(endMin)
                .dayOfWeek(dayOfWeek)
                .project(request.getProject())
                .subtitle(request.getSub())
                .category(request.getCategory() != null ? request.getCategory() : "meeting")
                .colorTheme(request.getColorTheme() != null ? request.getColorTheme() : "lavender")
                .calendarSource(request.getCalendar() != null ? request.getCalendar() : "brick")
                .icon(request.getIcon() != null ? request.getIcon() : "calendar")
                .location(request.getLocation())
                .meetingUrl(request.getLocation())
                .attendees(attendeesJoined)
                .organizerName(user.getFullName())
                .organizerRole("Organizer")
                .rsvpStatus("Accepted")
                .agendaText(null)
                .notesText(request.getDesc())
                .notesTimestamp(null)
                .decisionTitle(null)
                .decisionStatus(null)
                .build();

        CalendarEvent saved = calendarEventRepository.save(event);

        ActivityEvent activity = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .actor(user)
                .eventType(ActivityEventType.CALENDAR_EVENT_CREATED)
                .entityType("CALENDAR_EVENT")
                .entityId(saved.getId())
                .title("scheduled an event")
                .description(String.format("'%s' on %s (%s - %s)", saved.getTitle(), saved.getEventDate(), saved.getStartTime(), saved.getEndTime()))
                .build();
        activityEventRepository.save(activity);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(org.getId(), classifySyncEntityType(saved), saved.getId(), false));

        return toDto(saved);
    }

    @Transactional
    public CalendarEventDto updateEvent(String eventIdStr, UpdateCalendarEventRequestDto request) {
        UUID eventId;
        try {
            eventId = UUID.fromString(eventIdStr);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();

        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, org.getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found in this organization: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);

        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            event.setTitle(request.getTitle().trim());
        }
        if (request.getDate() != null && !request.getDate().isBlank()) {
            LocalDate d = LocalDate.parse(request.getDate().trim(), DateTimeFormatter.ISO_LOCAL_DATE);
            event.setEventDate(d);
            event.setDayOfWeek((d.getDayOfWeek().getValue() - 1 + 7) % 7);
        }
        if (request.getStartTime() != null && !request.getStartTime().isBlank()) {
            event.setStartTime(request.getStartTime().trim());
            event.setStartMinutes(parseMinutes(event.getStartTime()));
        }
        if (request.getEndTime() != null && !request.getEndTime().isBlank()) {
            event.setEndTime(request.getEndTime().trim());
            event.setEndMinutes(parseMinutes(event.getEndTime()));
        }
        if (event.getEndMinutes() <= event.getStartMinutes()) {
            int clampedEnd = Math.min(24 * 60 - 1, event.getStartMinutes() + 60);
            event.setEndMinutes(clampedEnd);
            event.setEndTime(formatMinutes(clampedEnd));
        }
        if (request.getProject() != null) {
            event.setProject(request.getProject());
        }
        if (request.getSub() != null) {
            event.setSubtitle(request.getSub());
        }
        if (request.getCategory() != null) {
            event.setCategory(request.getCategory());
        }
        if (request.getColorTheme() != null) {
            event.setColorTheme(request.getColorTheme());
        }
        if (request.getCalendar() != null) {
            event.setCalendarSource(request.getCalendar());
        }
        if (request.getIcon() != null) {
            event.setIcon(request.getIcon());
        }
        if (request.getLocation() != null) {
            event.setLocation(request.getLocation());
            event.setMeetingUrl(request.getLocation());
        }
        if (request.getDesc() != null) {
            event.setDescription(request.getDesc());
            event.setNotesText(request.getDesc());
        }
        if (request.getAttendees() != null) {
            event.setAttendees(String.join(", ", request.getAttendees()));
        }

        CalendarEvent updated = calendarEventRepository.save(event);

        ActivityEvent activity = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .actor(user)
                .eventType(ActivityEventType.CALENDAR_EVENT_UPDATED)
                .entityType("CALENDAR_EVENT")
                .entityId(updated.getId())
                .title("updated an event")
                .description(String.format("Updated '%s'", updated.getTitle()))
                .build();
        activityEventRepository.save(activity);

        if (user != null) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(user.getId()),
                    user.getId(), user.getFullName(),
                    "CALENDAR_EVENT_CHANGED", "CALENDAR", "UPDATES", "CALENDAR", "NORMAL",
                    "Calendar event updated: " + updated.getTitle(),
                    updated.getEventDate() != null ? updated.getEventDate().toString() : "Schedule updated",
                    null, updated.getDescription(), null, null,
                    "CALENDAR_EVENT", updated.getId(), updated.getId(),
                    null, null, updated.getEventDate() != null ? updated.getEventDate().toString() : null,
                    "View Calendar", "/pages/calendar/calendar-page/calendar.html", false, null, null
            ));
        }
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(org.getId(), classifySyncEntityType(updated), updated.getId(), false));

        return toDto(updated);
    }

    @Transactional(readOnly = true)
    public CalendarEventDto getEventById(String eventIdStr) {
        UUID eventId;
        try {
            eventId = UUID.fromString(eventIdStr);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, org.getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found: " + eventId));
        if (!accessService.canViewCalendarEvent(ctx, event)) {
            throw new ForbiddenException("You do not have access to this calendar event");
        }
        return toDto(event);
    }

    @Transactional
    public void updateMeetingNotes(String eventIdStr, String notes) {
        UUID eventId;
        try { eventId = UUID.fromString(eventIdStr); } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, ctx.organization().getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);
        event.setNotesText(notes);
        event.setNotesTimestamp("Saved just now");
        calendarEventRepository.save(event);
    }

    @Transactional
    public void updateMeetingAgenda(String eventIdStr, String agenda) {
        UUID eventId;
        try { eventId = UUID.fromString(eventIdStr); } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, ctx.organization().getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);
        event.setAgendaText(agenda);
        calendarEventRepository.save(event);
    }

    @Transactional
    public void updateMeetingDecision(String eventIdStr, String title, String status) {
        UUID eventId;
        try { eventId = UUID.fromString(eventIdStr); } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, ctx.organization().getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);
        if (title != null && !title.isBlank()) event.setDecisionTitle(title);
        if (status != null && !status.isBlank()) event.setDecisionStatus(status);
        calendarEventRepository.save(event);
    }

    @Transactional
    public void updateMeetingFollowups(String eventIdStr, String followupsJson) {
        UUID eventId;
        try { eventId = UUID.fromString(eventIdStr); } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, ctx.organization().getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);
        event.setFollowupsJson(followupsJson);
        calendarEventRepository.save(event);
    }

    @Transactional
    public void deleteEvent(String eventIdStr) {
        UUID eventId;
        try {
            eventId = UUID.fromString(eventIdStr);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid event UUID: " + eventIdStr);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();

        CalendarEvent event = calendarEventRepository.findByIdAndOrganizationId(eventId, org.getId())
                .orElseThrow(() -> new BadRequestException("Calendar event not found in this organization: " + eventId));
        accessService.requireCanEditCalendarEvent(ctx, event);
        SyncEntityType classified = classifySyncEntityType(event);

        calendarEventRepository.delete(event);

        ActivityEvent activity = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .actor(user)
                .eventType(ActivityEventType.CALENDAR_EVENT_DELETED)
                .entityType("CALENDAR_EVENT")
                .entityId(eventId)
                .title("deleted an event")
                .description(String.format("Deleted '%s'", event.getTitle()))
                .build();
        activityEventRepository.save(activity);

        if (user != null) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(user.getId()),
                    user.getId(), user.getFullName(),
                    "CALENDAR_EVENT_CANCELLED", "CALENDAR", "UPDATES", "CALENDAR", "NORMAL",
                    "Calendar event cancelled: " + event.getTitle(),
                    event.getEventDate() != null ? event.getEventDate().toString() : "Cancelled",
                    null, event.getDescription(), null, null,
                    "CALENDAR_EVENT", eventId, eventId,
                    null, null, null, "View Calendar", "/pages/calendar/calendar-page/calendar.html", false, null, null
            ));
        }
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(org.getId(), classified, eventId, true));
    }

    public CalendarEventDto toDto(CalendarEvent e) {
        List<String> attendeeList = new ArrayList<>();
        if (e.getAttendees() != null && !e.getAttendees().isBlank()) {
            for (String a : e.getAttendees().split(",")) {
                if (!a.trim().isEmpty()) {
                    attendeeList.add(a.trim());
                }
            }
        }

        // Agenda items directly from agendaText column
        List<String> agendaItems = new ArrayList<>();
        if (e.getAgendaText() != null && !e.getAgendaText().isBlank()) {
            for (String item : e.getAgendaText().split("\n")) {
                if (!item.trim().isEmpty()) agendaItems.add(item.trim());
            }
        }
        // Preserve real agenda items without fabricating sample bullets

        // Attendees list structured directly from attendeesJson column or generated from attendeeList
        List<Object> attendeesStructured = new ArrayList<>();
        if (e.getAttendeesJson() != null && !e.getAttendeesJson().isBlank()) {
            try {
                attendeesStructured = objectMapper.readValue(e.getAttendeesJson(), new TypeReference<List<Object>>() {});
            } catch (Exception ex) {
                log.warn("Failed to parse attendeesJson: {}", ex.getMessage());
            }
        }
        if (attendeesStructured.isEmpty() && !attendeeList.isEmpty()) {
            for (String att : attendeeList) {
                String initials = Arrays.stream(att.split(" "))
                        .map(n -> n.length() > 0 ? n.substring(0, 1) : "")
                        .collect(Collectors.joining())
                        .toUpperCase();
                if (initials.length() > 2) initials = initials.substring(0, 2);
                attendeesStructured.add(Map.of(
                        "name", att,
                        "initials", initials,
                        "theme", "avatar-" + initials.toLowerCase(),
                        "status", "Accepted"
                ));
            }
        }

        // Followups structured directly from followupsJson column
        List<Object> followups = new ArrayList<>();
        if (e.getFollowupsJson() != null && !e.getFollowupsJson().isBlank()) {
            try {
                followups = objectMapper.readValue(e.getFollowupsJson(), new TypeReference<List<Object>>() {});
            } catch (Exception ex) {
                log.warn("Failed to parse followupsJson: {}", ex.getMessage());
            }
        }

        Map<String, String> organizer = new HashMap<>();
        if (e.getOrganizerName() != null && !e.getOrganizerName().isBlank()) {
            organizer.put("name", e.getOrganizerName());
            organizer.put("role", e.getOrganizerRole() != null ? e.getOrganizerRole() : "Lead Designer");
        }

        Map<String, String> decision = new HashMap<>();
        if (e.getDecisionTitle() != null && !e.getDecisionTitle().isBlank()) {
            decision.put("title", e.getDecisionTitle());
            decision.put("status", e.getDecisionStatus() != null ? e.getDecisionStatus() : "");
        }

        String breadcrumb = String.format("%s / EVENT %s",
                e.getProject() != null && !e.getProject().isBlank() ? e.getProject().toUpperCase() : "WORKSPACE",
                e.getId().toString().substring(0, 4).toUpperCase());

        String googleCalUrl = null;
        if (!e.isExternalEvent() && eventMapper != null) {
            googleCalUrl = eventMapper.buildGoogleCalendarWebUrl(
                    eventMapper.mapCalendarEvent(
                            e,
                            SyncEntityType.MEETING,
                            java.time.ZoneId.systemDefault().getId(),
                            false));
        }

        return CalendarEventDto.builder()
                .id(e.getId().toString())
                .title(e.getTitle())
                .date(e.getEventDate().toString())
                .dayOfWeek(e.getDayOfWeek())
                .startTime(e.getStartTime())
                .endTime(e.getEndTime())
                .startMinutes(e.getStartMinutes())
                .endMinutes(e.getEndMinutes())
                .project(e.getProject() != null ? e.getProject() : "")
                .sub(e.getSubtitle() != null ? e.getSubtitle() : "")
                .category(e.getCategory())
                .colorTheme(e.getColorTheme())
                .calendar(e.getCalendarSource())
                .icon(e.getIcon())
                .location(e.getLocation() != null ? e.getLocation() : "")
                .attendees(attendeeList)
                .desc(e.getDescription() != null ? e.getDescription() : "")
                .breadcrumb(breadcrumb)
                .agenda(agendaItems)
                .notes(e.getNotesText() != null ? e.getNotesText() : e.getDescription())
                .notesTimestamp(e.getNotesTimestamp())
                .decision(decision)
                .followups(followups)
                .attendeesList(attendeesStructured)
                .organizer(organizer)
                .meetingUrl(e.getMeetingUrl())
                .rsvp(e.getRsvpStatus() != null ? e.getRsvpStatus() : "Accepted")
                .externalEvent(e.isExternalEvent())
                .externalProvider(e.getExternalProvider())
                .externalEventId(e.getExternalEventId())
                .allDay(e.isAllDay())
                .googleCalendarUrl(googleCalUrl)
                .meetingId(e.getMeetingId() != null ? e.getMeetingId().toString() : null)
                .build();
    }


    private int parseMinutes(String timeStr) {
        try {
            String[] parts = timeStr.split(":");
            return Integer.parseInt(parts[0].trim()) * 60 + Integer.parseInt(parts[1].trim());
        } catch (Exception ex) {
            return 9 * 60;
        }
    }

    private SyncEntityType classifySyncEntityType(CalendarEvent event) {
        String cat = event != null && event.getCategory() != null ? event.getCategory().toLowerCase(Locale.ROOT) : "meeting";
        if (cat.contains("personal")) return SyncEntityType.PERSONAL_EVENT;
        if (cat.contains("team")) return SyncEntityType.TEAM_EVENT;
        if (cat.contains("department")) return SyncEntityType.DEPARTMENT_EVENT;
        return SyncEntityType.MEETING;
    }

    private String formatMinutes(int minutes) {
        int clamped = Math.max(0, Math.min(24 * 60 - 1, minutes));
        return String.format("%02d:%02d", clamped / 60, clamped % 60);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberAvailabilityDto> getTeamAvailability() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        boolean isOrgWideViewer = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
        return calendarTeamAvailabilityRepository.findByOrganizationIdOrderByDisplayOrderAsc(org.getId())
                .stream()
                .filter(t -> isOrgWideViewer
                        || (t.getUser() != null && accessService.canViewUserInHierarchy(ctx, t.getUser())))
                .map(t -> TeamMemberAvailabilityDto.builder()
                        .id(t.getId().toString())
                        .initials(t.getMemberInitials())
                        .name(t.getMemberName())
                        .role(t.getMemberRole())
                        .theme(t.getAvatarTheme())
                        .status(t.getAvailabilityStatus())
                        .build())
                .collect(Collectors.toList());
    }
}
