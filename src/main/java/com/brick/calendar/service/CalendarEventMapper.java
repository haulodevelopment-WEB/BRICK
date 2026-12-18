package com.brick.calendar.service;

import com.brick.attendance.entity.AttendanceRecord;
import com.brick.calendar.config.GoogleCalendarProperties;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleAttendee;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleEventPayload;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleEventResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.task.entity.Task;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CalendarEventMapper {

    private final GoogleCalendarProperties properties;
    private static final ObjectMapper JSON = new ObjectMapper();

    public GoogleEventPayload mapProject(Project project, String timeZone, boolean minimalDescriptions) {
        LocalDate date = project.getDueDate() != null ? project.getDueDate() : project.getStartDate();
        if (date == null) return null;

        boolean isDeadline = project.getDueDate() != null;
        String summary = isDeadline
                ? project.getName() + " – Project Deadline"
                : project.getName() + " – Project Start";
        String link = buildUrl("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId());

        StringBuilder desc = new StringBuilder();
        desc.append("Project: ").append(project.getName()).append("\n");
        if (project.getProjectCode() != null && !project.getProjectCode().isBlank()) {
            desc.append("Project ID: ").append(project.getProjectCode()).append("\n");
        }
        if (!minimalDescriptions) {
            if (project.getOwner() != null) {
                desc.append("Project Owner: ").append(project.getOwner().getFullName()).append("\n");
            }
            if (project.getTeamName() != null && !project.getTeamName().isBlank()) {
                desc.append("Team: ").append(project.getTeamName()).append("\n");
            }
            if (project.getStatus() != null) {
                desc.append("Status: ").append(project.getStatus().name()).append("\n");
            }
        }
        desc.append("BRICK: ").append(link);

        return new GoogleEventPayload(
                summary,
                desc.toString(),
                null,
                true,
                date.toString(),
                date.plusDays(1).toString(),
                null,
                null,
                timeZone,
                "Open Project in BRICK",
                link,
                brickProps(SyncEntityType.PROJECT, project.getId().toString())
        );
    }

    public GoogleEventPayload mapTask(Task task, String timeZone, boolean minimalDescriptions) {
        LocalDate date = task.getDueDate() != null ? task.getDueDate() : task.getStartDate();
        if (date == null) return null;

        String summary = task.getTitle();
        String link = buildUrl("/pages/tasks/tasks.html?taskId=" + task.getId());

        StringBuilder desc = new StringBuilder();
        if (task.getProject() != null) {
            desc.append("Project: ").append(task.getProject().getName()).append("\n");
        }
        if (task.getTaskCode() != null && !task.getTaskCode().isBlank()) {
            desc.append("Task ID: ").append(task.getTaskCode()).append("\n");
        }
        if (!minimalDescriptions) {
            if (task.getAssignee() != null) {
                desc.append("Assigned to: ").append(task.getAssignee().getFullName()).append("\n");
            }
            if (task.getPriority() != null) {
                desc.append("Priority: ").append(task.getPriority().name()).append("\n");
            }
            if (task.getStatus() != null) {
                desc.append("Status: ").append(task.getStatus().name()).append("\n");
            }
        }
        desc.append("BRICK: ").append(link);

        return new GoogleEventPayload(
                summary,
                desc.toString(),
                null,
                true,
                date.toString(),
                date.plusDays(1).toString(),
                null,
                null,
                timeZone,
                "Open Task in BRICK",
                link,
                brickProps(SyncEntityType.TASK, task.getId().toString())
        );
    }

    public GoogleEventPayload mapMilestone(ProjectMilestone milestone, String timeZone, boolean minimalDescriptions) {
        LocalDate date = milestone.getDueDate();
        if (date == null) return null;

        String projectName = milestone.getProject() != null ? milestone.getProject().getName() : "Project";
        String summary = projectName + " – " + milestone.getName();
        String link = milestone.getProject() != null
                ? buildUrl("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + milestone.getProject().getId())
                : buildUrl("/pages/projects/projects.html");

        StringBuilder desc = new StringBuilder();
        desc.append("Milestone: ").append(milestone.getName()).append("\n");
        desc.append("Project: ").append(projectName).append("\n");
        if (!minimalDescriptions && milestone.getStatus() != null) {
            desc.append("Status: ").append(milestone.getStatus().name()).append("\n");
        }
        desc.append("BRICK: ").append(link);

        return new GoogleEventPayload(
                summary,
                desc.toString(),
                null,
                true,
                date.toString(),
                date.plusDays(1).toString(),
                null,
                null,
                timeZone,
                "Open Milestone in BRICK",
                link,
                brickProps(SyncEntityType.MILESTONE, milestone.getId().toString())
        );
    }

    public GoogleEventPayload mapCalendarEvent(CalendarEvent event, SyncEntityType entityType, String timeZone, boolean minimalDescriptions) {
        if (event.getEventDate() == null) return null;
        String link = event.getMeetingId() != null
                ? buildUrl("/pages/calendar/meetings/meeting-details.html?meetingId=" + event.getMeetingId())
                : buildUrl("/pages/calendar/meeting-detail/meeting-detail.html?eventId=" + event.getId());
        List<GoogleAttendee> attendees = extractGoogleAttendees(event);

        StringBuilder desc = new StringBuilder();
        if (!minimalDescriptions) {
            if (event.getOrganizerName() != null && !event.getOrganizerName().isBlank()) {
                desc.append("Organizer: ").append(event.getOrganizerName()).append("\n");
            }
            if (event.getProject() != null && !event.getProject().isBlank()) {
                desc.append("Project: ").append(event.getProject()).append("\n");
            }
            if (event.getAgendaText() != null && !event.getAgendaText().isBlank()) {
                desc.append("Agenda: ").append(event.getAgendaText()).append("\n");
            } else if (event.getDescription() != null && !event.getDescription().isBlank()) {
                desc.append(event.getDescription()).append("\n");
            }
        }
        desc.append("BRICK: ").append(link);

        if (event.isAllDay()) {
            return new GoogleEventPayload(
                    event.getTitle(),
                    desc.toString(),
                    event.getLocation(),
                    true,
                    event.getEventDate().toString(),
                    event.getEventDate().plusDays(1).toString(),
                    null,
                    null,
                    timeZone,
                    "Open Meeting in BRICK",
                    link,
                    brickProps(entityType, event.getId().toString()),
                    attendees
            );
        }

        ZoneId zone = parseZoneId(timeZone);
        LocalTime start = parseLocalTime(event.getStartTime(), LocalTime.of(9, 0));
        LocalTime end = parseLocalTime(event.getEndTime(), start.plusHours(1));
        ZonedDateTime startZdt = ZonedDateTime.of(event.getEventDate(), start, zone);
        ZonedDateTime endZdt;
        if (end.isAfter(start)) {
            endZdt = ZonedDateTime.of(event.getEventDate(), end, zone);
        } else if (end.equals(start)) {
            endZdt = startZdt.plusHours(1);
        } else {
            endZdt = ZonedDateTime.of(event.getEventDate().plusDays(1), end, zone);
        }

        String location = (event.getLocation() != null && !event.getLocation().isBlank())
                ? event.getLocation()
                : event.getMeetingUrl();

        return new GoogleEventPayload(
                event.getTitle(),
                desc.toString(),
                location,
                false,
                null,
                null,
                startZdt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                endZdt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                zone.getId(),
                "Open Meeting in BRICK",
                link,
                brickProps(entityType, event.getId().toString()),
                attendees
        );
    }

    public GoogleEventPayload mapLeave(AttendanceRecord record, String timeZone) {
        if (record.getAttendanceDate() == null) return null;
        String dateStr = record.getAttendanceDate().toString();
        String endStr = record.getAttendanceDate().plusDays(1).toString();
        String link = buildUrl("/pages/calendar/calendar-page/calendar.html");
        return new GoogleEventPayload(
                "Out of Office · Approved Leave",
                "Scheduled approved leave in BRICK.\nBRICK: " + link,
                null,
                true,
                dateStr,
                endStr,
                null,
                null,
                timeZone,
                "Open BRICK Calendar",
                link,
                brickProps(SyncEntityType.LEAVE, record.getId().toString())
        );
    }

    public String computePayloadHash(GoogleEventPayload p) {
        if (p == null) return "";
        String attendeesDigest = (p.attendees() == null || p.attendees().isEmpty())
                ? ""
                : p.attendees().stream()
                    .map(a -> nullSafe(a.email()) + ":" + nullSafe(a.responseStatus()) + ":" + a.optional())
                    .reduce((a, b) -> a + "," + b)
                    .orElse("");
        String raw = String.join("|",
                nullSafe(p.summary()),
                nullSafe(p.description()),
                nullSafe(p.location()),
                String.valueOf(p.allDay()),
                nullSafe(p.startDate()),
                nullSafe(p.endDate()),
                nullSafe(p.startDateTime()),
                nullSafe(p.endDateTime()),
                nullSafe(p.timeZone()),
                attendeesDigest
        );
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return String.valueOf(raw.hashCode());
        }
    }

    public void applyGoogleEventToLocal(GoogleEventResponse ext, CalendarEvent target, String calendarId, String zoneStr) {
        target.setTitle(ext.summary() != null && !ext.summary().isBlank() ? ext.summary() : "Google Calendar Event");
        target.setDescription(ext.description());
        target.setLocation(ext.location());
        target.setMeetingUrl(ext.htmlLink());
        target.setCalendarSource("google");
        target.setCategory("external");
        target.setColorTheme("blue");
        target.setIcon("calendar");
        target.setProject("Google Calendar");
        target.setSubtitle("External event");
        target.setExternalProvider("GOOGLE");
        target.setExternalCalendarId(calendarId);
        target.setExternalEventId(ext.id());
        target.setExternalEtag(ext.etag());
        target.setExternalEvent(true);
        target.setAllDay(ext.allDay());

        ZoneId zone = parseZoneId(zoneStr);
        if (ext.allDay() && ext.startDate() != null && !ext.startDate().isBlank()) {
            LocalDate d = LocalDate.parse(ext.startDate().trim());
            target.setEventDate(d);
            target.setDayOfWeek((d.getDayOfWeek().getValue() - 1 + 7) % 7);
            target.setStartTime("08:00");
            target.setEndTime("09:00");
            target.setStartMinutes(480);
            target.setEndMinutes(540);
        } else if (ext.startDateTime() != null && !ext.startDateTime().isBlank()) {
            ZonedDateTime startZdt = parseZonedDateTime(ext.startDateTime(), zone);
            ZonedDateTime endZdt = ext.endDateTime() != null && !ext.endDateTime().isBlank()
                    ? parseZonedDateTime(ext.endDateTime(), zone)
                    : startZdt.plusHours(1);
            LocalDate d = startZdt.toLocalDate();
            int startMins = startZdt.getHour() * 60 + startZdt.getMinute();
            boolean multiOrOvernight = !endZdt.toLocalDate().equals(d) && endZdt.isAfter(startZdt);
            int endMins = multiOrOvernight
                    ? 24 * 60 - 1
                    : Math.max(startMins + 30, endZdt.getHour() * 60 + endZdt.getMinute());
            String endTimeStr = multiOrOvernight
                    ? "23:59"
                    : String.format("%02d:%02d", endZdt.getHour(), endZdt.getMinute());
            target.setEventDate(d);
            target.setDayOfWeek((d.getDayOfWeek().getValue() - 1 + 7) % 7);
            target.setStartTime(String.format("%02d:%02d", startZdt.getHour(), startZdt.getMinute()));
            target.setEndTime(endTimeStr);
            target.setStartMinutes(startMins);
            target.setEndMinutes(endMins);
        } else {
            LocalDate today = LocalDate.now();
            target.setEventDate(today);
            target.setDayOfWeek((today.getDayOfWeek().getValue() - 1 + 7) % 7);
            target.setStartTime("09:00");
            target.setEndTime("10:00");
            target.setStartMinutes(540);
            target.setEndMinutes(600);
        }
    }

    /**
     * Builds a pre-filled Google Calendar web creation URL (no OAuth setup required).
     */
    public String buildGoogleCalendarWebUrl(GoogleEventPayload payload) {
        if (payload == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder("https://calendar.google.com/calendar/render?action=TEMPLATE");
        if (payload.summary() != null && !payload.summary().isBlank()) {
            sb.append("&text=").append(urlEncode(payload.summary()));
        }

        ZoneId zone = parseZoneId(payload.timeZone());
        if (payload.allDay() && payload.startDate() != null && !payload.startDate().isBlank()) {
            LocalDate start = LocalDate.parse(payload.startDate().trim());
            LocalDate end = (payload.endDate() != null && !payload.endDate().isBlank())
                    ? LocalDate.parse(payload.endDate().trim())
                    : start.plusDays(1);
            sb.append("&dates=")
                    .append(start.format(DateTimeFormatter.BASIC_ISO_DATE))
                    .append("/")
                    .append(end.format(DateTimeFormatter.BASIC_ISO_DATE));
        } else if (payload.startDateTime() != null && !payload.startDateTime().isBlank()) {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
            ZonedDateTime startZdt = parseZonedDateTime(payload.startDateTime(), zone);
            ZonedDateTime endZdt = (payload.endDateTime() != null && !payload.endDateTime().isBlank())
                    ? parseZonedDateTime(payload.endDateTime(), zone)
                    : startZdt.plusHours(1);
            if (!endZdt.isAfter(startZdt)) {
                endZdt = startZdt.plusHours(1);
            }
            sb.append("&dates=")
                    .append(startZdt.format(fmt))
                    .append("/")
                    .append(endZdt.format(fmt))
                    .append("&ctz=").append(urlEncode(zone.getId()));
        }

        if (payload.description() != null && !payload.description().isBlank()) {
            String details = payload.description();
            if (details.length() > 1400) {
                details = details.substring(0, 1397) + "...";
            }
            sb.append("&details=").append(urlEncode(details));
        }
        if (payload.location() != null && !payload.location().isBlank()) {
            sb.append("&location=").append(urlEncode(payload.location()));
        }
        return sb.toString();
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private Map<String, String> brickProps(SyncEntityType type, String entityId) {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("brickManaged", "true");
        props.put("brickEntityType", type.name());
        props.put("brickEntityId", entityId);
        return props;
    }

    private String buildUrl(String path) {
        String base = properties.getAppBaseUrl() != null ? properties.getAppBaseUrl().replaceAll("/+$", "") : "http://localhost:8080";
        return base + path;
    }

    private ZoneId parseZoneId(String zoneStr) {
        try {
            return (zoneStr != null && !zoneStr.isBlank()) ? ZoneId.of(zoneStr.trim()) : ZoneId.of("UTC");
        } catch (Exception e) {
            return ZoneId.of("UTC");
        }
    }

    private LocalTime parseLocalTime(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return LocalTime.parse(raw.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private ZonedDateTime parseZonedDateTime(String raw, ZoneId zone) {
        try {
            return OffsetDateTime.parse(raw.trim()).atZoneSameInstant(zone);
        } catch (Exception e) {
            LocalDateTime ldt = LocalDateTime.parse(raw.trim().substring(0, Math.min(19, raw.trim().length())));
            return ldt.atZone(zone);
        }
    }

    private List<GoogleAttendee> extractGoogleAttendees(CalendarEvent event) {
        String raw = event.getAttendeesJson();
        if (raw == null || raw.isBlank()) {
            return java.util.Collections.emptyList();
        }
        try {
            java.util.List<Map<String, Object>> parsed = JSON.readValue(raw, new TypeReference<>() {});
            java.util.List<GoogleAttendee> out = new java.util.ArrayList<>();
            for (Map<String, Object> item : parsed) {
                Object emailObj = item.get("email");
                if (emailObj == null || emailObj.toString().isBlank()) continue;
                String role = item.get("role") != null ? item.get("role").toString() : "REQUIRED";
                String status = item.get("status") != null ? item.get("status").toString().toUpperCase(java.util.Locale.ROOT) : "PENDING";
                String gStatus = switch (status) {
                    case "ACCEPTED" -> "accepted";
                    case "REJECTED" -> "declined";
                    case "TENTATIVE" -> "tentative";
                    default -> "needsAction";
                };
                out.add(new GoogleAttendee(
                        emailObj.toString(),
                        item.get("name") != null ? item.get("name").toString() : null,
                        "OPTIONAL".equalsIgnoreCase(role),
                        gStatus
                ));
            }
            return out;
        } catch (Exception e) {
            return java.util.Collections.emptyList();
        }
    }

    private String nullSafe(String s) {
        return s != null ? s : "";
    }
}
