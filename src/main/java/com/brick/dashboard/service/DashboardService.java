package com.brick.dashboard.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.checklist.dto.ChecklistDtos.ChecklistResponse;
import com.brick.checklist.dto.ChecklistDtos.WelcomeChecklistResponse;
import com.brick.checklist.service.ChecklistService;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.dailyupdate.service.DailyUpdateService;
import com.brick.dashboard.dto.*;
import com.brick.dashboard.dto.DashboardDataDto.PinnedNoteSummary;
import com.brick.dashboard.dto.DashboardDataDto.TodayChecklistSummary;
import com.brick.dashboard.dto.DashboardDataDto.WeeklyReviewPrompt;
import com.brick.note.entity.Note;
import com.brick.note.repository.NoteRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.time.service.ManualTimeEntryService;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.KanbanColumn;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.inbox.service.InboxActionService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.profile.overview.service.TaskHistoryService;
import com.brick.user.entity.User;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final ActivityEventRepository activityEventRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final DailyUpdateService dailyUpdateService;
    private final ApplicationEventPublisher eventPublisher;
    private final InboxActionService inboxActionService;
    private final DeadlineReminderService deadlineReminderService;
    private final OrganizationAccessService accessService;
    private final TaskHistoryService taskHistoryService;
    private final ProjectActivityRecorder projectActivityRecorder;

    @Autowired(required = false)
    private DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    @Autowired(required = false)
    private TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    @Autowired(required = false)
    private TeamRepository teamRepository;
    @Autowired(required = false)
    private ChecklistService checklistService;
    @Autowired(required = false)
    private NoteRepository noteRepository;
    @Autowired(required = false)
    private UserPreferenceRepository userPreferenceRepository;
    @Autowired(required = false)
    private UserTimezoneResolver timezoneResolver;
    @Autowired(required = false)
    private TaskStatusHistoryRepository taskStatusHistoryRepository;
    @Autowired(required = false)
    private ManualTimeEntryService manualTimeEntryService;

    @Value("${brick.dashboard.weekly-review-prompt.enabled:false}")
    private boolean weeklyReviewPromptEnabled = false;

    @Transactional
    public DashboardDataDto getDashboardData() {
        return getDashboardData("MY");
    }

    @Transactional
    public DashboardDataDto getDashboardData(String scope) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        boolean isPersonal = "PERSONAL".equalsIgnoreCase(organization.getAccountType());
        ZoneId userZone = (isPersonal && timezoneResolver != null)
                ? timezoneResolver.resolveZoneId(currentUser.getId(), organization.getId())
                : ZoneId.systemDefault();
        LocalDate today = LocalDate.now(userZone);
        String dayOfWeek = today.getDayOfWeek().name();
        String month = today.getMonth().name().substring(0, 3);
        String year = String.valueOf(today.getYear());
        String dayNum = String.format("%02d", today.getDayOfMonth());
        String shortDow = dayOfWeek.substring(0, 3);
        String formattedDate = shortDow + ", " + dayNum + " " + month + " " + year;

        String resolvedScope = "MY";

        // Fetch organization tasks strictly filtered by hierarchy & task visibility
        List<Task> allVisibleTasks = taskRepository.findByOrganizationId(organization.getId()).stream()
                .filter(t -> accessService.canViewTask(ctx, t))
                .toList();

        List<Task> myTasks = allVisibleTasks.stream()
                .filter(t -> isAssignedToUser(t, currentUser))
                .toList();

        List<Task> allTasks = myTasks;

        List<DashboardAssignedProjectDto> assignedProjects = buildAssignedProjects(ctx, myTasks, today);

        // Group tasks into NOW, NEXT, LATER based on priority and due date rules
        List<PriorityTaskDto> nowTasks = new ArrayList<>();
        List<PriorityTaskDto> nextTasks = new ArrayList<>();
        List<PriorityTaskDto> laterTasks = new ArrayList<>();

            // 2. Populate Kanban Columns (NOW, NEXT, LATER) with all active tasks
            List<Task> openTasks = allTasks.stream()
                    .filter(t -> t.getStatus() != TaskStatus.CANCELLED)
                    .sorted(Comparator.comparingInt(Task::getColumnOrder)
                            .thenComparing(Task::getCreatedAt))
                    .collect(Collectors.toList());

            List<Task> nowColTasks = openTasks.stream()
                    .filter(t -> (t.getKanbanColumn() == null || t.getKanbanColumn() == KanbanColumn.NOW))
                    .collect(Collectors.toList());

            List<Task> nextColTasks = openTasks.stream()
                    .filter(t -> t.getKanbanColumn() == KanbanColumn.NEXT)
                    .collect(Collectors.toList());

            List<Task> laterColTasks = openTasks.stream()
                    .filter(t -> t.getKanbanColumn() == KanbanColumn.LATER)
                    .collect(Collectors.toList());

            int seqCounter = 1;
            for (Task task : nowColTasks) {
                PriorityTaskDto dto = toPriorityTaskDto(task, String.format("%02d", seqCounter++));
                nowTasks.add(dto);
            }
            for (Task task : nextColTasks) {
                PriorityTaskDto dto = toPriorityTaskDto(task, String.format("%02d", seqCounter++));
                nextTasks.add(dto);
            }
            for (Task task : laterColTasks) {
                PriorityTaskDto dto = toPriorityTaskDto(task, String.format("%02d", seqCounter++));
                laterTasks.add(dto);
            }

            // Hero Project DTO built from user's highest-priority ACTIVE assigned project, falling back to any assigned status
            HeroPriorityDto hero = assignedProjects.stream()
                    .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()))
                    .findFirst()
                    .or(() -> assignedProjects.stream().findFirst())
                    .map(p -> HeroPriorityDto.builder()
                            .entityType("PROJECT")
                            .taskId(p.getTopTaskId())
                            .projectId(p.getId())
                            .projectCode(p.getProjectCode())
                            .prefix("01 / ONGOING WORKING PROJECT")
                            .title(p.getName())
                            .projectTag(p.getProjectCode() != null && !p.getProjectCode().isBlank()
                                    ? p.getProjectCode() + " · " + (p.getTeamName() != null ? p.getTeamName() : "Workspace")
                                    : (p.getTeamName() != null ? p.getTeamName() : "Workspace"))
                            .teamTag(p.getLeadName() != null && !p.getLeadName().isBlank()
                                    ? "Lead: " + p.getLeadName()
                                    : "Your role: " + (p.getRoleLabel() != null ? p.getRoleLabel() : "Member"))
                            .roleLabel(p.getRoleLabel())
                            .priorityLabel(formatPriorityLabel(p.getPriority()))
                            .health(p.getHealth())
                            .progress(p.getProgress())
                            .openTasksCount(p.getOpenTasksCount())
                            .totalTasksCount(p.getTotalAssignedTasksCount())
                            .taskStatus(p.getTopTaskStatus() != null ? p.getTopTaskStatus() : "ACTIVE")
                            .projectStatus(p.getStatus())
                            .description(p.getDescription() != null ? p.getDescription() : "")
                            .attachments(List.of())
                            .dueDayNum(p.getDueDayNum() != null ? p.getDueDayNum() : "--")
                            .dueMonthYear(p.getDueMonthYear() != null ? p.getDueMonthYear() : "NO DEADLINE")
                            .ctaText("Open project →")
                            .projectUrl(p.getUrl())
                            .build())
                    .orElse(null);

            // Fetch real activity events for TODAY from PostgreSQL filtered by hierarchy visibility
            Instant startOfToday = today.atStartOfDay(userZone).toInstant();
            Instant endOfToday = today.plusDays(1).atStartOfDay(userZone).toInstant();
            List<ActivityEvent> activityEvents = activityEventRepository
                    .findFilteredByOrganizationId(organization.getId(), startOfToday, endOfToday, PageRequest.of(0, 30))
                    .stream()
                    .filter(ev -> accessService.canViewActivityEvent(ctx, ev))
                    .limit(10)
                    .toList();
            List<ActivityItemDto> activities = new ArrayList<>();
            DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("HH:mm").withZone(userZone);

            for (ActivityEvent event : activityEvents) {
                String authorName = event.getActor() != null ? event.getActor().getFullName() : "System";
                String dot = event.getDotColor() != null ? event.getDotColor() : "purple";
                String badge = event.getBadgeType() != null ? event.getBadgeType() : "COMMENT";
                String actionText = event.getActionText() != null ? event.getActionText() : (event.getTitle() != null ? event.getTitle() : "updated");
                String targetTitle = event.getTargetTitle() != null ? event.getTargetTitle() : (event.getDescription() != null ? event.getDescription() : "Activity");
                String subMeta = event.getSubMeta() != null ? event.getSubMeta() : (event.getProject() != null ? event.getProject().getName() + " / Team" : "Workspace / General");
                String quotePreview = event.getQuotePreview();
                String infoText = event.getInfoText();

                Instant eventInstant = event.getEventTimestamp();
                String timeStr = eventInstant != null ? timeFmt.format(eventInstant) : "09:42";

                activities.add(ActivityItemDto.builder()
                        .id("act-" + event.getId().toString().substring(0, 8))
                        .time(timeStr)
                        .dayLabel("TODAY")
                        .dotColor(dot)
                        .badgeType(badge)
                        .author(authorName)
                        .actionText(actionText)
                        .targetTitle(targetTitle)
                        .subMeta(subMeta)
                        .quotePreview(quotePreview)
                        .infoText(infoText)
                        .build());
            }

            List<AttentionAlertDto> attention;
            String nowSoftHint = null;
            List<TodayChecklistSummary> todayChecklists = null;
            List<PinnedNoteSummary> pinnedNotes = null;
            WelcomeChecklistResponse welcomeChecklist = null;
            WeeklyReviewPrompt weeklyReviewPrompt = null;
            Integer todayLoggedMinutes = null;
            Boolean dailyCheckinEnabled = !isPersonal;

            if (isPersonal) {
                UserPreference pref = userPreferenceRepository != null
                        ? userPreferenceRepository.findByUserId(currentUser.getId()).orElse(null)
                        : null;
                dailyCheckinEnabled = pref != null && Boolean.TRUE.equals(pref.getDailyCheckinEnabled());
                int nudgeDays = (pref != null && pref.getReviewNudgeDays() != null && pref.getReviewNudgeDays() >= 0)
                        ? pref.getReviewNudgeDays()
                        : 3;

                long overdueCount = myTasks.stream()
                        .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                        .filter(t -> t.getDueDate() != null && t.getDueDate().isBefore(today))
                        .count();
                long dueTodayCount = myTasks.stream()
                        .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                        .filter(t -> t.getDueDate() != null && t.getDueDate().isEqual(today))
                        .count();
                long blockedCount = myTasks.stream()
                        .filter(t -> t.getStatus() == TaskStatus.BLOCKED)
                        .count();
                Instant nudgeCutoff = Instant.now().minus(Duration.ofDays(nudgeDays));
                long reviewNudgeCount = myTasks.stream()
                        .filter(t -> t.getStatus() == TaskStatus.IN_REVIEW)
                        .filter(t -> isInReviewSinceBefore(t, nudgeCutoff))
                        .count();
                long atRiskProjectsCount = assignedProjects.stream()
                        .filter(p -> !"COMPLETED".equalsIgnoreCase(p.getStatus()) && !"CANCELLED".equalsIgnoreCase(p.getStatus()))
                        .filter(p -> "AT_RISK".equalsIgnoreCase(p.getHealth()) || "CRITICAL".equalsIgnoreCase(p.getHealth()))
                        .count();

                List<AttentionAlertDto> pAttention = new ArrayList<>();
                if (overdueCount > 0) {
                    pAttention.add(AttentionAlertDto.builder()
                            .id("att-overdue")
                            .count(String.format("%02d", overdueCount))
                            .title("Overdue tasks")
                            .subtitle("Past due date")
                            .bgType("peach")
                            .url("#overdue-tasks")
                            .build());
                }
                if (dueTodayCount > 0) {
                    pAttention.add(AttentionAlertDto.builder()
                            .id("att-due-today")
                            .count(String.format("%02d", dueTodayCount))
                            .title("Due today")
                            .subtitle("Scheduled for today")
                            .bgType("neutral")
                            .url("#due-today-tasks")
                            .build());
                }
                if (blockedCount > 0) {
                    pAttention.add(AttentionAlertDto.builder()
                            .id("att-blocked")
                            .count(String.format("%02d", blockedCount))
                            .title("Blocked tasks")
                            .subtitle("Need a next step")
                            .bgType("peach")
                            .url("#blocked-tasks")
                            .build());
                }
                if (reviewNudgeCount > 0) {
                    pAttention.add(AttentionAlertDto.builder()
                            .id("att-review-nudge")
                            .count(String.format("%02d", reviewNudgeCount))
                            .title("Waiting for your review")
                            .subtitle("In review for " + nudgeDays + "+ days")
                            .bgType("neutral")
                            .url("#waiting-tasks")
                            .build());
                }
                if (atRiskProjectsCount > 0) {
                    pAttention.add(AttentionAlertDto.builder()
                            .id("att-at-risk")
                            .count(String.format("%02d", atRiskProjectsCount))
                            .title("Projects need attention")
                            .subtitle("At risk or critical health")
                            .bgType("peach")
                            .url("/pages/projects/projects.html")
                            .build());
                }
                attention = pAttention;

                long openNowCount = nowColTasks.stream()
                        .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                        .count();
                if (openNowCount > 7) {
                    nowSoftHint = "You have " + openNowCount + " active tasks in NOW. Consider moving a few to NEXT or LATER to stay focused.";
                }

                if (checklistService != null) {
                    // Reading Today triggers any due recurring checklist resets automatically
                    List<ChecklistResponse> activeChecklists = checklistService.listChecklists("ACTIVE", null, null, false);
                    todayChecklists = activeChecklists.stream()
                            .filter(c -> "DAILY".equalsIgnoreCase(c.getRecurrence()) || c.isPinned())
                            .limit(5)
                            .map(c -> TodayChecklistSummary.builder()
                                    .id(c.getId().toString())
                                    .title(c.getTitle())
                                    .recurrence(c.getRecurrence())
                                    .pinned(c.isPinned())
                                    .totalItems(c.getTotalItems())
                                    .completedItems(c.getCompletedItems())
                                    .completionPercent(c.getCompletionPercent())
                                    .build())
                            .toList();

                    WelcomeChecklistResponse wc = checklistService.getWelcomeChecklist();
                    if (wc != null && !wc.isDismissed()) {
                        welcomeChecklist = wc;
                    }
                }

                if (noteRepository != null) {
                    List<Note> activeNotes = noteRepository.findActiveByOrgAndOwner(organization.getId(), currentUser.getId());
                    pinnedNotes = activeNotes.stream()
                            .filter(n -> n.isPinned() && !n.isArchived())
                            .limit(5)
                            .map(n -> {
                                String rawBody = n.getBodyMarkdown() != null ? n.getBodyMarkdown().replaceAll("\\s+", " ").trim() : "";
                                String preview = rawBody.length() > 120 ? rawBody.substring(0, 120) + "…" : rawBody;
                                return PinnedNoteSummary.builder()
                                        .id(n.getId().toString())
                                        .title(n.getTitle())
                                        .preview(preview)
                                        .color(n.getColor())
                                        .projectName(n.getProject() != null ? n.getProject().getName() : null)
                                        .build();
                            })
                            .toList();
                }

                DayOfWeek dow = today.getDayOfWeek();
                if (weeklyReviewPromptEnabled && (dow == DayOfWeek.SUNDAY || dow == DayOfWeek.MONDAY)) {
                    String currentIsoWeek = formatIsoWeek(today);
                    String dismissedWeek = pref != null ? pref.getWeeklyReviewDismissedWeek() : null;
                    if (!currentIsoWeek.equals(dismissedWeek)) {
                        weeklyReviewPrompt = WeeklyReviewPrompt.builder()
                                .show(true)
                                .isoWeek(currentIsoWeek)
                                .message("Ready for your weekly review? Check completed work, overdue items, and plan your NOW list for the week.")
                                .build();
                    }
                }

                if (manualTimeEntryService != null) {
                    todayLoggedMinutes = manualTimeEntryService.getTotalMinutesForDate(
                            organization.getId(), currentUser.getId(), today);
                }
            } else {
                // Scoped Attention Counts calculated within caller's visible tasks & projects
                long blockedCount = allVisibleTasks.stream()
                        .filter(t -> t.getStatus() == TaskStatus.BLOCKED)
                        .count();
                long inReviewCount = allVisibleTasks.stream()
                        .filter(t -> t.getStatus() == TaskStatus.IN_REVIEW)
                        .count();
                boolean canSeeUnassignedProjects = ctx.role() == MembershipRole.OWNER
                        || ctx.role() == MembershipRole.ADMIN
                        || (ctx.role() == MembershipRole.MANAGER && accessService.loadManagerScope(ctx).orgWide());
                long unassignedProjectsCount = canSeeUnassignedProjects
                        ? projectRepository.findUnassignedByOrganizationId(organization.getId()).stream()
                                .filter(p -> accessService.canViewProject(ctx, p))
                                .count()
                        : 0L;

                attention = List.of(
                        AttentionAlertDto.builder()
                                .id("att-1")
                                .count(String.format("%02d", blockedCount))
                                .title("Blocked tasks")
                                .subtitle("Require your input")
                                .bgType(blockedCount > 0 ? "peach" : "neutral")
                                .url("#blocked-tasks")
                                .build(),
                        AttentionAlertDto.builder()
                                .id("att-2")
                                .count(String.format("%02d", inReviewCount))
                                .title("Tasks waiting for others")
                                .subtitle("In review / waiting")
                                .bgType(inReviewCount > 0 ? "peach" : "neutral")
                                .url("#waiting-tasks")
                                .build(),
                        AttentionAlertDto.builder()
                                .id("att-3")
                                .count(String.format("%02d", unassignedProjectsCount))
                                .title("Unassigned projects")
                                .subtitle(unassignedProjectsCount > 0 ? "Require project lead" : "All projects assigned")
                                .bgType(unassignedProjectsCount > 0 ? "peach" : "neutral")
                                .url("#unassigned-projects")
                                .build()
                );
            }

            // Schedule items (YOUR DAY) queried from PostgreSQL Calendar filtered by visibility
            List<CalendarEvent> todayEvents = calendarEventRepository
                    .findByOrganizationIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(organization.getId(), today, today)
                    .stream()
                    .filter(ev -> accessService.canViewCalendarEvent(ctx, ev))
                    .toList();
            List<ScheduleItemDto> schedule = new ArrayList<>();
            for (CalendarEvent event : todayEvents) {
                String subMeta = event.getSubtitle() != null && !event.getSubtitle().isBlank() 
                        ? event.getSubtitle() 
                        : (event.getProject() != null ? event.getProject() : "");
                String dotColor = event.getColorTheme() != null && !event.getColorTheme().isBlank()
                        ? event.getColorTheme()
                        : "green";
                schedule.add(ScheduleItemDto.builder()
                        .id(event.getId().toString())
                        .time(event.getStartTime() != null ? event.getStartTime().toString() : "09:00")
                        .title(event.getTitle())
                        .subMeta(subMeta)
                        .dotColor(dotColor)
                        .build());
            }

            DailyUpdateSummaryDto dailyUpdateSummary = dailyUpdateService.getDailyUpdateSummary(organization, currentUser, today);

        return DashboardDataDto.builder()
                .accountType(organization.getAccountType() != null ? organization.getAccountType() : "ORGANIZATION")
                .workspaceBreadcrumb(isPersonal ? "MY WORKSPACE / 01" : "YOUR WORKSPACE / 01")
                .currentDateLabel(formattedDate)
                .dayNumber(dayNum)
                .dayOfWeek(dayOfWeek)
                .month(month)
                .year(year)
                .heroPriority(hero)
                .taskScope(resolvedScope)
                .assignedProjects(assignedProjects)
                .nowTasks(nowTasks)
                .nextTasks(nextTasks)
                .laterTasks(laterTasks)
                .nowSoftHint(nowSoftHint)
                .activities(activities)
                .schedule(schedule)
                .attentionItems(attention)
                .dailyUpdateSummary(dailyUpdateSummary)
                .todayChecklists(todayChecklists)
                .pinnedNotes(pinnedNotes)
                .welcomeChecklist(welcomeChecklist)
                .weeklyReviewPrompt(weeklyReviewPrompt)
                .todayLoggedMinutes(todayLoggedMinutes)
                .dailyCheckinEnabled(dailyCheckinEnabled)
                .build();
    }

    @Transactional
    public PriorityTaskDto toggleTask(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new BadRequestException("Task ID is required");
        }

        UUID taskUuid;
        try {
            taskUuid = UUID.fromString(taskId.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid task ID format");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Task task = taskRepository.findById(taskUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (!task.getOrganization().getId().equals(organization.getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        accessService.requireCanEditTask(ctx, task);

        TaskStatus previousStatus = task.getStatus();
        boolean willBeCompleted = (previousStatus != TaskStatus.COMPLETED);
        TaskStatus nextStatus = willBeCompleted ? TaskStatus.COMPLETED : TaskStatus.TODO;
        task.setStatus(nextStatus);
        if (willBeCompleted) {
            task.setBlocked(false);
            task.setBlockerReason(null);
        }
        task.setCompletedAt(willBeCompleted ? Instant.now() : null);
        taskRepository.save(task);
        taskHistoryService.recordStatusTransition(task, previousStatus, nextStatus, currentUser,
                willBeCompleted ? "Task marked completed" : "Task reopened");
        deadlineReminderService.syncTaskSchedule(task, task.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.TASK, task.getId(), false));

        // Record activity event
        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .actor(currentUser != null ? currentUser : (task.getAssignee() != null ? task.getAssignee() : task.getCreator()))
                .project(task.getProject())
                .eventType(willBeCompleted ? ActivityEventType.TASK_COMPLETED : ActivityEventType.TASK_STATUS_CHANGED)
                .entityType("TASK")
                .entityId(task.getId())
                .title(willBeCompleted ? "completed task" : "reopened task")
                .description(task.getTitle())
                .actionText(willBeCompleted ? "completed" : "reopened")
                .targetTitle(task.getTitle())
                .subMeta(task.getProject() != null ? task.getProject().getName() + " / Tasks" : "Workspace / General")
                .badgeType(willBeCompleted ? "COMPLETED" : "ASSIGNED")
                .dotColor(willBeCompleted ? "green" : "orange")
                .eventTimestamp(Instant.now())
                .build();
        activityEventRepository.save(event);

        if (willBeCompleted) {
            inboxActionService.cancelPendingActionsForEntity(
                    organization.getId(), "TASK", task.getId(), "Task marked completed");
        }

        return toPriorityTaskDto(task, "01");
    }

    @Transactional
    public PriorityTaskDto updateTaskStatus(String taskId, String requestedStatus) {
        if (taskId == null || taskId.isBlank()) {
            throw new BadRequestException("Task ID is required");
        }
        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new BadRequestException("Task status is required");
        }

        UUID taskUuid;
        try {
            taskUuid = UUID.fromString(taskId.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid task ID format");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Task task = taskRepository.findById(taskUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (!task.getOrganization().getId().equals(organization.getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        accessService.requireCanEditTask(ctx, task);

        String normalized = requestedStatus.trim().toUpperCase(Locale.ROOT);
        TaskStatus nextStatus = switch (normalized) {
            case "COMPLETE", "COMPLETED" -> TaskStatus.COMPLETED;
            case "INCOMPLETE", "IN_PROGRESS", "ACTIVE" -> TaskStatus.IN_PROGRESS;
            case "PENDING", "TODO", "TO_DO" -> TaskStatus.TODO;
            case "IN_REVIEW" -> TaskStatus.IN_REVIEW;
            case "HOLD", "ON_HOLD", "BLOCKED" -> TaskStatus.BLOCKED;
            case "CANCELLED" -> TaskStatus.CANCELLED;
            default -> throw new BadRequestException("Unsupported status: " + requestedStatus);
        };

        TaskStatus previousStatus = task.getStatus();
        boolean isComplete = nextStatus == TaskStatus.COMPLETED;
        task.setStatus(nextStatus);
        task.setBlocked(nextStatus == TaskStatus.BLOCKED);
        if (nextStatus != TaskStatus.BLOCKED) {
            task.setBlockerReason(null);
        }
        task.setCompletedAt(isComplete ? Instant.now() : null);
        taskRepository.save(task);
        taskHistoryService.recordStatusTransition(task, previousStatus, nextStatus, currentUser,
                "Status changed via workspace board");
        deadlineReminderService.syncTaskSchedule(task, task.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.TASK, task.getId(), false));

        ActivityEventType taskEventType = isComplete ? ActivityEventType.TASK_COMPLETED
                : (nextStatus == TaskStatus.BLOCKED ? ActivityEventType.TASK_BLOCKED
                : (previousStatus == TaskStatus.COMPLETED ? ActivityEventType.TASK_REOPENED
                : ActivityEventType.TASK_STATUS_CHANGED));
        String taskCode = "TASK-" + task.getId().toString().substring(0, 4).toUpperCase(Locale.ROOT);
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(task.getProject())
                .actor(currentUser != null ? currentUser : (task.getAssignee() != null ? task.getAssignee() : task.getCreator()))
                .eventType(taskEventType)
                .category(nextStatus == TaskStatus.BLOCKED ? "BLOCKER" : "TASK")
                .categoryKey("tasks")
                .entityType("TASK")
                .entityId(task.getId())
                .targetCode(taskCode)
                .title(isComplete ? "Completed a task" : (nextStatus == TaskStatus.BLOCKED ? "Blocker reported" : "Updated task status"))
                .description(task.getTitle())
                .actionText(isComplete ? "completed" : "updated")
                .targetTitle(task.getTitle())
                .subMeta(task.getProject() != null ? task.getProject().getName() + " / Tasks" : "Workspace / General")
                .badgeType(isComplete ? "COMPLETED" : (nextStatus == TaskStatus.BLOCKED ? "BLOCKER" : "STATUS"))
                .dotColor(isComplete ? "green" : (nextStatus == TaskStatus.BLOCKED ? "amber" : "blue"))
                .statusFrom(previousStatus != null ? previousStatus.name() : null)
                .statusTo(nextStatus.name())
                .oldValue(previousStatus != null ? Map.of("Status", previousStatus.name()) : null)
                .newValue(Map.of("Status", nextStatus.name()))
                .importantOverride(nextStatus == TaskStatus.BLOCKED)
                .actionType("task")
                .actionTargetId(task.getId().toString())
                .actionLabel("View task")
                .build());

        if (nextStatus == TaskStatus.BLOCKED || (previousStatus == TaskStatus.BLOCKED && nextStatus != TaskStatus.BLOCKED)
                || (previousStatus == TaskStatus.COMPLETED && !isComplete)) {
            List<UUID> targets = new ArrayList<>();
            if (task.getAssignee() != null) targets.add(task.getAssignee().getId());
            if (task.getCreator() != null && !targets.contains(task.getCreator().getId())) targets.add(task.getCreator().getId());
            if (!targets.isEmpty()) {
                String evtType = nextStatus == TaskStatus.BLOCKED ? "TASK_BLOCKED"
                        : (previousStatus == TaskStatus.BLOCKED ? "TASK_UNBLOCKED" : "TASK_REOPENED");
                String msgPrefix = nextStatus == TaskStatus.BLOCKED ? "Task blocked: "
                        : (previousStatus == TaskStatus.BLOCKED ? "Task ready to continue: " : "Task reopened: ");
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(), organization.getId(), targets,
                        currentUser != null ? currentUser.getId() : null,
                        currentUser != null ? currentUser.getFullName() : "Team Member",
                        evtType, "TASKS", "UPDATES", "UPDATE",
                        nextStatus == TaskStatus.BLOCKED ? "HIGH" : "NORMAL",
                        msgPrefix + task.getTitle(),
                        task.getProject() != null ? task.getProject().getName() : "Workspace",
                        null, task.getDescription(),
                        task.getProject() != null ? task.getProject().getName() : null,
                        task.getProject() != null ? task.getProject().getId() : null,
                        "TASK", task.getId(), task.getId(),
                        null, null, null, "Open Task", "/pages/tasks/tasks.html", false, null, null
                ));
            }
        }
        if (nextStatus == TaskStatus.IN_REVIEW) {
            User reviewer = (task.getProject() != null && task.getProject().getOwner() != null)
                    ? task.getProject().getOwner()
                    : (task.getCreator() != null ? task.getCreator() : currentUser);
            if (reviewer != null) {
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(),
                        organization.getId(),
                        List.of(reviewer.getId()),
                        currentUser != null ? currentUser.getId() : null,
                        currentUser != null ? currentUser.getFullName() : "Team Member",
                        "TASK_REVIEW_REQUESTED",
                        "TASKS",
                        "NEEDS_ACTION",
                        "FEEDBACK",
                        task.getPriority() != null ? task.getPriority().name() : "HIGH",
                        "Task review requested: " + task.getTitle(),
                        (task.getProject() != null ? task.getProject().getName() + " · " : "") + "Needs review",
                        null,
                        task.getDescription() != null ? task.getDescription() : "Please review and approve or request changes.",
                        task.getProject() != null ? task.getProject().getName() : "Workspace",
                        task.getProject() != null ? task.getProject().getId() : null,
                        "TASK",
                        task.getId(),
                        task.getId(),
                        null,
                        null,
                        task.getDueDate() != null ? task.getDueDate().toString() : null,
                        "Review Task",
                        "/pages/inbox/inbox.html",
                        true,
                        "REVIEW",
                        task.getDueDate() != null ? task.getDueDate().atTime(17, 0).atZone(ZoneId.systemDefault()).toInstant() : null
                ));
            }
        } else if (nextStatus == TaskStatus.COMPLETED || nextStatus == TaskStatus.CANCELLED) {
            inboxActionService.cancelPendingActionsForEntity(
                    organization.getId(),
                    "TASK",
                    task.getId(),
                    "Task moved directly to " + nextStatus.name());
            List<UUID> notifyTargets = new ArrayList<>();
            if (task.getCreator() != null) notifyTargets.add(task.getCreator().getId());
            if (task.getAssignee() != null && !notifyTargets.contains(task.getAssignee().getId())) {
                notifyTargets.add(task.getAssignee().getId());
            }
            if (!notifyTargets.isEmpty()) {
                eventPublisher.publishEvent(new InboxNotificationEvent(
                        UUID.randomUUID(),
                        organization.getId(),
                        notifyTargets,
                        currentUser != null ? currentUser.getId() : null,
                        currentUser != null ? currentUser.getFullName() : "Team Member",
                        isComplete ? "TASK_COMPLETED" : "TASK_CANCELLED",
                        "TASKS",
                        "UPDATES",
                        "UPDATE",
                        "NORMAL",
                        (isComplete ? "Task completed: " : "Task cancelled: ") + task.getTitle(),
                        task.getProject() != null ? task.getProject().getName() : "Workspace",
                        null,
                        task.getDescription(),
                        task.getProject() != null ? task.getProject().getName() : null,
                        task.getProject() != null ? task.getProject().getId() : null,
                        "TASK",
                        task.getId(),
                        task.getId(),
                        null,
                        null,
                        null,
                        "View Task",
                        "/pages/tasks/tasks.html",
                        false,
                        null,
                        null
                ));
            }
        }

        return toPriorityTaskDto(task, "01");
    }

    @Transactional
    public Map<String, Object> updateProjectStatus(String projectId, String requestedStatus) {
        if (projectId == null || projectId.isBlank()) {
            throw new BadRequestException("Project ID is required");
        }
        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new BadRequestException("Project status is required");
        }

        UUID projectUuid;
        try {
            projectUuid = UUID.fromString(projectId.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid project ID format");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Project project = projectRepository.findById(projectUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (!project.getOrganization().getId().equals(organization.getId())) {
            throw new BadRequestException("Project does not belong to the active organization");
        }
        accessService.requireCanEditProject(ctx, project);

        String normalized = requestedStatus.trim().toUpperCase(Locale.ROOT);
        ProjectStatus nextStatus = switch (normalized) {
            case "COMPLETE", "COMPLETED" -> ProjectStatus.COMPLETED;
            case "INCOMPLETE", "ACTIVE" -> ProjectStatus.ACTIVE;
            case "HOLD", "ON_HOLD" -> ProjectStatus.ON_HOLD;
            case "CANCELLED" -> ProjectStatus.CANCELLED;
            default -> throw new BadRequestException("Unsupported project status: " + requestedStatus);
        };

        ProjectStatus previousProjectStatus = project.getStatus();
        project.setStatus(nextStatus);
        if (nextStatus == ProjectStatus.COMPLETED) {
            project.setProgress(100);
            project.setCompletedAt(Instant.now());
        } else if (previousProjectStatus == ProjectStatus.COMPLETED) {
            project.setCompletedAt(null);
            List<Task> projTasks = taskRepository.findByProjectIdWithDetails(project.getId()).stream()
                    .filter(t -> t.getStatus() != TaskStatus.CANCELLED)
                    .toList();
            if (!projTasks.isEmpty()) {
                long doneCount = projTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
                project.setProgress((int) Math.round((doneCount * 100.0) / projTasks.size()));
            } else {
                project.setProgress(0);
            }
        }
        projectRepository.save(project);
        deadlineReminderService.syncProjectSchedule(project, project.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.PROJECT, project.getId(), false));

        List<UUID> projTargets = new ArrayList<>();
        if (project.getOwner() != null) projTargets.add(project.getOwner().getId());
        if (project.getTeamLead() != null && !projTargets.contains(project.getTeamLead().getId())) {
            projTargets.add(project.getTeamLead().getId());
        }
        String projEvtType = switch (nextStatus) {
            case COMPLETED -> "PROJECT_COMPLETED";
            case ON_HOLD -> "PROJECT_ON_HOLD";
            case CANCELLED -> "PROJECT_ARCHIVED";
            case ACTIVE -> previousProjectStatus == ProjectStatus.COMPLETED || previousProjectStatus == ProjectStatus.ON_HOLD
                    ? "PROJECT_REOPENED" : "PROJECT_STARTED";
            default -> "PROJECT_STATUS_CHANGED";
        };
        String projTitle = switch (nextStatus) {
            case COMPLETED -> "Project completed: " + project.getName();
            case ON_HOLD -> "Project put on hold: " + project.getName();
            case CANCELLED -> "Project archived: " + project.getName();
            case ACTIVE -> "PROJECT_REOPENED".equals(projEvtType)
                    ? "Project reopened: " + project.getName()
                    : "Project started: " + project.getName();
            default -> "Project status updated (" + nextStatus.name() + "): " + project.getName();
        };
        eventPublisher.publishEvent(new InboxNotificationEvent(
                UUID.randomUUID(), organization.getId(), projTargets,
                currentUser != null ? currentUser.getId() : null,
                currentUser != null ? currentUser.getFullName() : "Workspace Admin",
                projEvtType, "PROJECTS", "UPDATES", "UPDATE", "NORMAL",
                projTitle, project.getProjectCode() != null ? project.getProjectCode() : "Project Status",
                null, "Project status changed to " + nextStatus.name(),
                project.getName(), project.getId(),
                "PROJECT", project.getId(), project.getId(),
                null, null, null, "Open Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                false, null, null
        ));

        ActivityEventType pEventType = switch (nextStatus) {
            case COMPLETED -> ActivityEventType.PROJECT_COMPLETED;
            case ON_HOLD -> ActivityEventType.PROJECT_ON_HOLD;
            case CANCELLED -> ActivityEventType.PROJECT_ARCHIVED;
            default -> ActivityEventType.PROJECT_STATUS_CHANGED;
        };
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser != null ? currentUser : project.getOwner())
                .eventType(pEventType)
                .category("STATUS")
                .categoryKey("project")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title(nextStatus == ProjectStatus.COMPLETED ? "Project marked completed"
                        : (nextStatus == ProjectStatus.ON_HOLD ? "Project put on hold" : "Project status updated"))
                .description("Changed status of " + project.getName() + " from "
                        + (previousProjectStatus != null ? previousProjectStatus.name() : "ACTIVE")
                        + " to " + nextStatus.name() + ".")
                .actionText("updated status")
                .targetTitle(project.getName())
                .subMeta(project.getName() + " / Status")
                .badgeType(nextStatus == ProjectStatus.COMPLETED ? "COMPLETED" : "STATUS")
                .dotColor(nextStatus == ProjectStatus.COMPLETED ? "lime" : "amber")
                .statusFrom(previousProjectStatus != null ? previousProjectStatus.name() : null)
                .statusTo(nextStatus.name())
                .oldValue(previousProjectStatus != null ? Map.of("Project Status", previousProjectStatus.name()) : null)
                .newValue(Map.of("Project Status", nextStatus.name()))
                .importantOverride(nextStatus == ProjectStatus.COMPLETED || nextStatus == ProjectStatus.ON_HOLD || nextStatus == ProjectStatus.CANCELLED)
                .actionType("overview")
                .actionTargetId(project.getId().toString())
                .actionLabel("Open overview")
                .build());

        return Map.of(
                "id", project.getId().toString(),
                "name", project.getName(),
                "status", nextStatus.name()
        );
    }

    @Transactional
    public PriorityTaskDto moveTask(String taskId, MoveTaskRequestDto request) {
        if (taskId == null || taskId.isBlank()) {
            throw new BadRequestException("Task ID is required");
        }
        if (request == null || request.getTargetColumn() == null || request.getTargetColumn().isBlank()) {
            throw new BadRequestException("Target column is required");
        }

        UUID taskUuid;
        try {
            taskUuid = UUID.fromString(taskId.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid task ID format");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Task task = taskRepository.findById(taskUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (!task.getOrganization().getId().equals(organization.getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        accessService.requireCanEditTask(ctx, task);

        KanbanColumn oldColumn = task.getKanbanColumn() != null ? task.getKanbanColumn() : KanbanColumn.NOW;
        KanbanColumn newColumn = KanbanColumn.fromString(request.getTargetColumn());

        task.setKanbanColumn(newColumn);
        if (request.getTargetIndex() != null) {
            task.setColumnOrder(request.getTargetIndex());
        }

        task = taskRepository.save(task);

        // Record activity event
        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .actor(currentUser)
                .project(task.getProject())
                .eventType(ActivityEventType.TASK_MOVED)
                .entityType("TASK")
                .entityId(task.getId())
                .title("moved task")
                .description(String.format("Moved '%s' from %s to %s", task.getTitle(), oldColumn.name(), newColumn.name()))
                .actionText("moved task to " + newColumn.name())
                .targetTitle(task.getTitle())
                .subMeta(task.getProject() != null ? task.getProject().getName() + " / Kanban" : "Workspace / General")
                .badgeType("ASSIGNED")
                .dotColor("blue")
                .eventTimestamp(Instant.now())
                .build();
        activityEventRepository.save(event);

        return toPriorityTaskDto(task, "01");
    }

    @Transactional
    public PriorityTaskDto addTask(String column, String title, String tag) {
        return addTask(column, title, tag, null);
    }

    @Transactional
    public PriorityTaskDto addTask(String column, String title, String tag, String projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        if (!accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_TASKS, OrganizationAccessService.ACTION_CREATE)) {
            throw new ForbiddenException("You do not have permission to create tasks");
        }

        String col = (column != null ? column.trim().toUpperCase(Locale.ROOT) : "NOW");
        TaskPriority priority = TaskPriority.HIGH;
        LocalDate dueDate = LocalDate.now();

        if ("NEXT".equals(col)) {
            priority = TaskPriority.MEDIUM;
            dueDate = LocalDate.now().plusDays(1);
        } else if ("LATER".equals(col)) {
            priority = TaskPriority.LOW;
            dueDate = LocalDate.now().plusDays(7);
        }

        // Validate or resolve project
        Project project = null;
        if (projectId != null && !projectId.isBlank()) {
            try {
                UUID projUuid = UUID.fromString(projectId.trim());
                Optional<Project> projOpt = projectRepository.findById(projUuid);
                if (projOpt.isEmpty() || !projOpt.get().getOrganization().getId().equals(organization.getId())) {
                    throw new BadRequestException("Project not found in this organization");
                }
                project = projOpt.get();
                if (!accessService.canViewProject(ctx, project)) {
                    throw new ForbiddenException("You do not have access to this project");
                }
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid project ID format");
            }
        } else if (tag != null && !tag.isBlank() && !"General".equalsIgnoreCase(tag)) {
            List<Project> projects = projectRepository.findByOrganizationIdWithDetails(organization.getId());
            project = projects.stream()
                    .filter(p -> p.getName().equalsIgnoreCase(tag.trim()))
                    .findFirst()
                    .orElse(null);
            if (project != null && !accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
            if (project == null) {
                throw new BadRequestException("Project '" + tag.trim() + "' not found. Create a project with a department and assigned team first.");
            }
        }

        Task newTask = Task.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .creator(currentUser)
                .assignee(currentUser)
                .title(title != null && !title.isBlank() ? title.trim() : "New priority task")
                .description("Created from dashboard")
                .priority(priority)
                .status(TaskStatus.TODO)
                .kanbanColumn(KanbanColumn.fromString(col))
                .columnOrder(99)
                .dueDate(dueDate)
                .build();

        newTask = taskRepository.save(newTask);
        deadlineReminderService.syncTaskSchedule(newTask, null);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.TASK, newTask.getId(), false));

        String taskCode = "TASK-" + newTask.getId().toString().substring(0, 4).toUpperCase(Locale.ROOT);
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser)
                .eventType(ActivityEventType.TASK_CREATED)
                .category("TASK")
                .categoryKey("tasks")
                .entityType("TASK")
                .entityId(newTask.getId())
                .targetCode(taskCode)
                .title("Created task")
                .description(newTask.getTitle())
                .actionText("created task")
                .targetTitle(newTask.getTitle())
                .subMeta(newTask.getProject() != null ? newTask.getProject().getName() + " / Workspace" : "Workspace / General")
                .badgeType("TASK")
                .dotColor("orange")
                .actionType("task")
                .actionTargetId(newTask.getId().toString())
                .actionLabel("View task")
                .importantOverride(false)
                .build());

        return toPriorityTaskDto(newTask, "01");
    }

    private PriorityTaskDto toPriorityTaskDto(Task task, String indexNum) {
        String dot = "gray";
        String dueLabel = "Upcoming";
        LocalDate today = LocalDate.now();

        if (task.getDueDate() != null) {
            if (task.getDueDate().isBefore(today) && task.getStatus() != TaskStatus.COMPLETED) {
                dot = "red";
                dueLabel = "Overdue · " + task.getDueDate().format(DateTimeFormatter.ofPattern("EEE, dd MMM"));
            } else if (task.getDueDate().isEqual(today)) {
                dot = "red";
                dueLabel = "Today";
            } else if (task.getDueDate().isEqual(today.plusDays(1))) {
                dot = "orange";
                dueLabel = "Tomorrow";
            } else {
                dot = "blue";
                dueLabel = task.getDueDate().format(DateTimeFormatter.ofPattern("EEE, dd MMM"));
            }
        }

        String colName = task.getKanbanColumn() != null ? task.getKanbanColumn().name() : "NOW";
        return PriorityTaskDto.builder()
                .id(task.getId().toString())
                .column(colName)
                .indexNum(indexNum)
                .columnOrder(task.getColumnOrder())
                .title(task.getTitle())
                .projectId(task.getProject() != null ? task.getProject().getId().toString() : null)
                .tag(task.getProject() != null ? task.getProject().getName() : "General")
                .taskStatus(task.getStatus() != null ? task.getStatus().name() : "TODO")
                .projectStatus(task.getProject() != null && task.getProject().getStatus() != null
                        ? task.getProject().getStatus().name() : null)
                .dueDateLabel(dueLabel)
                .dotColor(dot)
                .completed(task.getStatus() == TaskStatus.COMPLETED)
                .build();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardSummary() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        List<Project> orgProjects = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<Task> orgTasks = taskRepository.findByOrganizationId(orgId).stream()
                .filter(t -> accessService.canViewTask(ctx, t))
                .toList();

        long activeProjectsCount = orgProjects.stream()
                .filter(p -> p.getStatus() == ProjectStatus.ACTIVE)
                .count();

        long openTasksCount = orgTasks.stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .count();

        List<Map<String, Object>> projectList = orgProjects.stream()
                .map(p -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", p.getId().toString());
                    map.put("name", p.getName());
                    map.put("status", p.getStatus() != null ? p.getStatus().name() : "ACTIVE");
                    return map;
                })
                .collect(Collectors.toList());

        List<Map<String, Object>> taskList = orgTasks.stream()
                .filter(t -> currentUser != null && t.getAssignee() != null && t.getAssignee().getId().equals(currentUser.getId()))
                .map(t -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", t.getId().toString());
                    map.put("title", t.getTitle());
                    map.put("status", t.getStatus() != null ? t.getStatus().name() : "TODO");
                    map.put("priority", t.getPriority() != null ? t.getPriority().name() : "MEDIUM");
                    return map;
                })
                .collect(Collectors.toList());

        Map<String, Object> data = new HashMap<>();
        data.put("userProfile", Map.of("activeOrganizationName", organization.getName()));
        data.put("kpis", Map.of(
                "activeProjects", activeProjectsCount,
                "openTasks", openTasksCount
        ));
        data.put("projects", projectList);
        data.put("myTasks", taskList);

        return data;
    }

    private boolean isAssignedToUser(Task task, User user) {
        if (task == null || user == null) return false;
        if (task.getAssignee() != null) {
            return Objects.equals(task.getAssignee().getId(), user.getId());
        }
        return task.getCreator() != null && Objects.equals(task.getCreator().getId(), user.getId());
    }

    private List<DashboardAssignedProjectDto> buildAssignedProjects(AccessContext ctx, List<Task> myTasks, LocalDate today) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        Set<UUID> activeTeamIds = ctx.employee() != null
                ? teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, ctx.employee().getId()).stream()
                    .map(tm -> tm.getTeam().getId())
                    .collect(Collectors.toSet())
                : Set.of();

        Set<UUID> ledDepartmentIds = (ctx.employee() != null && departmentHeadAssignmentRepository != null)
                ? departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(orgId, ctx.employee().getId()).stream()
                    .map(dha -> dha.getDepartment().getId())
                    .collect(Collectors.toSet())
                : Set.of();

        Set<UUID> ledTeamIds = new HashSet<>();
        if (ctx.employee() != null && teamLeadAssignmentRepository != null) {
            teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, ctx.employee().getId())
                    .forEach(tla -> ledTeamIds.add(tla.getTeam().getId()));
        }

        Set<UUID> deptTeamIds = new HashSet<>();
        if (!ledDepartmentIds.isEmpty() && teamRepository != null) {
            for (Team t : teamRepository.findByOrganizationIdWithDetails(orgId)) {
                if (t.getDepartment() != null && ledDepartmentIds.contains(t.getDepartment().getId())) {
                    deptTeamIds.add(t.getId());
                }
            }
        }

        Set<UUID> allRelevantTeamIds = new HashSet<>(activeTeamIds);
        allRelevantTeamIds.addAll(ledTeamIds);
        allRelevantTeamIds.addAll(deptTeamIds);

        Set<UUID> teamAssignedProjectIds = !allRelevantTeamIds.isEmpty()
                ? projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdInWithDetails(orgId, allRelevantTeamIds).stream()
                    .map(pta -> pta.getProject().getId())
                    .collect(Collectors.toSet())
                : Set.of();

        Map<UUID, Integer> totalTasksByProj = new HashMap<>();
        Map<UUID, Integer> openTasksByProj = new HashMap<>();
        Map<UUID, Task> topOpenTaskByProj = new HashMap<>();
        Comparator<Task> topTaskComparator = Comparator
                .comparingInt((Task t) -> t.getPriority() != null ? t.getPriority().ordinal() : 0)
                .thenComparing(Task::getDueDate, Comparator.nullsFirst(Comparator.reverseOrder()))
                .thenComparing(Task::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        for (Task t : myTasks) {
            if (t.getProject() == null) continue;
            UUID pid = t.getProject().getId();
            totalTasksByProj.merge(pid, 1, Integer::sum);
            if (t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED) {
                openTasksByProj.merge(pid, 1, Integer::sum);
                topOpenTaskByProj.merge(pid, t, (cur, next) ->
                        topTaskComparator.compare(next, cur) > 0 ? next : cur);
            }
        }

        List<Project> candidates = new ArrayList<>();
        Map<UUID, String> roleLabels = new LinkedHashMap<>();

        for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
            if (!accessService.canViewProject(ctx, p)) {
                continue;
            }
            boolean isOwner = p.getOwner() != null && Objects.equals(p.getOwner().getId(), userId);
            boolean isLead = p.getTeamLead() != null && Objects.equals(p.getTeamLead().getId(), userId);
            boolean isMember = projectMemberRepository.existsByProjectIdAndUserId(p.getId(), userId);
            boolean viaLedTeam = p.getTeamId() != null && ledTeamIds.contains(p.getTeamId());
            boolean viaLedDepartment = (p.getDepartmentId() != null && ledDepartmentIds.contains(p.getDepartmentId()))
                    || (p.getTeamId() != null && deptTeamIds.contains(p.getTeamId()));
            boolean viaTeam = (p.getTeamId() != null && activeTeamIds.contains(p.getTeamId()))
                    || teamAssignedProjectIds.contains(p.getId());
            boolean viaTask = totalTasksByProj.containsKey(p.getId());

            if (isOwner || isLead || isMember || viaLedTeam || viaLedDepartment || viaTeam || viaTask) {
                candidates.add(p);
                String role = isOwner ? "Owner"
                        : ((isLead || viaLedTeam) ? "Team Lead"
                        : (viaLedDepartment ? "Department Head"
                        : (isMember ? "Member"
                        : (viaTeam ? "Team Member" : "Assigned Task"))));
                roleLabels.put(p.getId(), role);
            }
        }

        candidates.sort(Comparator
                .comparingInt((Project p) -> p.getStatus() == ProjectStatus.ACTIVE ? 0
                        : (p.getStatus() == ProjectStatus.ON_HOLD ? 1
                        : (p.getStatus() == ProjectStatus.COMPLETED ? 2 : 3)))
                .thenComparingInt((Project p) -> -projectPriorityWeight(p.getPriority()))
                .thenComparing(Project::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt((Project p) -> -openTasksByProj.getOrDefault(p.getId(), 0))
                .thenComparing(Project::getName, Comparator.nullsLast(Comparator.naturalOrder())));

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.ENGLISH);
        return candidates.stream()
                .map(p -> {
                    String dueLabel = "No deadline";
                    String dueDay = "--";
                    String dueMonthYear = "NO DEADLINE";
                    if (p.getDueDate() != null) {
                        dueDay = String.format("%02d", p.getDueDate().getDayOfMonth());
                        dueMonthYear = p.getDueDate().getMonth().name().substring(0, 3) + " " + p.getDueDate().getYear();
                        if (p.getDueDate().isBefore(today) && p.getStatus() != ProjectStatus.COMPLETED) {
                            dueLabel = "Overdue · " + p.getDueDate().format(fmt);
                        } else if (p.getDueDate().isEqual(today)) {
                            dueLabel = "Due Today";
                        } else {
                            dueLabel = "Due " + p.getDueDate().format(fmt);
                        }
                    }
                    String leadName = p.getTeamLead() != null
                            ? p.getTeamLead().getFullName()
                            : (p.getOwner() != null ? p.getOwner().getFullName() : null);
                    Task topTask = topOpenTaskByProj.get(p.getId());
                    return DashboardAssignedProjectDto.builder()
                            .id(p.getId().toString())
                            .projectCode(p.getProjectCode())
                            .name(p.getName())
                            .description(p.getDescription() != null && !p.getDescription().isBlank()
                                    ? p.getDescription()
                                    : (p.getGoals() != null ? p.getGoals() : ""))
                            .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                            .health(p.getHealth() != null ? p.getHealth() : "ON_TRACK")
                            .priority(p.getPriority() != null ? p.getPriority() : "MEDIUM")
                            .progress(p.getProgress() != null ? p.getProgress() : 0)
                            .teamName(p.getTeamName() != null ? p.getTeamName() : "Workspace")
                            .leadName(leadName)
                            .roleLabel(roleLabels.getOrDefault(p.getId(), "Member"))
                            .openTasksCount(openTasksByProj.getOrDefault(p.getId(), 0))
                            .totalAssignedTasksCount(totalTasksByProj.getOrDefault(p.getId(), 0))
                            .dueDateLabel(dueLabel)
                            .dueDayNum(dueDay)
                            .dueMonthYear(dueMonthYear)
                            .topTaskId(topTask != null ? topTask.getId().toString() : null)
                            .topTaskStatus(topTask != null && topTask.getStatus() != null ? topTask.getStatus().name() : null)
                            .url("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId())
                            .build();
                })
                .toList();
    }

    private static int projectPriorityWeight(String priority) {
        if (priority == null) return 2;
        return switch (priority.trim().toUpperCase()) {
            case "URGENT", "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM", "NORMAL" -> 2;
            case "LOW" -> 1;
            default -> 2;
        };
    }

    @Transactional
    public Map<String, Object> dismissWeeklyReviewPrompt() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        LocalDate today = timezoneResolver != null
                ? timezoneResolver.today(ctx.user().getId(), ctx.organization().getId())
                : LocalDate.now();
        String isoWeek = formatIsoWeek(today);
        if (userPreferenceRepository != null) {
            UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId())
                    .orElseGet(() -> UserPreference.builder()
                            .id(UUID.randomUUID())
                            .user(ctx.user())
                            .timezone(timezoneResolver != null
                                    ? timezoneResolver.resolveZoneId(ctx.user().getId(), ctx.organization().getId()).getId()
                                    : "UTC")
                            .build());
            pref.setWeeklyReviewDismissedWeek(isoWeek);
            userPreferenceRepository.save(pref);
        }
        return Map.of("dismissed", true, "isoWeek", isoWeek);
    }

    private boolean isInReviewSinceBefore(Task task, Instant cutoff) {
        Instant enteredReview = null;
        if (taskStatusHistoryRepository != null) {
            List<TaskStatusHistory> hist = taskStatusHistoryRepository.findByTaskIdOrderByChangedAtAsc(task.getId());
            for (int i = hist.size() - 1; i >= 0; i--) {
                TaskStatusHistory h = hist.get(i);
                if (h.getToStatus() != null && "IN_REVIEW".equalsIgnoreCase(h.getToStatus())) {
                    enteredReview = h.getChangedAt();
                    break;
                }
            }
        }
        if (enteredReview == null) {
            enteredReview = task.getUpdatedAt() != null ? task.getUpdatedAt() : task.getCreatedAt();
        }
        return enteredReview != null && enteredReview.isBefore(cutoff);
    }

    public static String formatIsoWeek(LocalDate date) {
        int weekYear = date.get(IsoFields.WEEK_BASED_YEAR);
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return String.format("%04d-W%02d", weekYear, week);
    }

    private static String formatPriorityLabel(String priority) {
        if (priority == null || priority.isBlank()) return "Medium";
        String lower = priority.trim().toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
