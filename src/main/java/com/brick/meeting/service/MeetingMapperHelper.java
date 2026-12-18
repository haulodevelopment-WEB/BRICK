package com.brick.meeting.service;

import com.brick.calendar.config.GoogleCalendarProperties;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.meeting.dto.*;
import com.brick.meeting.entity.*;
import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.enums.ParticipantRole;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
@RequiredArgsConstructor
public class MeetingMapperHelper {

    private static final DateTimeFormatter GCAL_TS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final EmployeeRepository employeeRepository;
    private final GoogleCalendarProperties googleCalendarProperties;

    public Map<UUID, Employee> loadEmployeeMapByUserId(UUID orgId) {
        Map<UUID, Employee> map = new HashMap<>();
        for (Employee emp : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (emp.getUser() != null) {
                map.put(emp.getUser().getId(), emp);
            }
        }
        return map;
    }

    public String computeInitials(String name) {
        if (name == null || name.isBlank()) {
            return "BR";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    public String toJson(Object value) {
        if (value == null) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "[]";
        }
    }

    public List<MentionTokenDto> parseMentions(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<MentionTokenDto>>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public MeetingParticipantDto toParticipantDto(MeetingParticipant mp, Map<UUID, Employee> empMap) {
        User u = mp.getUser();
        Employee emp = empMap.get(u.getId());
        String fullName = emp != null && emp.getFullName() != null ? emp.getFullName() : u.getFullName();
        String initials = emp != null && emp.getInitials() != null ? emp.getInitials() : computeInitials(fullName);
        return MeetingParticipantDto.builder()
                .id(mp.getId())
                .userId(u.getId())
                .fullName(fullName)
                .email(u.getEmail())
                .initials(initials)
                .avatarUrl(emp != null ? emp.getAvatarUrl() : null)
                .jobTitle(emp != null ? emp.getJobTitle() : null)
                .departmentName(emp != null ? emp.getDepartmentName() : null)
                .participantRole(mp.getParticipantRole().name())
                .responseStatus(mp.getResponseStatus().name())
                .responseMessage(mp.getResponseMessage())
                .invitedAt(mp.getInvitedAt())
                .respondedAt(mp.getRespondedAt())
                .build();
    }

    public MeetingResponseSummaryDto toResponseSummary(List<MeetingParticipant> activeParticipants, Map<UUID, Employee> empMap) {
        int totalInvited = 0;
        int accepted = 0;
        int rejected = 0;
        int pending = 0;
        int tentative = 0;
        int reschedule = 0;

        List<MeetingParticipantDto> dtos = new ArrayList<>();
        for (MeetingParticipant mp : activeParticipants) {
            dtos.add(toParticipantDto(mp, empMap));
            if (mp.getParticipantRole() != ParticipantRole.ORGANIZER) {
                totalInvited++;
                switch (mp.getResponseStatus()) {
                    case ACCEPTED -> accepted++;
                    case REJECTED -> rejected++;
                    case PENDING -> pending++;
                    case TENTATIVE -> tentative++;
                    case RESCHEDULE_REQUESTED -> reschedule++;
                    default -> {}
                }
            }
        }
        return MeetingResponseSummaryDto.builder()
                .totalInvited(totalInvited)
                .acceptedCount(accepted)
                .rejectedCount(rejected)
                .pendingCount(pending)
                .tentativeCount(tentative)
                .rescheduleRequestedCount(reschedule)
                .participants(dtos)
                .build();
    }

    public MeetingAgendaItemDto toAgendaDto(MeetingAgendaItem item) {
        return MeetingAgendaItemDto.builder()
                .id(item.getId())
                .title(item.getTitle())
                .description(item.getDescription())
                .sortOrder(item.getSortOrder())
                .completed(item.isCompleted())
                .decisionText(item.getDecisionText())
                .linkedTaskId(item.getLinkedTask() != null ? item.getLinkedTask().getId() : null)
                .linkedTaskCode(item.getLinkedTask() != null ? item.getLinkedTask().getTaskCode() : null)
                .ownerUserId(item.getOwner() != null ? item.getOwner().getId() : null)
                .ownerName(item.getOwner() != null ? item.getOwner().getFullName() : null)
                .build();
    }

    public MeetingAttachmentDto toAttachmentDto(MeetingAttachment att) {
        return MeetingAttachmentDto.builder()
                .id(att.getId())
                .originalFileName(att.getOriginalFileName())
                .contentType(att.getContentType())
                .fileSize(att.getFileSize())
                .visibility(att.getVisibility().name())
                .commentId(att.getCommentId())
                .uploadedByUserId(att.getUploadedBy().getId())
                .uploadedByName(att.getUploadedBy().getFullName())
                .createdAt(att.getCreatedAt())
                .downloadUrl("/api/meetings/" + att.getMeeting().getId() + "/attachments/" + att.getId() + "/download")
                .build();
    }

    public MeetingRescheduleRequestDto toRescheduleDto(MeetingRescheduleRequest rr) {
        String name = rr.getRequestedBy().getFullName();
        return MeetingRescheduleRequestDto.builder()
                .id(rr.getId())
                .meetingId(rr.getMeeting().getId())
                .requestedByUserId(rr.getRequestedBy().getId())
                .requestedByName(name)
                .requestedByInitials(computeInitials(name))
                .proposedDate(rr.getProposedDate())
                .proposedStartTime(rr.getProposedStartTime())
                .proposedEndTime(rr.getProposedEndTime())
                .proposedTimezone(rr.getProposedTimezone())
                .reason(rr.getReason())
                .status(rr.getStatus().name())
                .reviewedByName(rr.getReviewedBy() != null ? rr.getReviewedBy().getFullName() : null)
                .reviewedAt(rr.getReviewedAt())
                .reviewNote(rr.getReviewNote())
                .createdAt(rr.getCreatedAt())
                .build();
    }

    public MeetingActivityDto toActivityDto(MeetingActivity a) {
        String actorName = a.getActor() != null ? a.getActor().getFullName() : "System";
        return MeetingActivityDto.builder()
                .id(a.getId())
                .activityType(a.getActivityType())
                .description(a.getDescription())
                .actorUserId(a.getActor() != null ? a.getActor().getId() : null)
                .actorName(actorName)
                .actorInitials(computeInitials(actorName))
                .createdAt(a.getCreatedAt())
                .build();
    }

    public MeetingInvitationHistoryDto toInvitationHistoryDto(MeetingInvitationHistory h) {
        return MeetingInvitationHistoryDto.builder()
                .id(h.getId())
                .targetUserId(h.getTargetUser() != null ? h.getTargetUser().getId() : null)
                .targetUserName(h.getTargetUser() != null ? h.getTargetUser().getFullName() : null)
                .actorUserId(h.getActor().getId())
                .actorName(h.getActor().getFullName())
                .previousStatus(h.getPreviousStatus())
                .newStatus(h.getNewStatus())
                .reason(h.getReason())
                .createdAt(h.getCreatedAt())
                .build();
    }

    public MentionTokenDto toMentionTokenDto(MeetingMention m, Map<UUID, Employee> empMap) {
        User u = m.getMentionedUser();
        Employee emp = empMap.get(u.getId());
        String fullName = emp != null ? emp.getFullName() : (m.getDisplayName() != null ? m.getDisplayName() : u.getFullName());
        return MentionTokenDto.builder()
                .userId(u.getId())
                .fullName(fullName)
                .initials(emp != null ? emp.getInitials() : computeInitials(fullName))
                .avatarUrl(emp != null ? emp.getAvatarUrl() : null)
                .email(u.getEmail())
                .build();
    }

    public String buildMeetingGoogleWebUrl(Meeting m) {
        try {
            ZonedDateTime startUtc = m.getStartAt().atZone(ZoneId.of("UTC"));
            ZonedDateTime endUtc = m.getEndAt().atZone(ZoneId.of("UTC"));
            String dates = GCAL_TS.format(startUtc) + "/" + GCAL_TS.format(endUtc);
            String baseUrl = googleCalendarProperties != null && googleCalendarProperties.getAppBaseUrl() != null
                    ? googleCalendarProperties.getAppBaseUrl().replaceAll("/+$", "")
                    : "http://localhost:8080";
            String link = baseUrl + "/pages/calendar/meetings/meeting-details.html?meetingId=" + m.getId();
            StringBuilder desc = new StringBuilder();
            if (m.getDescription() != null && !m.getDescription().isBlank()) {
                desc.append(m.getDescription()).append("\n\n");
            }
            desc.append("Open in BRICK: ").append(link);

            String loc = (m.getLocation() != null && !m.getLocation().isBlank()) ? m.getLocation()
                    : (m.getMeetingUrl() != null ? m.getMeetingUrl() : "");
            return "https://calendar.google.com/calendar/render?action=TEMPLATE"
                    + "&text=" + URLEncoder.encode(m.getTitle(), StandardCharsets.UTF_8)
                    + "&dates=" + URLEncoder.encode(dates, StandardCharsets.UTF_8)
                    + "&details=" + URLEncoder.encode(desc.toString(), StandardCharsets.UTF_8)
                    + "&location=" + URLEncoder.encode(loc, StandardCharsets.UTF_8)
                    + "&ctz=" + URLEncoder.encode(m.getTimezone(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public MeetingDetailDto toMeetingDetailDto(
            AccessContext ctx,
            MeetingPermissionService permissionService,
            Meeting meeting,
            List<MeetingParticipant> activeParticipants,
            List<MeetingMention> mentions,
            List<MeetingAgendaItem> agendaItems,
            List<MeetingAttachment> allAttachments,
            List<MeetingRescheduleRequest> reschedules) {
        Map<UUID, Employee> empMap = loadEmployeeMapByUserId(meeting.getOrganization().getId());
        MeetingResponseSummaryDto summary = toResponseSummary(activeParticipants, empMap);

        MeetingParticipantDto organizerDto = activeParticipants.stream()
                .filter(p -> p.getParticipantRole() == ParticipantRole.ORGANIZER)
                .findFirst()
                .map(p -> toParticipantDto(p, empMap))
                .orElseGet(() -> {
                    User orgUser = meeting.getOrganizer();
                    Employee emp = empMap.get(orgUser.getId());
                    String name = emp != null ? emp.getFullName() : orgUser.getFullName();
                    return MeetingParticipantDto.builder()
                            .userId(orgUser.getId())
                            .fullName(name)
                            .email(orgUser.getEmail())
                            .initials(emp != null ? emp.getInitials() : computeInitials(name))
                            .avatarUrl(emp != null ? emp.getAvatarUrl() : null)
                            .participantRole(ParticipantRole.ORGANIZER.name())
                            .responseStatus(ParticipantResponseStatus.ACCEPTED.name())
                            .build();
                });

        UUID currentUserId = ctx.user().getId();
        MeetingParticipant myPart = activeParticipants.stream()
                .filter(p -> Objects.equals(p.getUser().getId(), currentUserId))
                .findFirst()
                .orElse(null);

        List<MeetingAttachmentDto> visibleAttachments = allAttachments.stream()
                .filter(att -> permissionService.canViewAttachment(ctx, meeting, att))
                .map(this::toAttachmentDto)
                .toList();

        return MeetingDetailDto.builder()
                .id(meeting.getId())
                .calendarEventId(meeting.getCalendarEventId())
                .title(meeting.getTitle())
                .description(meeting.getDescription())
                .descriptionMentions(parseMentions(meeting.getDescriptionMentionsJson()))
                .agendaSummary(meeting.getAgendaSummary())
                .agendaMentions(parseMentions(meeting.getAgendaMentionsJson()))
                .meetingType(meeting.getMeetingType())
                .organizer(organizerDto)
                .startAt(meeting.getStartAt())
                .endAt(meeting.getEndAt())
                .meetingDate(meeting.getMeetingDate())
                .startTime(meeting.getStartTime())
                .endTime(meeting.getEndTime())
                .timezone(meeting.getTimezone())
                .location(meeting.getLocation())
                .meetingUrl(meeting.getMeetingUrl())
                .status(meeting.getStatus().name())
                .relatedEntityType(meeting.getRelatedEntityType())
                .relatedEntityId(meeting.getRelatedEntityId())
                .relatedEntityTitle(meeting.getRelatedEntityTitle())
                .requireAttendeeResponse(meeting.isRequireAttendeeResponse())
                .allowPublicComments(meeting.isAllowPublicComments())
                .allowPrivateComments(meeting.isAllowPrivateComments())
                .reminderMinutes(meeting.getReminderMinutes())
                .personal(meeting.isPersonal())
                .decisionSummary(meeting.getDecisionSummary())
                .myParticipantStatus(myPart != null ? myPart.getResponseStatus().name() : null)
                .myParticipantRole(myPart != null ? myPart.getParticipantRole().name() : null)
                .canEdit(permissionService.canEditMeeting(ctx, meeting))
                .canManageParticipants(permissionService.canManageParticipants(ctx, meeting))
                .canCommentPublic(permissionService.canCommentPublic(ctx, meeting))
                .canCommentPrivate(permissionService.canCommentPrivate(ctx, meeting))
                .participants(summary.getParticipants())
                .responseSummary(summary)
                .mentions(mentions.stream().map(m -> toMentionTokenDto(m, empMap)).toList())
                .agendaItems(agendaItems.stream().map(this::toAgendaDto).toList())
                .attachments(visibleAttachments)
                .rescheduleRequests(reschedules.stream().map(this::toRescheduleDto).toList())
                .googleCalendarUrl(buildMeetingGoogleWebUrl(meeting))
                .createdAt(meeting.getCreatedAt())
                .updatedAt(meeting.getUpdatedAt())
                .cancelledAt(meeting.getCancelledAt())
                .build();
    }
}
