package com.brick.personaloverview.service;

import com.brick.checklist.entity.ChecklistRun;
import com.brick.checklist.repository.ChecklistRunRepository;
import com.brick.checklist.service.ChecklistService;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.dashboard.service.DashboardService;
import com.brick.personaloverview.dto.WeeklyReviewDtos.*;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.entity.ProjectHealthHistory;
import com.brick.project.health.repository.ProjectHealthHistoryRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class WeeklyReviewService {

    private static final Pattern ISO_WEEK_PATTERN = Pattern.compile("^(\\d{4})-W(0[1-9]|[1-4]\\d|5[0-3])$");

    private final OrganizationAccessService accessService;
    private final UserTimezoneResolver timezoneResolver;
    private final UserPreferenceRepository userPreferenceRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectHealthHistoryRepository healthHistoryRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final ChecklistRunRepository checklistRunRepository;
    private final ChecklistService checklistService;

    private volatile Clock clock = Clock.systemUTC();

    public void setClock(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    @Transactional
    public WeeklyReviewResponse getWeeklyReview(String weekParam) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        ZoneId zone = timezoneResolver.resolveZoneId(userId, orgId);
        LocalDate today = Instant.now(this.clock).atZone(zone).toLocalDate();

        LocalDate weekStart = parseIsoWeekMonday(weekParam, today);
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate nextWeekStart = weekStart.plusDays(7);
        LocalDate nextWeekEnd = weekStart.plusDays(13);
        String isoWeek = DashboardService.formatIsoWeek(weekStart);

        Instant startInstant = weekStart.atStartOfDay(zone).toInstant();
        Instant endInstant = nextWeekStart.atStartOfDay(zone).toInstant();

        List<Task> allTasks = taskRepository.findByOrganizationId(orgId).stream()
                .filter(t -> isOwnedOrAssigned(t, userId))
                .toList();

        List<TaskItem> completedTasks = allTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getCompletedAt() != null)
                .filter(t -> !t.getCompletedAt().isBefore(startInstant) && t.getCompletedAt().isBefore(endInstant))
                .sorted(Comparator.comparing(Task::getCompletedAt).reversed())
                .map(this::toTaskItem)
                .toList();

        List<TaskItem> carriedOver = allTasks.stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .sorted(Comparator.comparing((Task t) -> t.getDueDate() != null ? t.getDueDate() : LocalDate.MAX))
                .map(this::toTaskItem)
                .toList();

        List<TimeEntry> timeEntries = timeEntryRepository.findByUserInDateRange(orgId, userId, weekStart, weekEnd);
        int totalLoggedMinutes = 0;
        List<ProjectTimeSummary> hoursPerProject = groupTimeByProject(timeEntries);
        for (ProjectTimeSummary s : hoursPerProject) {
            totalLoggedMinutes += s.getMinutes();
        }

        List<Project> projects = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();

        List<HealthChangeItem> healthChanges = new ArrayList<>();
        for (Project p : projects) {
            List<ProjectHealthHistory> hist = healthHistoryRepository.findTop50ByProjectIdOrderByCalculatedAtDesc(p.getId());
            for (ProjectHealthHistory h : hist) {
                if (h.getCalculatedAt() == null) continue;
                if (!h.getCalculatedAt().isBefore(startInstant) && h.getCalculatedAt().isBefore(endInstant)) {
                    if (h.getPreviousStatus() != null && !Objects.equals(h.getPreviousStatus(), h.getNewStatus())) {
                        healthChanges.add(HealthChangeItem.builder()
                                .projectId(p.getId())
                                .projectName(p.getName())
                                .previousStatus(h.getPreviousStatus())
                                .newStatus(h.getNewStatus())
                                .previousScore(h.getPreviousScore())
                                .newScore(h.getNewScore())
                                .reason(h.getReason())
                                .build());
                    }
                }
            }
        }

        // Reset every active recurring checklist for this user BEFORE reading checklist_runs
        checklistService.resetDueRecurringChecklistsForUser(orgId, userId, today);

        // Uses checklist_runs.run_date (the period that was closed)
        ChecklistCompletionSummary checklistSummary = summarizeChecklists(orgId, userId, weekStart, weekEnd);

        List<DeadlineItem> nextWeekDeadlines = collectDeadlines(orgId, allTasks, projects, nextWeekStart, nextWeekEnd);

        UserPreference pref = userPreferenceRepository.findByUserId(userId).orElse(null);
        boolean dismissed = pref != null && isoWeek.equals(pref.getWeeklyReviewDismissedWeek());

        return WeeklyReviewResponse.builder()
                .isoWeek(isoWeek)
                .weekStart(weekStart)
                .weekEnd(weekEnd)
                .nextWeekStart(nextWeekStart)
                .nextWeekEnd(nextWeekEnd)
                .timezone(zone.getId())
                .dismissed(dismissed)
                .completedTasksCount(completedTasks.size())
                .totalLoggedMinutes(totalLoggedMinutes)
                .completedTasks(completedTasks)
                .hoursPerProject(hoursPerProject)
                .healthChanges(healthChanges)
                .carriedOverTasks(carriedOver)
                .checklistCompletion(checklistSummary)
                .nextWeekDeadlines(nextWeekDeadlines)
                .build();
    }

    @Transactional
    public Map<String, Object> dismissWeeklyReview(String weekParam) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        ZoneId zone = timezoneResolver.resolveZoneId(userId, orgId);
        LocalDate today = Instant.now(this.clock).atZone(zone).toLocalDate();
        LocalDate weekStart = parseIsoWeekMonday(weekParam, today);
        String isoWeek = DashboardService.formatIsoWeek(weekStart);

        UserPreference pref = userPreferenceRepository.findByUserId(userId)
                .orElseGet(() -> UserPreference.builder()
                        .id(UUID.randomUUID())
                        .user(ctx.user())
                        .timezone(zone.getId())
                        .build());
        pref.setWeeklyReviewDismissedWeek(isoWeek);
        userPreferenceRepository.save(pref);
        return Map.of("dismissed", true, "isoWeek", isoWeek);
    }

    @Transactional(readOnly = true)
    public PersonalStatsResponse getPersonalStats(String period) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        ZoneId zone = timezoneResolver.resolveZoneId(userId, orgId);
        LocalDate today = Instant.now(this.clock).atZone(zone).toLocalDate();

        String normalized = "30d".equalsIgnoreCase(period) ? "30d" : "week";
        LocalDate fromDate = "30d".equals(normalized)
                ? today.minusDays(29)
                : today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate toDate = today;

        Instant fromInstant = fromDate.atStartOfDay(zone).toInstant();
        Instant toInstantExclusive = toDate.plusDays(1).atStartOfDay(zone).toInstant();

        List<Task> allTasks = taskRepository.findByOrganizationId(orgId).stream()
                .filter(t -> isOwnedOrAssigned(t, userId))
                .toList();

        int tasksCompleted = (int) allTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getCompletedAt() != null)
                .filter(t -> !t.getCompletedAt().isBefore(fromInstant) && t.getCompletedAt().isBefore(toInstantExclusive))
                .count();
        int tasksInReview = (int) allTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.IN_REVIEW)
                .count();

        List<TimeEntry> timeEntries = timeEntryRepository.findByUserInDateRange(orgId, userId, fromDate, toDate);
        List<ProjectTimeSummary> timePerProject = groupTimeByProject(timeEntries);
        int totalMinutes = timePerProject.stream().mapToInt(ProjectTimeSummary::getMinutes).sum();

        List<Project> projects = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<ProjectHealthItem> atRisk = projects.stream()
                .filter(p -> p.getStatus() != ProjectStatus.COMPLETED && p.getStatus() != ProjectStatus.CANCELLED)
                .filter(p -> "AT_RISK".equalsIgnoreCase(p.getHealth()) || "CRITICAL".equalsIgnoreCase(p.getHealth()))
                .map(p -> ProjectHealthItem.builder()
                        .projectId(p.getId())
                        .projectName(p.getName())
                        .health(p.getHealth())
                        .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                        .dueDate(p.getDueDate())
                        .build())
                .toList();

        ChecklistCompletionSummary checklistSummary = summarizeChecklists(orgId, userId, fromDate, toDate);
        List<DeadlineItem> upcoming = collectDeadlines(orgId, allTasks, projects, today, today.plusDays(14));

        return PersonalStatsResponse.builder()
                .period(normalized)
                .fromDate(fromDate)
                .toDate(toDate)
                .timezone(zone.getId())
                .tasksCompleted(tasksCompleted)
                .tasksInReview(tasksInReview)
                .totalLoggedMinutes(totalMinutes)
                .timePerProject(timePerProject)
                .projectsAtRisk(atRisk)
                .checklistCompletion(checklistSummary)
                .upcomingDeadlines(upcoming)
                .build();
    }

    public static LocalDate parseIsoWeekMonday(String weekParam, LocalDate fallbackToday) {
        if (weekParam == null || weekParam.isBlank()) {
            return fallbackToday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }
        String trimmed = weekParam.trim().toUpperCase(Locale.ROOT);
        Matcher m = ISO_WEEK_PATTERN.matcher(trimmed);
        if (!m.matches()) {
            throw new FieldValidationException("week", "Week must be in ISO format YYYY-Www (e.g. 2026-W52)");
        }
        int weekBasedYear = Integer.parseInt(m.group(1));
        int weekNum = Integer.parseInt(m.group(2));
        LocalDate monday = LocalDate.of(weekBasedYear, 1, 4)
                .with(IsoFields.WEEK_BASED_YEAR, weekBasedYear)
                .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, weekNum)
                .with(DayOfWeek.MONDAY);
        // Validate that weekNum exists in weekBasedYear (reject W53 on 52-week years)
        if (monday.get(IsoFields.WEEK_BASED_YEAR) != weekBasedYear
                || monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) != weekNum) {
            throw new FieldValidationException("week", "Invalid ISO week number: " + trimmed);
        }
        return monday;
    }

    private ChecklistCompletionSummary summarizeChecklists(UUID orgId, UUID userId, LocalDate fromDate, LocalDate toDate) {
        List<ChecklistRun> runs = checklistRunRepository.findByOrgOwnerAndDateRange(orgId, userId, fromDate, toDate);
        int totalItems = 0;
        int completedItems = 0;
        for (ChecklistRun r : runs) {
            totalItems += r.getTotalItems();
            completedItems += r.getCompletedItems();
        }
        int pct = totalItems == 0 ? 0 : (int) Math.round((completedItems * 100.0) / totalItems);
        return ChecklistCompletionSummary.builder()
                .runsCount(runs.size())
                .totalItems(totalItems)
                .completedItems(completedItems)
                .completionPercent(pct)
                .build();
    }

    private List<ProjectTimeSummary> groupTimeByProject(List<TimeEntry> entries) {
        Map<String, ProjectTimeSummary> map = new LinkedHashMap<>();
        for (TimeEntry te : entries) {
            UUID pid = te.getProject() != null ? te.getProject().getId() : null;
            String name = te.getProject() != null ? te.getProject().getName() : "No project";
            String key = pid != null ? pid.toString() : "__NONE__";
            int mins = te.getDurationMinutes() != null ? te.getDurationMinutes() : 0;
            map.compute(key, (k, existing) -> existing == null
                    ? ProjectTimeSummary.builder().projectId(pid).projectName(name).minutes(mins).build()
                    : ProjectTimeSummary.builder().projectId(pid).projectName(name).minutes(existing.getMinutes() + mins).build());
        }
        return map.values().stream()
                .sorted(Comparator.comparing((ProjectTimeSummary s) -> s.getProjectId() == null)
                        .thenComparing(Comparator.comparingInt(ProjectTimeSummary::getMinutes).reversed()))
                .toList();
    }

    private List<DeadlineItem> collectDeadlines(
            UUID orgId,
            List<Task> allTasks,
            List<Project> projects,
            LocalDate fromDate,
            LocalDate toDate) {
        List<DeadlineItem> items = new ArrayList<>();
        for (Task t : allTasks) {
            if (t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.CANCELLED) continue;
            if (t.getDueDate() != null && !t.getDueDate().isBefore(fromDate) && !t.getDueDate().isAfter(toDate)) {
                items.add(DeadlineItem.builder()
                        .type("TASK")
                        .id(t.getId())
                        .title(t.getTitle())
                        .projectName(t.getProject() != null ? t.getProject().getName() : null)
                        .dueDate(t.getDueDate())
                        .build());
            }
        }
        for (Project p : projects) {
            if (p.getStatus() == ProjectStatus.COMPLETED || p.getStatus() == ProjectStatus.CANCELLED) continue;
            if (p.getDueDate() != null && !p.getDueDate().isBefore(fromDate) && !p.getDueDate().isAfter(toDate)) {
                items.add(DeadlineItem.builder()
                        .type("PROJECT")
                        .id(p.getId())
                        .title(p.getName())
                        .projectName(p.getName())
                        .dueDate(p.getDueDate())
                        .build());
            }
            List<ProjectMilestone> milestones = milestoneRepository.findByOrganizationIdAndProjectIdOrderBySeqNumAsc(orgId, p.getId());
            for (ProjectMilestone ms : milestones) {
                if (ms.getStatus() == MilestoneStatus.COMPLETED) continue;
                if (ms.getDueDate() != null && !ms.getDueDate().isBefore(fromDate) && !ms.getDueDate().isAfter(toDate)) {
                    items.add(DeadlineItem.builder()
                            .type("MILESTONE")
                            .id(ms.getId())
                            .title(ms.getName())
                            .projectName(p.getName())
                            .dueDate(ms.getDueDate())
                            .build());
                }
            }
        }
        items.sort(Comparator.comparing(DeadlineItem::getDueDate));
        return items;
    }

    private boolean isOwnedOrAssigned(Task t, UUID userId) {
        if (t.getAssignee() != null) return userId.equals(t.getAssignee().getId());
        return t.getCreator() != null && userId.equals(t.getCreator().getId());
    }

    private TaskItem toTaskItem(Task t) {
        return TaskItem.builder()
                .id(t.getId())
                .title(t.getTitle())
                .status(t.getStatus() != null ? t.getStatus().name() : "TODO")
                .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                .kanbanColumn(t.getKanbanColumn() != null ? t.getKanbanColumn().name() : "NOW")
                .projectId(t.getProject() != null ? t.getProject().getId() : null)
                .projectName(t.getProject() != null ? t.getProject().getName() : null)
                .dueDate(t.getDueDate())
                .build();
    }
}
