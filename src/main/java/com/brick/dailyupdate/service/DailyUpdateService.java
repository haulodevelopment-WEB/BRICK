package com.brick.dailyupdate.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.service.ImageStorageService;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto;
import com.brick.dailyupdate.dto.DailyUpdateResponseDto;
import com.brick.dailyupdate.dto.DailyUpdateSuggestionDto;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateMood;
import com.brick.dailyupdate.entity.DailyUpdatePolicy;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.dailyupdate.entity.DailyUpdateVersion;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.dailyupdate.repository.DailyUpdateVersionRepository;
import com.brick.dashboard.dto.DailyUpdateSummaryDto;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.KanbanColumn;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DailyUpdateService {

    private final DailyUpdateRepository dailyUpdateRepository;
    private final TaskRepository taskRepository;
    private final ActivityEventRepository activityEventRepository;
    private final OrganizationAccessService accessService;
    private final ImageStorageService imageStorageService;
    private final DailyUpdatePolicyService policyService;
    private final DailyUpdateVersionRepository versionRepository;
    private final DailyUpdateMapper mapper;

    private static final ObjectMapper SNAPSHOT_MAPPER = new ObjectMapper();

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEE, d MMM yyyy");

    @Transactional(readOnly = true)
    public DailyUpdateResponseDto getTodayUpdateForCurrentUser() {
        Organization org = resolveCurrentOrganization();
        User user = resolveCurrentUser(org);
        LocalDate today = LocalDate.now();

        Optional<DailyUpdate> updateOpt = dailyUpdateRepository
                .findOrgWideByOrganizationIdAndUserIdAndUpdateDate(org.getId(), user.getId(), today);

        if (updateOpt.isPresent()) {
            return toDto(updateOpt.get());
        }

        // Return empty text fields by default (on-demand auto-fill available via suggestions endpoint)
        return DailyUpdateResponseDto.builder()
                .userId(user.getId())
                .authorName(user.getFullName())
                .authorInitials(computeInitials(user.getFullName()))
                .updateDate(today)
                .workCompleted("")
                .workPlanned("")
                .blockers("")
                .referenceImageUrl(null)
                .referenceImageName(null)
                .status(DailyUpdateStatus.DRAFT)
                .moodTag(DailyUpdateMood.ON_TRACK)
                .formattedDate(today.format(DATE_FMT))
                .submitted(false)
                .build();
    }

    @Transactional
    public DailyUpdateResponseDto saveOrPublishDailyUpdate(DailyUpdateRequestDto request) {
        if (request.getWorkCompleted() == null || request.getWorkCompleted().trim().isEmpty()) {
            throw new BadRequestException("Completed work description cannot be blank");
        }
        String safeReferenceImageUrl = validateSafeReferenceUrl(request.getReferenceImageUrl());

        Organization org = resolveCurrentOrganization();
        User user = resolveCurrentUser(org);
        LocalDate today = LocalDate.now();
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, null);

        Optional<DailyUpdate> existingOpt = dailyUpdateRepository
                .findByOrganizationIdAndUserIdAndUpdateDate(org.getId(), user.getId(), today);
        if (existingOpt.isPresent() && existingOpt.get().isPersonalCheckin()) {
            throw new ConflictException("A private personal check-in already exists for today. Submit a project daily update instead.");
        }

        DailyUpdate update;
        boolean isNew = existingOpt.isEmpty();
        boolean wasAlreadySubmitted = !isNew && mapper.isSubmittedStatus(existingOpt.get().getStatus());
        DailyUpdateStatus targetStatus = request.getStatus() != null ? request.getStatus() : DailyUpdateStatus.SUBMITTED;

        if (!isNew && wasAlreadySubmitted && !policy.isAllowEditAfterSubmit()) {
            throw new ForbiddenException("Submitted daily updates cannot be edited under organization policy");
        }

        String workPlanned = request.getWorkPlanned() != null ? request.getWorkPlanned().trim() : "";
        if (targetStatus == DailyUpdateStatus.SUBMITTED && policy.isRequireTomorrowPlan() && workPlanned.isEmpty()) {
            throw new BadRequestException("Tomorrow's plan is required by organization daily update policy");
        }
        Instant now = Instant.now();
        boolean isLate = targetStatus == DailyUpdateStatus.SUBMITTED
                && policyService.isSubmissionLate(policy, today, now, ZoneId.systemDefault());

        if (isNew) {
            update = DailyUpdate.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .user(user)
                    .updateDate(today)
                    .workCompleted(request.getWorkCompleted().trim())
                    .workPlanned(request.getWorkPlanned() != null ? request.getWorkPlanned().trim() : "")
                    .blockers(request.getBlockers() != null ? request.getBlockers().trim() : "")
                    .referenceImageUrl(safeReferenceImageUrl)
                    .referenceImageName(request.getReferenceImageName())
                    .status(targetStatus)
                    .moodTag(request.getMoodTag() != null ? request.getMoodTag() : DailyUpdateMood.ON_TRACK)
                    .submittedAt(targetStatus == DailyUpdateStatus.SUBMITTED ? now : null)
                    .isLate(isLate)
                    .build();
        } else {
            update = existingOpt.get();
            update.setWorkCompleted(request.getWorkCompleted().trim());
            update.setWorkPlanned(workPlanned);
            update.setBlockers(request.getBlockers() != null ? request.getBlockers().trim() : "");
            update.setReferenceImageUrl(safeReferenceImageUrl);
            update.setReferenceImageName(request.getReferenceImageName());
            update.setStatus(targetStatus);
            if (targetStatus == DailyUpdateStatus.SUBMITTED && update.getSubmittedAt() == null) {
                update.setSubmittedAt(now);
            }
            update.setLate(isLate || update.isLate());
            if (request.getMoodTag() != null) {
                update.setMoodTag(request.getMoodTag());
            }
        }

        DailyUpdate saved = dailyUpdateRepository.save(update);
        int nextVersion = versionRepository.findByDailyUpdateIdOrderByVersionNumberDesc(saved.getId()).size() + 1;
        versionRepository.save(DailyUpdateVersion.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .dailyUpdate(saved)
                .createdBy(user)
                .versionNumber(nextVersion)
                .statusAtVersion(saved.getStatus().name())
                .isLate(saved.isLate())
                .snapshotJson(buildVersionSnapshotJson(saved))
                .changeSummary(isNew ? "Created organization daily update" : "Updated organization daily update")
                .build());

        // Emit ActivityEvent once when first submitted
        if (saved.getStatus() == DailyUpdateStatus.SUBMITTED && !wasAlreadySubmitted) {
            recordDailyUpdateActivityEvent(org, user, saved, today);
        }

        return toDto(saved);
    }

    private String validateSafeReferenceUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (trimmed.contains("..") || trimmed.contains("\\")) {
            throw new BadRequestException("Invalid reference image URL path");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("/uploads/") || lower.startsWith("https://")) {
            return trimmed;
        }
        throw new BadRequestException("Reference image URL must start with https:// or /uploads/");
    }

    @Transactional(readOnly = true)
    public DailyUpdateSuggestionDto getSuggestionsForToday() {
        Organization org = resolveCurrentOrganization();
        User user = resolveCurrentUser(org);
        LocalDate today = LocalDate.now();
        ZoneId zone = ZoneId.systemDefault();

        List<Task> userTasks = taskRepository.findByOrganizationIdAndAssigneeId(org.getId(), user.getId(), PageRequest.of(0, 50));

        // Accomplishments: Tasks completed today
        List<String> completedAccomplishments = userTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED)
                .filter(t -> {
                    Instant ts = t.getCompletedAt() != null ? t.getCompletedAt() : t.getUpdatedAt();
                    return ts != null && ts.atZone(zone).toLocalDate().isEqual(today);
                })
                .map(t -> "Completed task: " + t.getTitle())
                .limit(5)
                .collect(Collectors.toList());

        // Priorities: Open tasks in NOW or NEXT columns (exclude COMPLETED and CANCELLED)
        List<String> plannedPriorities = userTasks.stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .filter(t -> t.getKanbanColumn() == KanbanColumn.NOW || t.getKanbanColumn() == KanbanColumn.NEXT)
                .map(t -> "Focus on: " + t.getTitle())
                .limit(5)
                .collect(Collectors.toList());

        String defaultCompletedText = completedAccomplishments.stream()
                .map(s -> "• " + s)
                .collect(Collectors.joining("\n"));

        String defaultPlannedText = plannedPriorities.stream()
                .map(s -> "• " + s)
                .collect(Collectors.joining("\n"));

        return DailyUpdateSuggestionDto.builder()
                .completedAccomplishments(completedAccomplishments)
                .plannedPriorities(plannedPriorities)
                .defaultCompletedText(defaultCompletedText)
                .defaultPlannedText(defaultPlannedText)
                .build();
    }

    @Transactional(readOnly = true)
    public List<DailyUpdateResponseDto> getTeamUpdatesForDate(LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        LocalDate targetDate = (date != null) ? date : LocalDate.now();

        return dailyUpdateRepository.findByOrganizationIdAndUpdateDateOrderByCreatedAtDesc(org.getId(), targetDate)
                .stream()
                .filter(du -> du.getStatus() == DailyUpdateStatus.SUBMITTED)
                .filter(du -> du.getProject() == null || accessService.canViewProject(ctx, du.getProject()))
                .filter(du -> du.getUser() == null
                        || Objects.equals(du.getUser().getId(), ctx.user().getId())
                        || accessService.canViewUserInHierarchy(ctx, du.getUser()))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DailyUpdateSummaryDto getDailyUpdateSummary(Organization org, User user, LocalDate date) {
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, null);
        boolean workingDay = policyService.isWorkingDay(policy, date);
        boolean onLeave = policyService.isUserOnLeave(org, user, date);

        List<DailyUpdate> todayUpdates = dailyUpdateRepository.findAllByOrganizationIdAndUserIdAndUpdateDate(
                org.getId(), user.getId(), date);

        if (todayUpdates.isEmpty()) {
            String statusLabel = onLeave ? "ON_LEAVE" : (!workingDay ? "NON_WORKING" : "NOT_STARTED");
            String summaryText = onLeave
                    ? "On approved leave today — update optional"
                    : (!workingDay ? "Non-working day" : "Today's check-in pending");
            return DailyUpdateSummaryDto.builder()
                    .submitted(false)
                    .status(statusLabel)
                    .summaryText(summaryText)
                    .onLeaveToday(onLeave)
                    .workingDayToday(workingDay)
                    .build();
        }

        int needsClarification = (int) todayUpdates.stream()
                .filter(d -> d.getStatus() == DailyUpdateStatus.NEEDS_CLARIFICATION)
                .count();
        int draftCount = (int) todayUpdates.stream()
                .filter(d -> d.getStatus() == DailyUpdateStatus.DRAFT || d.getStatus() == DailyUpdateStatus.PENDING_SUBMISSION)
                .count();

        DailyUpdate primary = todayUpdates.stream()
                .filter(d -> d.getStatus() == DailyUpdateStatus.NEEDS_CLARIFICATION)
                .findFirst()
                .orElseGet(() -> todayUpdates.stream()
                        .filter(d -> mapper.isSubmittedStatus(d.getStatus()))
                        .findFirst()
                        .orElse(todayUpdates.get(0)));

        boolean isSubmitted = mapper.isSubmittedStatus(primary.getStatus()) && needsClarification == 0;
        String timeStr = primary.getUpdatedAt() != null
                ? primary.getUpdatedAt().atZone(ZoneId.systemDefault()).format(TIME_FMT)
                : primary.getCreatedAt().atZone(ZoneId.systemDefault()).format(TIME_FMT);

        String summaryText;
        if (needsClarification > 0) {
            summaryText = "Clarification requested — review & resubmit";
        } else if (isSubmitted) {
            summaryText = "Shared today at " + timeStr;
        } else {
            summaryText = "Draft saved at " + timeStr;
        }

        return DailyUpdateSummaryDto.builder()
                .submitted(isSubmitted)
                .id(primary.getId())
                .status(primary.getStatus().name())
                .timeLabel(timeStr)
                .moodTag(primary.getMoodTag() != null ? primary.getMoodTag().name() : "ON_TRACK")
                .summaryText(summaryText)
                .activeProjectId(primary.getProject() != null ? primary.getProject().getId() : null)
                .activeProjectName(primary.getProject() != null ? primary.getProject().getName() : null)
                .draftCount(draftCount)
                .needsClarificationCount(needsClarification)
                .onLeaveToday(onLeave)
                .workingDayToday(workingDay)
                .build();
    }

    private void recordDailyUpdateActivityEvent(Organization org, User user, DailyUpdate update, LocalDate today) {
        String moodLabel = formatMoodLabel(update.getMoodTag());
        String target = "Daily Standup — " + today.format(DATE_FMT);

        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .actor(user)
                .eventType(ActivityEventType.DAILY_UPDATE_POSTED)
                .entityType("DAILY_UPDATE")
                .entityId(update.getId())
                .title("published daily update")
                .actionText("published daily update")
                .targetTitle(target)
                .subMeta("Workspace / Standup (" + moodLabel + ")")
                .infoText(truncateText(update.getWorkCompleted(), 200))
                .badgeType("UPDATE")
                .dotColor("green")
                .categoryKey("DAILY_UPDATE")
                .eventTimestamp(Instant.now())
                .build();

        activityEventRepository.save(event);
        log.info("Logged daily update activity event for user {} on {}", user.getEmail(), today);
    }

    private DailyUpdateResponseDto toDto(DailyUpdate update) {
        String formattedDate = update.getUpdateDate() != null ? update.getUpdateDate().format(DATE_FMT) : LocalDate.now().format(DATE_FMT);
        Instant now = Instant.now();
        Instant updated = update.getUpdatedAt() != null ? update.getUpdatedAt() : (update.getCreatedAt() != null ? update.getCreatedAt() : now);
        String timeStr = updated.atZone(ZoneId.systemDefault()).format(TIME_FMT);

        User author = update.getUser();
        String authorName = author != null ? author.getFullName() : "Team Member";

        return DailyUpdateResponseDto.builder()
                .id(update.getId())
                .userId(author != null ? author.getId() : null)
                .authorName(authorName)
                .authorInitials(computeInitials(authorName))
                .updateDate(update.getUpdateDate())
                .workCompleted(update.getWorkCompleted())
                .workPlanned(update.getWorkPlanned())
                .blockers(update.getBlockers())
                .referenceImageUrl(update.getReferenceImageUrl())
                .referenceImageName(update.getReferenceImageName())
                .status(update.getStatus())
                .moodTag(update.getMoodTag())
                .createdAt(update.getCreatedAt())
                .updatedAt(update.getUpdatedAt())
                .formattedTime(timeStr)
                .formattedDate(formattedDate)
                .submitted(update.getStatus() == DailyUpdateStatus.SUBMITTED)
                .build();
    }

    public Map<String, String> storeReferenceImage(MultipartFile file) {
        accessService.requireAuthenticatedContext();
        return imageStorageService.storeImage(file, "daily-updates", 10L * 1024L * 1024L);
    }

    private Organization resolveCurrentOrganization() {
        return accessService.requireAuthenticatedContext().organization();
    }

    private User resolveCurrentUser(Organization org) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return ctx.user();
    }

    private String computeInitials(String name) {
        if (name == null || name.isBlank()) return "BR";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    private String formatMoodLabel(DailyUpdateMood mood) {
        if (mood == null) return "On Track";
        switch (mood) {
            case BLOCKED: return "Blocked";
            case NEEDS_REVIEW: return "In Review";
            case HIGH_VELOCITY: return "High Velocity";
            case ON_TRACK:
            default:
                return "On Track";
        }
    }

    private String truncateText(String text, int maxLen) {
        if (text == null) return null;
        if (text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }

    private String buildVersionSnapshotJson(DailyUpdate saved) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("status", saved.getStatus().name());
        snapshot.put("workCompleted", saved.getWorkCompleted());
        snapshot.put("workPlanned", saved.getWorkPlanned());
        snapshot.put("blockers", saved.getBlockers());
        snapshot.put("isLate", saved.isLate());
        try {
            return SNAPSHOT_MAPPER.writeValueAsString(snapshot);
        } catch (Exception ex) {
            return "{\"status\":\"" + saved.getStatus().name() + "\"}";
        }
    }
}
