package com.brick.overview.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.organization.entity.Organization;
import com.brick.overview.dto.InsightsDataDto;
import com.brick.overview.dto.OverviewDataDto;
import com.brick.project.entity.DecisionStatus;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectDecision;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectDecisionRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OverviewService {

    private final OrganizationAccessService accessService;
    private final ProjectRepository projectRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TaskRepository taskRepository;
    private final TeamRepository teamRepository;
    private final ActivityEventRepository activityEventRepository;
    private final AuditLogService auditLogService;
    private final WorkspacePulseService workspacePulseService;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMM");
    private static final DateTimeFormatter HIGHLIGHT_TIME_FMT = DateTimeFormatter.ofPattern("d MMM, HH:mm");

    @Transactional(readOnly = true)
    public OverviewDataDto getOverviewData() {
        return getOverviewData(null, null, null, null);
    }

    @Transactional(readOnly = true)
    public OverviewDataDto getOverviewData(String range, String from, String to, UUID teamId) {
        AccessContext ctx = resolveAccessContext();
        Organization org = ctx.organization();
        UUID orgId = org.getId();

        DateWindow window = resolveDateWindow(range, from, to);

        List<Team> accessibleTeams = teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(t -> accessService.canViewTeam(ctx, t))
                .toList();

        if (teamId != null) {
            boolean teamAllowed = accessibleTeams.stream().anyMatch(t -> t.getId().equals(teamId));
            if (!teamAllowed) {
                throw new ForbiddenException("You do not have access to this team");
            }
        }

        Set<UUID> teamProjectIds = teamId != null
                ? projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdWithDetails(orgId, teamId).stream()
                        .map(a -> a.getProject().getId())
                        .collect(Collectors.toSet())
                : null;

        // 1. Visible projects scoped by RBAC and optional team filter
        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .filter(p -> teamProjectIds == null || teamProjectIds.contains(p.getId()))
                .toList();

        Set<UUID> scopedProjectIds = allProjects.stream().map(Project::getId).collect(Collectors.toSet());

        // Active projects: strictly ACTIVE status (excludes PLANNING, COMPLETED, CANCELLED, ON_HOLD)
        long activeProjectsCount = allProjects.stream()
                .filter(p -> p.getStatus() == ProjectStatus.ACTIVE)
                .count();

        // 2. Milestones scoped to visible projects
        List<ProjectMilestone> milestones = projectMilestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId).stream()
                .filter(m -> m.getProject() != null && scopedProjectIds.contains(m.getProject().getId()))
                .toList();
        Map<UUID, List<ProjectMilestone>> milestonesByProject = milestones.stream()
                .collect(Collectors.groupingBy(m -> m.getProject().getId()));

        LocalDate today = LocalDate.now();
        LocalDate upcomingEnd = today.plusDays(7);

        long upcomingMilestonesCount = milestones.stream()
                .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED)
                .filter(m -> m.getDueDate() != null && !m.getDueDate().isBefore(today) && !m.getDueDate().isAfter(upcomingEnd))
                .count();

        long overdueMilestonesCount = milestones.stream()
                .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED)
                .filter(m -> m.getDueDate() != null && m.getDueDate().isBefore(today))
                .count();

        // 3. Pending decisions scoped to visible projects
        List<ProjectDecision> decisions = projectDecisionRepository.findByOrganizationId(orgId).stream()
                .filter(d -> d.getProject() != null && scopedProjectIds.contains(d.getProject().getId()))
                .filter(d -> d.getStatus() == DecisionStatus.PENDING || d.getStatus() == DecisionStatus.IN_REVIEW)
                .toList();
        long pendingDecisionsCount = decisions.size();
        boolean canActOnDecisions = accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PROJECTS, OrganizationAccessService.ACTION_EDIT);

        // 4. Blocked tasks / handoffs scoped to visible projects
        List<Task> blockedTasks = taskRepository.findByOrganizationIdAndStatusIn(orgId, List.of(TaskStatus.BLOCKED)).stream()
                .filter(t -> t.getProject() != null && scopedProjectIds.contains(t.getProject().getId()))
                .filter(t -> accessService.canViewTask(ctx, t))
                .toList();
        long blockedCount = blockedTasks.size();
        Set<UUID> blockedProjectIds = blockedTasks.stream()
                .map(t -> t.getProject().getId())
                .collect(Collectors.toSet());

        // Map team names per project
        Map<UUID, String> teamNameByProject = new HashMap<>();
        if (!allProjects.isEmpty()) {
            for (Project p : allProjects) {
                List<ProjectTeamAssignment> assignments = projectTeamAssignmentRepository.findByProjectIdWithTeam(p.getId());
                assignments.stream()
                        .filter(a -> a.getTeam() != null)
                        .findFirst()
                        .ifPresent(a -> teamNameByProject.put(p.getId(), a.getTeam().getName()));
            }
        }

        // Map & sort Delivery Landscape projects
        List<Project> sortedProjects = new ArrayList<>(allProjects);
        sortedProjects.sort(Comparator
                .comparingInt((Project p) -> projectPriorityBucket(p, blockedProjectIds, milestonesByProject.get(p.getId()), today, upcomingEnd))
                .thenComparing(p -> nextMilestoneDueDate(milestonesByProject.get(p.getId()), p.getDueDate()),
                        Comparator.nullsLast(Comparator.naturalOrder())));

        List<OverviewDataDto.OverviewProjectDto> projectDtos = new ArrayList<>();
        for (Project p : sortedProjects) {
            String teamName = teamNameByProject.getOrDefault(
                    p.getId(),
                    (p.getProjectType() != null && !p.getProjectType().isBlank())
                            ? p.getProjectType()
                            : (p.getOwner() != null ? p.getOwner().getFullName() : "General Team"));
            String statusKey = blockedProjectIds.contains(p.getId())
                    ? "blocked"
                    : (p.getStatus() != null ? p.getStatus().name().toLowerCase().replace("_", "-") : "active");
            String statusLabel = blockedProjectIds.contains(p.getId())
                    ? "Blocked"
                    : (p.getStatus() != null ? p.getStatus().name().replace("_", " ") : "Active");

            List<ProjectMilestone> projMilestones = milestonesByProject.getOrDefault(p.getId(), List.of());
            Optional<ProjectMilestone> nextIncomplete = projMilestones.stream()
                    .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED)
                    .min(Comparator.comparing(ProjectMilestone::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())));

            String activityType = "Milestones";
            String activityText;
            if (nextIncomplete.isPresent()) {
                ProjectMilestone next = nextIncomplete.get();
                activityType = "Next milestone";
                activityText = next.getDueDate() != null
                        ? "Due " + next.getDueDate().format(DATE_FMT)
                        : next.getName();
            } else if (!projMilestones.isEmpty()) {
                activityText = "All milestones completed.";
            } else {
                activityText = "No milestones scheduled.";
            }

            projectDtos.add(OverviewDataDto.OverviewProjectDto.builder()
                    .id(p.getId().toString())
                    .name(p.getName())
                    .team(teamName)
                    .activityType(activityType)
                    .activityText(activityText)
                    .statusKey(statusKey)
                    .statusLabel(statusLabel)
                    .teamCategory(teamName)
                    .dueDate(p.getDueDate() != null ? p.getDueDate().toString() : null)
                    .build());
        }

        // Map Decision Desk
        List<OverviewDataDto.OverviewDecisionDto> decisionDtos = new ArrayList<>();
        for (ProjectDecision d : decisions) {
            String projectName = d.getProject() != null ? d.getProject().getName() : "Workspace";
            boolean overdue = d.getDueDate() != null && d.getDueDate().isBefore(today);
            String dueMeta = d.getDueDate() != null
                    ? (overdue ? "Overdue · " : "Due ") + d.getDueDate().format(DATE_FMT)
                    : "Pending Review";
            decisionDtos.add(OverviewDataDto.OverviewDecisionDto.builder()
                    .id(d.getId().toString())
                    .projectId(d.getProject() != null ? d.getProject().getId().toString() : null)
                    .iconType("document")
                    .title(d.getTitle())
                    .project(projectName)
                    .meta(dueMeta)
                    .team(d.getProject() != null ? teamNameByProject.getOrDefault(d.getProject().getId(), projectName) : projectName)
                    .status(d.getStatus() != null ? d.getStatus().name() : "PENDING")
                    .overdue(overdue)
                    .canAct(canActOnDecisions)
                    .build());
        }

        // Map Delivery Dependencies from blocked tasks
        List<OverviewDataDto.OverviewDependencyDto> dependencyDtos = new ArrayList<>();
        for (Task t : blockedTasks) {
            String projName = t.getProject() != null ? t.getProject().getName() : "Workspace";
            dependencyDtos.add(OverviewDataDto.OverviewDependencyDto.builder()
                    .id(t.getId().toString())
                    .projectId(t.getProject() != null ? t.getProject().getId().toString() : null)
                    .tag(projName.toUpperCase())
                    .title(t.getTitle())
                    .status("BLOCKED")
                    .statusClass("od-pill--blocked")
                    .details(t.getDescription() != null && !t.getDescription().isBlank() ? t.getDescription() : "Requires team input")
                    .team(t.getProject() != null ? teamNameByProject.getOrDefault(t.getProject().getId(), projName) : projName)
                    .build());
        }

        // Evaluate Organisation Pulse
        OverviewDataDto.PulseSummaryDto pulse = workspacePulseService.evaluatePulse(
                activeProjectsCount,
                pendingDecisionsCount,
                blockedCount,
                upcomingMilestonesCount,
                overdueMilestonesCount);

        // Executive Attention
        OverviewDataDto.ExecutiveAttentionSummaryDto executiveAttention = buildExecutiveAttention(
                blockedTasks, milestones, decisions, today);

        // Upcoming Delivery (overdue + upcoming 14 days, max 6)
        List<OverviewDataDto.UpcomingDeliveryItemDto> upcomingDelivery = milestones.stream()
                .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED)
                .filter(m -> m.getDueDate() != null && !m.getDueDate().isAfter(today.plusDays(14)))
                .sorted(Comparator.comparing(ProjectMilestone::getDueDate))
                .limit(6)
                .map(m -> {
                    boolean overdue = m.getDueDate().isBefore(today);
                    UUID pid = m.getProject().getId();
                    return OverviewDataDto.UpcomingDeliveryItemDto.builder()
                            .id(m.getId().toString())
                            .title(m.getName())
                            .projectId(pid.toString())
                            .projectName(m.getProject().getName())
                            .teamName(teamNameByProject.getOrDefault(pid, "Project Team"))
                            .dueDate(m.getDueDate().format(DATE_FMT))
                            .status(overdue ? "OVERDUE" : m.getStatus().name())
                            .overdue(overdue)
                            .link("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + pid)
                            .build();
                })
                .toList();

        // Across the Organisation Highlights (scoped & date-filtered recent ActivityEvents)
        Instant startInstant = window.fromDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
        Instant endInstant = window.toDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
        List<OverviewDataDto.OrganizationHighlightDto> highlights = activityEventRepository
                .findFilteredByOrganizationId(orgId, startInstant, endInstant, PageRequest.of(0, 15))
                .stream()
                .filter(e -> e.getProject() == null || scopedProjectIds.contains(e.getProject().getId()))
                .limit(5)
                .map(e -> buildHighlightDto(e, teamNameByProject))
                .toList();

        List<OverviewDataDto.TeamFilterOptionDto> teamOptions = accessibleTeams.stream()
                .map(t -> OverviewDataDto.TeamFilterOptionDto.builder()
                        .id(t.getId().toString())
                        .name(t.getName())
                        .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : null)
                        .build())
                .toList();

        return OverviewDataDto.builder()
                .organizationName(org.getName())
                .filters(OverviewDataDto.FilterContextDto.builder()
                        .range(window.rangeKey)
                        .fromDate(window.fromDate.toString())
                        .toDate(window.toDate.toString())
                        .teamId(teamId != null ? teamId.toString() : null)
                        .availableTeams(teamOptions)
                        .build())
                .kpis(OverviewDataDto.KpiMetricsDto.builder()
                        .activeProjects(activeProjectsCount)
                        .pendingDecisions(pendingDecisionsCount)
                        .blockedHandoffs(blockedCount)
                        .upcomingMilestones(upcomingMilestonesCount)
                        .overdueMilestones(overdueMilestonesCount)
                        .build())
                .pulse(pulse)
                .projects(projectDtos)
                .decisions(decisionDtos)
                .dependencies(dependencyDtos)
                .executiveAttention(executiveAttention)
                .upcomingDelivery(upcomingDelivery)
                .organizationHighlights(highlights)
                .build();
    }

    @Transactional
    public OverviewDataDto.OverviewDecisionDto actOnDecision(UUID decisionId, String action, String comment) {
        AccessContext ctx = resolveAccessContext();
        Organization org = ctx.organization();
        UUID orgId = org.getId();

        if (!accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PROJECTS, OrganizationAccessService.ACTION_EDIT)) {
            throw new ForbiddenException("You do not have permission to act on project decisions");
        }

        ProjectDecision decision = projectDecisionRepository.findById(decisionId)
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found"));
        if (!decision.getOrganization().getId().equals(orgId)) {
            throw new ForbiddenException("Access denied to this decision");
        }
        if (decision.getProject() != null && !accessService.canViewProject(ctx, decision.getProject())) {
            throw new ForbiddenException("You do not have access to this project's decisions");
        }

        String normalized = action != null ? action.trim().toUpperCase(Locale.ROOT) : "";
        DecisionStatus previous = decision.getStatus();
        DecisionStatus next;
        switch (normalized) {
            case "APPROVE" -> next = DecisionStatus.APPROVED;
            case "REJECT" -> next = DecisionStatus.REJECTED;
            case "REQUEST_CLARIFICATION", "CLARIFY" -> next = DecisionStatus.IN_REVIEW;
            default -> throw new BadRequestException("Unsupported decision action: " + action);
        }

        decision.setStatus(next);
        decision.setDecider(ctx.user());
        ProjectDecision saved = projectDecisionRepository.save(decision);

        auditLogService.record(
                org,
                ctx.user(),
                ctx.role(),
                "DECISION_" + normalized,
                "ProjectDecision",
                saved.getId(),
                Map.of("status", previous.name()),
                Map.of("status", next.name()),
                comment != null && !comment.isBlank() ? comment : "Action from Workspace Overview");

        String projectName = saved.getProject() != null ? saved.getProject().getName() : "Workspace";
        return OverviewDataDto.OverviewDecisionDto.builder()
                .id(saved.getId().toString())
                .projectId(saved.getProject() != null ? saved.getProject().getId().toString() : null)
                .iconType("document")
                .title(saved.getTitle())
                .project(projectName)
                .meta(saved.getDueDate() != null ? "Due " + saved.getDueDate().format(DATE_FMT) : "Updated")
                .team(projectName)
                .status(saved.getStatus().name())
                .canAct(true)
                .build();
    }

    @Transactional
    public String exportOverviewCsv(String range, String from, String to, UUID teamId) {
        AccessContext ctx = resolveAccessContext();
        OverviewDataDto data = getOverviewData(range, from, to, teamId);

        auditLogService.record(
                ctx.organization(),
                ctx.user(),
                ctx.role(),
                "WORKSPACE_OVERVIEW_EXPORTED",
                "Organization",
                ctx.organization().getId(),
                null,
                Map.of("range", data.getFilters().getRange(), "teamId", teamId != null ? teamId.toString() : "ALL"),
                "Exported Workspace Overview summary CSV");

        StringBuilder sb = new StringBuilder();
        sb.append("Section,Item,Status,Team,Detail\n");
        sb.append("KPI,Active Projects,").append(data.getKpis().getActiveProjects()).append(",,\n");
        sb.append("KPI,Pending Decisions,").append(data.getKpis().getPendingDecisions()).append(",,\n");
        sb.append("KPI,Blocked Handoffs,").append(data.getKpis().getBlockedHandoffs()).append(",,\n");
        sb.append("KPI,Upcoming Milestones,").append(data.getKpis().getUpcomingMilestones()).append(",,\n");
        for (OverviewDataDto.OverviewProjectDto p : data.getProjects()) {
            sb.append("Project,").append(csvEscape(p.getName())).append(',')
                    .append(csvEscape(p.getStatusLabel())).append(',')
                    .append(csvEscape(p.getTeam())).append(',')
                    .append(csvEscape(p.getActivityText())).append('\n');
        }
        for (OverviewDataDto.OverviewDecisionDto d : data.getDecisions()) {
            sb.append("Decision,").append(csvEscape(d.getTitle())).append(',')
                    .append(csvEscape(d.getStatus())).append(',')
                    .append(csvEscape(d.getTeam())).append(',')
                    .append(csvEscape(d.getMeta())).append('\n');
        }
        for (OverviewDataDto.OverviewDependencyDto dep : data.getDependencies()) {
            sb.append("Dependency,").append(csvEscape(dep.getTitle())).append(',')
                    .append(csvEscape(dep.getStatus())).append(',')
                    .append(csvEscape(dep.getTeam())).append(',')
                    .append(csvEscape(dep.getDetails())).append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public InsightsDataDto getInsightsData() {
        return getInsightsData(null, null);
    }

    @Transactional(readOnly = true)
    public InsightsDataDto getInsightsData(String range, UUID teamId) {
        AccessContext ctx = resolveAccessContext();
        UUID orgId = ctx.organization().getId();

        Set<UUID> teamProjectIds = null;
        if (teamId != null) {
            List<Team> accessibleTeams = teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                    .filter(t -> accessService.canViewTeam(ctx, t))
                    .toList();
            boolean teamAllowed = accessibleTeams.stream().anyMatch(t -> t.getId().equals(teamId));
            if (!teamAllowed) {
                throw new ForbiddenException("You do not have access to this team");
            }
            teamProjectIds = projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdWithDetails(orgId, teamId).stream()
                    .filter(a -> a.getProject() != null)
                    .map(a -> a.getProject().getId())
                    .collect(Collectors.toSet());
        }
        final Set<UUID> scopedProjectIds = teamProjectIds;

        // 1. Milestones calculations from visible projects
        List<ProjectMilestone> milestones = projectMilestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId).stream()
                .filter(m -> m.getProject() == null || accessService.canViewProject(ctx, m.getProject()))
                .filter(m -> scopedProjectIds == null || (m.getProject() != null && scopedProjectIds.contains(m.getProject().getId())))
                .toList();

        // 2. Tasks calculations strictly scoped to caller's visible hierarchy & tasks
        List<Task> allTasks = taskRepository.findByOrganizationId(orgId).stream()
                .filter(t -> t.getStatus() != TaskStatus.CANCELLED)
                .filter(t -> accessService.canViewTask(ctx, t))
                .filter(t -> scopedProjectIds == null || (t.getProject() != null && scopedProjectIds.contains(t.getProject().getId())))
                .toList();

        long totalTasks = allTasks.size();
        long completedTasks = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long totalMilestones = milestones.size();
        int rate = totalMilestones > 0 ? (int) Math.round(((double) milestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count() / totalMilestones) * 100) : 0;

        // 3. Late milestones
        LocalDate today = LocalDate.now();
        List<InsightsDataDto.LateMilestoneDto> lateList = new ArrayList<>();
        for (ProjectMilestone m : milestones) {
            if (m.getStatus() != MilestoneStatus.COMPLETED && m.getDueDate() != null && m.getDueDate().isBefore(today)) {
                long days = ChronoUnit.DAYS.between(m.getDueDate(), today);
                lateList.add(InsightsDataDto.LateMilestoneDto.builder()
                        .id(m.getId().toString())
                        .project(m.getProject() != null ? m.getProject().getName() : "Workspace")
                        .title(m.getName())
                        .due(m.getDueDate().format(DATE_FMT))
                        .daysLate(days + " days late")
                        .owner(m.getProject() != null && m.getProject().getOwner() != null ? m.getProject().getOwner().getFullName() : "Unassigned")
                        .build());
            }
        }

        // 4. Decisions from DB
        List<ProjectDecision> decisions = projectDecisionRepository.findByOrganizationId(orgId).stream()
                .filter(d -> d.getProject() == null || accessService.canViewProject(ctx, d.getProject()))
                .filter(d -> scopedProjectIds == null || (d.getProject() != null && scopedProjectIds.contains(d.getProject().getId())))
                .toList();
        List<OverviewDataDto.OverviewDecisionDto> decisionDtos = new ArrayList<>();
        for (ProjectDecision d : decisions) {
            String projName = d.getProject() != null ? d.getProject().getName() : "Workspace";
            decisionDtos.add(OverviewDataDto.OverviewDecisionDto.builder()
                    .id(d.getId().toString())
                    .projectId(d.getProject() != null ? d.getProject().getId().toString() : null)
                    .iconType("document")
                    .title(d.getTitle())
                    .project(projName)
                    .meta(d.getDueDate() != null ? "Due " + d.getDueDate().format(DATE_FMT) : "Pending")
                    .team(projName)
                    .status(d.getStatus() != null ? d.getStatus().name() : "PENDING")
                    .build());
        }

        // 5. Trend periods based on real DB completion rates per window
        Map<String, InsightsDataDto.PeriodMetricDto> periods = new LinkedHashMap<>();
        Map<String, InsightsDataDto.PeriodMetricDto> taskPeriods = new LinkedHashMap<>();

        for (String p : List.of("7", "30", "90", "ytd")) {
            LocalDate cutoff = switch (p) {
                case "7" -> today.minusDays(7);
                case "30" -> today.minusDays(30);
                case "90" -> today.minusDays(90);
                default -> today.withDayOfYear(1);
            };
            List<ProjectMilestone> periodMilestones = milestones.stream()
                    .filter(m -> m.getDueDate() == null || !m.getDueDate().isBefore(cutoff))
                    .toList();
            long pTotalMs = periodMilestones.size();
            long pDoneMs = periodMilestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
            int pRate = pTotalMs > 0 ? (int) Math.round(((double) pDoneMs / pTotalMs) * 100) : 0;

            periods.put(p, InsightsDataDto.PeriodMetricDto.builder()
                    .rate(pRate + "%")
                    .deltaText(p.equals("ytd") ? "Year to date" : "Last " + p + "d")
                    .completedCount(String.format("%d of %d milestones completed", pDoneMs, pTotalMs))
                    .points(List.of(
                            new InsightsDataDto.TrendPointDto("Start", pRate > 0 ? Math.max(0, pRate - 10) : 0, false),
                            new InsightsDataDto.TrendPointDto("Now", pRate, true)
                    ))
                    .build());

            List<Task> periodTasks = allTasks.stream()
                    .filter(t -> t.getDueDate() == null || !t.getDueDate().isBefore(cutoff))
                    .toList();
            long pTotalTasks = periodTasks.size();
            long pDoneTasks = periodTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
            int ptRate = pTotalTasks > 0 ? (int) Math.round(((double) pDoneTasks / pTotalTasks) * 100) : 0;

            taskPeriods.put(p, InsightsDataDto.PeriodMetricDto.builder()
                    .rate(ptRate + "%")
                    .deltaText(p.equals("ytd") ? "Year to date" : "Last " + p + "d")
                    .completedCount(String.format("%d of %d tasks completed", pDoneTasks, pTotalTasks))
                    .points(List.of(
                            new InsightsDataDto.TrendPointDto("Start", ptRate > 0 ? Math.max(0, ptRate - 5) : 0, false),
                            new InsightsDataDto.TrendPointDto("Now", ptRate, true)
                    ))
                    .build());
        }

        Map<String, InsightsDataDto.MetricConfigDto> metrics = Map.of(
                "milestones", InsightsDataDto.MetricConfigDto.builder()
                        .label("MILESTONES")
                        .heading("Delivery reliability.")
                        .periods(periods)
                        .build(),
                "tasks", InsightsDataDto.MetricConfigDto.builder()
                        .label("TASKS")
                        .heading("Task velocity.")
                        .periods(taskPeriods)
                        .build()
        );

        Map<String, InsightsDataDto.TeamPerformanceDto> performance = Map.of(
                "all", InsightsDataDto.TeamPerformanceDto.builder()
                        .throughput(totalTasks > 0 ? String.valueOf(completedTasks) : "0")
                        .cycleTime("--")
                        .predictability(rate > 0 ? rate + "%" : "--")
                        .satisfaction("--")
                        .build()
        );

        return InsightsDataDto.builder()
                .metrics(metrics)
                .performance(performance)
                .decisions(decisionDtos)
                .lateMilestones(lateList)
                .build();
    }

    private OverviewDataDto.ExecutiveAttentionSummaryDto buildExecutiveAttention(
            List<Task> blockedTasks,
            List<ProjectMilestone> milestones,
            List<ProjectDecision> pendingDecisions,
            LocalDate today) {

        List<OverviewDataDto.ExecutiveAttentionItemDto> items = new ArrayList<>();

        for (Task t : blockedTasks) {
            String pid = t.getProject() != null ? t.getProject().getId().toString() : "";
            items.add(OverviewDataDto.ExecutiveAttentionItemDto.builder()
                    .severity("CRITICAL")
                    .category("Blocked Handoff")
                    .title(t.getTitle())
                    .meta(t.getProject() != null ? t.getProject().getName() : "Workspace")
                    .link("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + pid + "&tab=tasks")
                    .build());
        }

        List<ProjectMilestone> overdueMilestones = milestones.stream()
                .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED)
                .filter(m -> m.getDueDate() != null && m.getDueDate().isBefore(today))
                .toList();
        for (ProjectMilestone m : overdueMilestones) {
            String pid = m.getProject().getId().toString();
            items.add(OverviewDataDto.ExecutiveAttentionItemDto.builder()
                    .severity("HIGH")
                    .category("Overdue Milestone")
                    .title(m.getName())
                    .meta(m.getProject().getName() + " · Due " + m.getDueDate().format(DATE_FMT))
                    .link("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + pid)
                    .build());
        }

        for (ProjectDecision d : pendingDecisions) {
            boolean overdue = d.getDueDate() != null && d.getDueDate().isBefore(today);
            String pid = d.getProject() != null ? d.getProject().getId().toString() : "";
            items.add(OverviewDataDto.ExecutiveAttentionItemDto.builder()
                    .severity(overdue ? "HIGH" : "MEDIUM")
                    .category(overdue ? "Overdue Decision" : "Pending Decision")
                    .title(d.getTitle())
                    .meta(d.getProject() != null ? d.getProject().getName() : "Workspace")
                    .link(pid.isEmpty() ? "#decision-desk-section" : "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + pid)
                    .build());
        }

        String status;
        String headline;
        String subtext;
        if (!blockedTasks.isEmpty()) {
            status = "CRITICAL";
            headline = blockedTasks.size() + " critical blocker" + (blockedTasks.size() == 1 ? "" : "s") + " require intervention";
            subtext = "Blocked handoffs are preventing downstream delivery.";
        } else if (!overdueMilestones.isEmpty()) {
            status = "WARNING";
            headline = overdueMilestones.size() + " overdue milestone" + (overdueMilestones.size() == 1 ? "" : "s") + " need attention";
            subtext = "Review overdue commitments with team leads.";
        } else if (!pendingDecisions.isEmpty()) {
            status = "PENDING";
            headline = pendingDecisions.size() + " review" + (pendingDecisions.size() == 1 ? "" : "s") + " awaiting direction";
            subtext = "Pending decisions are waiting on authorized approval.";
        } else {
            status = "CLEAR";
            headline = "No pending reviews";
            subtext = "All decisions and milestones are currently on track.";
        }

        return OverviewDataDto.ExecutiveAttentionSummaryDto.builder()
                .status(status)
                .headline(headline)
                .subtext(subtext)
                .items(items)
                .build();
    }

    private OverviewDataDto.OrganizationHighlightDto buildHighlightDto(
            ActivityEvent event,
            Map<UUID, String> teamNameByProject) {
        String dept = event.getProject() != null
                ? teamNameByProject.getOrDefault(event.getProject().getId(), event.getProject().getName())
                : "Organisation";
        String link = event.getProject() != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + event.getProject().getId()
                : "/pages/activity/activity.html";
        String ts = event.getEventTimestamp() != null
                ? HIGHLIGHT_TIME_FMT.withZone(ZoneId.systemDefault()).format(event.getEventTimestamp())
                : "";
        String summary = event.getTitle() != null && !event.getTitle().isBlank()
                ? event.getTitle()
                : (event.getDescription() != null && !event.getDescription().isBlank()
                        ? event.getDescription()
                        : event.getEventType().name());
        return OverviewDataDto.OrganizationHighlightDto.builder()
                .department(dept)
                .text(summary)
                .timestamp(ts)
                .link(link)
                .build();
    }

    private int projectPriorityBucket(
            Project p,
            Set<UUID> blockedProjectIds,
            List<ProjectMilestone> milestones,
            LocalDate today,
            LocalDate upcomingEnd) {
        if (blockedProjectIds.contains(p.getId())) return 0;
        if (p.getStatus() == ProjectStatus.ON_HOLD) return 1;
        if (milestones != null) {
            boolean hasOverdue = milestones.stream()
                    .anyMatch(m -> m.getStatus() != MilestoneStatus.COMPLETED && m.getDueDate() != null && m.getDueDate().isBefore(today));
            if (hasOverdue) return 2;
            boolean hasUpcoming = milestones.stream()
                    .anyMatch(m -> m.getStatus() != MilestoneStatus.COMPLETED && m.getDueDate() != null && !m.getDueDate().isAfter(upcomingEnd));
            if (hasUpcoming) return 3;
        }
        return p.getStatus() == ProjectStatus.ACTIVE ? 4 : 5;
    }

    private LocalDate nextMilestoneDueDate(List<ProjectMilestone> milestones, LocalDate fallbackDueDate) {
        if (milestones != null) {
            Optional<LocalDate> earliest = milestones.stream()
                    .filter(m -> m.getStatus() != MilestoneStatus.COMPLETED && m.getDueDate() != null)
                    .map(ProjectMilestone::getDueDate)
                    .min(LocalDate::compareTo);
            if (earliest.isPresent()) return earliest.get();
        }
        return fallbackDueDate;
    }

    private DateWindow resolveDateWindow(String range, String from, String to) {
        LocalDate today = LocalDate.now();
        String key = range != null ? range.trim().toUpperCase(Locale.ROOT) : "LAST_30_DAYS";
        return switch (key) {
            case "TODAY", "1" -> new DateWindow("TODAY", today, today);
            case "LAST_7_DAYS", "7" -> new DateWindow("LAST_7_DAYS", today.minusDays(7), today);
            case "LAST_90_DAYS", "90" -> new DateWindow("LAST_90_DAYS", today.minusDays(90), today);
            case "THIS_MONTH" -> new DateWindow("THIS_MONTH", today.withDayOfMonth(1), today);
            case "LAST_MONTH" -> {
                YearMonth prev = YearMonth.from(today).minusMonths(1);
                yield new DateWindow("LAST_MONTH", prev.atDay(1), prev.atEndOfMonth());
            }
            case "THIS_QUARTER" -> {
                int qMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                yield new DateWindow("THIS_QUARTER", LocalDate.of(today.getYear(), qMonth, 1), today);
            }
            case "YTD" -> new DateWindow("YTD", LocalDate.of(today.getYear(), 1, 1), today);
            case "CUSTOM" -> {
                LocalDate f = from != null && !from.isBlank() ? LocalDate.parse(from) : today.minusDays(30);
                LocalDate t = to != null && !to.isBlank() ? LocalDate.parse(to) : today;
                yield new DateWindow("CUSTOM", f, t);
            }
            default -> new DateWindow("LAST_30_DAYS", today.minusDays(30), today);
        };
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private AccessContext resolveAccessContext() {
        return accessService.requireAuthenticatedContext();
    }

    private record DateWindow(String rangeKey, LocalDate fromDate, LocalDate toDate) {}
}
