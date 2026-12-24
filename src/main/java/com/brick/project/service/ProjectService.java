package com.brick.project.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.team.dto.TeamDto;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamActivity;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamActivityRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.dto.*;
import com.brick.project.entity.*;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.health.ProjectHealthService;
import com.brick.project.health.dto.ProjectHealthResponseDto;
import com.brick.project.repository.*;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskLinkedDocumentRepository;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProjectService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ON_HOLD = "ON_HOLD";
    private static final String STATUS_BLOCKED = "BLOCKED";
    private static final String STATUS_LABEL_ACTIVE = "Active";

    private static final String HEALTH_AT_RISK = "AT_RISK";
    private static final String HEALTH_ON_TRACK = "ON_TRACK";

    private static final String PRIORITY_MEDIUM = "MEDIUM";
    private static final String PRIORITY_LABEL_MEDIUM = "Medium";
    private static final String PROJECT_TYPE_GENERAL = "General";

    private static final String DEFAULT_PROJECT_NAME = "No Project Selected";
    private static final String DEFAULT_WORKSPACE_NAME = "Workspace";
    private static final String DEFAULT_TEAM_NAME = "Workspace";
    private static final String DEFAULT_DUE_DATE = "";
    private static final String BREADCRUMB_PROJECTS_PREFIX = "PROJECTS / ";
    private static final String REGEX_LINE_BREAK = "\\r?\\n";

    private static final String COLOR_GREEN = "green";
    private static final String COLOR_AMBER = "amber";

    private static final String DATE_PATTERN_D_MMM_YYYY = "d MMM yyyy";
    private static final DateTimeFormatter DATE_FMT_D_MMM_YYYY = DateTimeFormatter.ofPattern(DATE_PATTERN_D_MMM_YYYY);
    private static final DateTimeFormatter DATE_FMT_DD_MMM = DateTimeFormatter.ofPattern("dd MMM");
    private static final DateTimeFormatter DATE_FMT_D_MMM = DateTimeFormatter.ofPattern("d MMM");

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final ProjectSpecificationRepository projectSpecificationRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final ProjectDocumentRepository projectDocumentRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final ActivityEventRepository activityEventRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final UserPinnedProjectRepository userPinnedProjectRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TeamActivityRepository teamActivityRepository;
    private final TaskLinkedDocumentRepository taskLinkedDocumentRepository;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final DeadlineReminderService deadlineReminderService;
    private final ProjectActivityRecorder projectActivityRecorder;
    private final ProjectStatusHistoryRepository projectStatusHistoryRepository;
    private final ProjectDocumentResourceRepository projectDocumentResourceRepository;
    private final ProjectDocumentCommentRepository projectDocumentCommentRepository;
    private final ProjectDocumentHistoryRepository projectDocumentHistoryRepository;

    @Autowired(required = false)
    private ProjectHealthService projectHealthService;

    @Autowired(required = false)
    private ChecklistRepository checklistRepository;

    public ProjectService(ProjectRepository projectRepository,
            UserRepository userRepository,
            ProjectMilestoneRepository projectMilestoneRepository,
            ProjectSpecificationRepository projectSpecificationRepository,
            ProjectDecisionRepository projectDecisionRepository,
            ProjectDocumentRepository projectDocumentRepository,
            ProjectMemberRepository projectMemberRepository,
            TaskRepository taskRepository,
            ActivityEventRepository activityEventRepository,
            OrganizationMembershipRepository organizationMembershipRepository,
            UserPinnedProjectRepository userPinnedProjectRepository,
            DepartmentRepository departmentRepository,
            EmployeeRepository employeeRepository,
            TeamRepository teamRepository,
            TeamMemberRepository teamMemberRepository,
            ProjectTeamAssignmentRepository projectTeamAssignmentRepository,
            TeamActivityRepository teamActivityRepository,
            TaskLinkedDocumentRepository taskLinkedDocumentRepository,
            OrganizationAccessService accessService,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            DeadlineReminderService deadlineReminderService,
            ProjectActivityRecorder projectActivityRecorder,
            ProjectStatusHistoryRepository projectStatusHistoryRepository,
            ProjectDocumentResourceRepository projectDocumentResourceRepository,
            ProjectDocumentCommentRepository projectDocumentCommentRepository,
            ProjectDocumentHistoryRepository projectDocumentHistoryRepository) {
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.projectMilestoneRepository = projectMilestoneRepository;
        this.projectSpecificationRepository = projectSpecificationRepository;
        this.projectDecisionRepository = projectDecisionRepository;
        this.projectDocumentResourceRepository = projectDocumentResourceRepository;
        this.projectDocumentCommentRepository = projectDocumentCommentRepository;
        this.projectDocumentHistoryRepository = projectDocumentHistoryRepository;
        this.projectDocumentRepository = projectDocumentRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.taskRepository = taskRepository;
        this.activityEventRepository = activityEventRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.userPinnedProjectRepository = userPinnedProjectRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.projectTeamAssignmentRepository = projectTeamAssignmentRepository;
        this.teamActivityRepository = teamActivityRepository;
        this.taskLinkedDocumentRepository = taskLinkedDocumentRepository;
        this.accessService = accessService;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
        this.deadlineReminderService = deadlineReminderService;
        this.projectActivityRecorder = projectActivityRecorder;
        this.projectStatusHistoryRepository = projectStatusHistoryRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectItemDto> listAccessibleProjects() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(organization.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<ProjectItemDto> result = new ArrayList<>();
        int idx = 1;
        for (Project p : allProjects) {
            result.add(toProjectItemDto(p, String.format("%02d", idx++)));
        }
        return result;
    }

    @Transactional
    public ProjectDashboardDto getProjectDashboardData() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();

        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(organization.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        LocalDate today = LocalDate.now(ZoneId.systemDefault());

        long totalCount = allProjects.size();
        long activeCount = allProjects.stream().filter(p -> p.getStatus() == ProjectStatus.ACTIVE).count();
        long atRiskCount = allProjects.stream().filter(p -> HEALTH_AT_RISK.equalsIgnoreCase(p.getHealth())).count();
        long dueSoonCount = countDueSoonProjects(allProjects, today);

        List<ProjectItemDto> projectDtos = new ArrayList<>();
        List<DecisionItemDto> decisions = new ArrayList<>();
        List<ProjectAttentionDto> attention = new ArrayList<>();
        List<UpcomingMilestoneDto> milestones = new ArrayList<>();

        Map<UUID, String> deptNamesById = new HashMap<>();
        departmentRepository.findByOrganizationIdOrderBySortOrderAsc(organization.getId())
                .forEach(d -> deptNamesById.put(d.getId(), d.getName()));

        int pIdx = 1;
        for (Project p : allProjects) {
            projectDtos.add(buildProjectItemDto(p, pIdx++, deptNamesById));
            collectPendingDecisions(p, decisions);
            collectBlockerAttention(p, attention);
            collectUpcomingMilestones(p, milestones);
        }

        ProjectItemDto featured = projectDtos.isEmpty() ? null : projectDtos.get(0);

        return ProjectDashboardDto.builder()
                .workspaceBreadcrumb("YOUR WORKSPACE / 02")
                .currentDateLabel(computeFormattedDate(today))
                .totalProjects(totalCount)
                .activeCount(activeCount)
                .atRiskCount(atRiskCount)
                .dueSoonCount(dueSoonCount)
                .featuredProject(featured)
                .projects(projectDtos)
                .decisionsRequired(decisions)
                .projectAttention(attention)
                .upcomingMilestones(milestones)
                .build();
    }

    private String computeFormattedDate(LocalDate today) {
        String dayOfWeek = today.getDayOfWeek().name().substring(0, 3);
        String month = today.getMonth().name().substring(0, 3);
        String year = String.valueOf(today.getYear());
        String dayNum = String.format("%02d", today.getDayOfMonth());
        return dayOfWeek + ", " + dayNum + " " + month + " " + year;
    }

    private long countDueSoonProjects(List<Project> allProjects, LocalDate today) {
        LocalDate nextWeek = today.plusDays(7);
        return allProjects.stream()
                .filter(p -> p.getDueDate() != null
                        && !p.getDueDate().isBefore(today)
                        && p.getDueDate().isBefore(nextWeek)
                        && p.getStatus() != ProjectStatus.COMPLETED)
                .count();
    }

    private ProjectItemDto buildProjectItemDto(Project p, int index, Map<UUID, String> deptNamesById) {
        String stat = p.getStatus() != null ? p.getStatus().name() : STATUS_ACTIVE;
        String statLbl = formatProjectStatusLabel(p.getStatus());
        String dueLbl = p.getDueDate() != null
                ? "Due " + p.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : "Upcoming";
        String health = p.getHealth() != null ? p.getHealth() : HEALTH_ON_TRACK;
        String healthLbl = health.replace("_", " ");
        String healthDot = HEALTH_AT_RISK.equalsIgnoreCase(health) ? "red" : COLOR_GREEN;

        List<ProjectMilestone> pMilestones = projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(p.getId());
        long completedM = pMilestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
        String mLabel = pMilestones.isEmpty() ? "0 milestones" : String.format("%02d/%02d", completedM, pMilestones.size());

        List<Task> pTasks = taskRepository.findByProjectIdWithDetails(p.getId());
        long blockers = pTasks.stream().filter(t -> t != null && t.isBlocked() && t.getStatus() != TaskStatus.CANCELLED).count();

        boolean isPersonal = p.getOrganization() != null
                && "PERSONAL".equalsIgnoreCase(p.getOrganization().getAccountType());
        String ownerName = p.getOwner() != null ? p.getOwner().getFullName() : (isPersonal ? "You" : "Team");
        String initials = computeInitials(ownerName, "TM");
        String deptName = (!isPersonal && p.getDepartmentId() != null) ? deptNamesById.get(p.getDepartmentId()) : null;

        return ProjectItemDto.builder()
                .id(p.getId().toString())
                .indexNum(String.format("%02d", index))
                .name(p.getName())
                .description(p.getDescription() != null ? p.getDescription() : "Project workspace")
                .status(stat)
                .statusLabel(statLbl)
                .statusDotColor(resolveProjectStatusDotColor(stat))
                .health(health)
                .healthLabel(healthLbl)
                .healthDotColor(healthDot)
                .team(isPersonal ? null : (p.getTeamName() != null && !p.getTeamName().isBlank() ? p.getTeamName() : ownerName))
                .teamId(isPersonal ? null : (p.getTeamId() != null ? p.getTeamId().toString() : null))
                .departmentId(isPersonal ? null : (p.getDepartmentId() != null ? p.getDepartmentId().toString() : null))
                .departmentName(deptName)
                .visibilityScope(p.getVisibilityScope())
                .dueDate(dueLbl)
                .priority(p.getPriority() != null ? p.getPriority() : PRIORITY_LABEL_MEDIUM)
                .milestonesLabel(mLabel)
                .milestonesCompleted((int) completedM)
                .milestonesTotal(pMilestones.size())
                .blockersCount((int) blockers)
                .avatars(List.of(initials))
                .avatarOverflow("")
                .build();
    }

    private void collectPendingDecisions(Project p, List<DecisionItemDto> decisions) {
        if (decisions.size() >= 5) {
            return;
        }
        List<ProjectDecision> pDecisions = projectDecisionRepository.findByProjectIdWithDecider(p.getId());
        for (ProjectDecision d : pDecisions) {
            if (d.getStatus() == DecisionStatus.PENDING) {
                String subTitle = d.getSubTitle() != null ? d.getSubTitle() : "Review required";
                String dueStr = d.getDueDate() != null
                        ? "Due " + d.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                        : "Pending";
                decisions.add(DecisionItemDto.builder()
                        .id(d.getId().toString())
                        .projectTag(p.getName().toUpperCase(Locale.ROOT))
                        .title(d.getTitle())
                        .subTitle(subTitle)
                        .dueDate(dueStr)
                        .indicatorColor(COLOR_AMBER)
                        .hasAction(true)
                        .actionLabel("Review →")
                        .build());
                if (decisions.size() >= 5) {
                    break;
                }
            }
        }
    }

    private void collectBlockerAttention(Project p, List<ProjectAttentionDto> attention) {
        if (attention.size() >= 5) {
            return;
        }
        List<Task> pTasks = taskRepository.findByProjectIdWithDetails(p.getId());
        long blockers = pTasks.stream().filter(t -> t != null && t.isBlocked() && t.getStatus() != TaskStatus.CANCELLED).count();
        if (blockers > 0) {
            String metaLabel = blockers + (blockers == 1 ? " blocker" : " blockers");
            String dateLabel = p.getDueDate() != null
                    ? "Due " + p.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                    : STATUS_LABEL_ACTIVE;
            attention.add(ProjectAttentionDto.builder()
                    .id("att-" + p.getId().toString().substring(0, 4))
                    .indexNum(String.format("%02d", attention.size() + 1))
                    .statusType(STATUS_BLOCKED)
                    .statusDot("red")
                    .metaLabel(metaLabel)
                    .projectName(p.getName())
                    .detail(blockers + " blockers require input")
                    .dateLabel(dateLabel)
                    .build());
        }
    }

    private void collectUpcomingMilestones(Project p, List<UpcomingMilestoneDto> milestones) {
        if (milestones.size() >= 5) {
            return;
        }
        List<ProjectMilestone> pMilestones = projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(p.getId());
        for (ProjectMilestone m : pMilestones) {
            if (m.getStatus() != MilestoneStatus.COMPLETED) {
                String mDate = m.getDueDate() != null
                        ? m.getDueDate().format(DATE_FMT_DD_MMM).toUpperCase(Locale.ROOT)
                        : "TBD";
                String dotColor = m.getStatus() == MilestoneStatus.CURRENT ? COLOR_GREEN : COLOR_AMBER;
                milestones.add(UpcomingMilestoneDto.builder()
                        .id(m.getId().toString())
                        .dateDayMonth(mDate)
                        .dotColor(dotColor)
                        .title(p.getName())
                        .subTitle(m.getName())
                        .build());
                if (milestones.size() >= 5) {
                    break;
                }
            }
        }
    }

    private String computeInitials(String fullName, String fallback) {
        if (fullName == null || fullName.isBlank()) {
            return fallback;
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length > 1) {
            return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
        }
        return fullName.substring(0, Math.min(2, fullName.length())).toUpperCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public ProjectOptionsDto getProjectOptions() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        boolean isPersonal = organization != null && "PERSONAL".equalsIgnoreCase(organization.getAccountType());

        List<OrganizationMembership> memberships = organizationMembershipRepository
                .findByOrganizationIdAndStatusWithUser(organization.getId(), MembershipStatus.ACTIVE);

        List<ProjectOptionsDto.OwnerOptionDto> collaboratorUserDtos = memberships.stream()
                .filter(m -> m.getUser() != null)
                .map(m -> {
                    User u = m.getUser();
                    String fullName = u.getFullName() != null ? u.getFullName() : "Member";
                    return ProjectOptionsDto.OwnerOptionDto.builder()
                            .id(u.getId())
                            .name(fullName)
                            .email(u.getEmail())
                            .role(isPersonal ? null : (m.getRole() != null ? m.getRole().name() : "MEMBER"))
                            .initials(computeInitials(fullName, "TM"))
                            .build();
                })
                .toList();

        List<ProjectOptionsDto.OwnerOptionDto> ownerDtos = memberships.stream()
                .filter(m -> m.getUser() != null && accessService.canViewUserInHierarchy(ctx, m.getUser()))
                .map(m -> {
                    User u = m.getUser();
                    String fullName = u.getFullName() != null ? u.getFullName() : "Member";
                    return ProjectOptionsDto.OwnerOptionDto.builder()
                            .id(u.getId())
                            .name(fullName)
                            .email(u.getEmail())
                            .role(isPersonal ? null : (m.getRole() != null ? m.getRole().name() : "MEMBER"))
                            .initials(computeInitials(fullName, "TM"))
                            .build();
                })
                .toList();

        List<ProjectOptionsDto.DepartmentOptionDto> deptDtos = List.of();
        List<ProjectOptionsDto.TeamOptionDto> teamDtos = List.of();
        List<ProjectOptionsDto.TeamOptionDto> allActiveTeamDtos = List.of();
        if (!isPersonal) {
            List<Department> departments = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(organization.getId())
                    .stream()
                    .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                    .filter(d -> accessService.canViewDepartment(ctx, d))
                    .toList();

            deptDtos = departments.stream()
                    .map(d -> ProjectOptionsDto.DepartmentOptionDto.builder()
                            .id(d.getId())
                            .code(d.getDepartmentCode())
                            .name(d.getName())
                            .headUserId(d.getHeadEmployee() != null && d.getHeadEmployee().getUser() != null
                                    ? d.getHeadEmployee().getUser().getId()
                                    : (d.getDepartmentHead() != null ? d.getDepartmentHead().getId() : null))
                            .headName(d.getHeadEmployee() != null
                                    ? d.getHeadEmployee().getFullName()
                                    : (d.getDepartmentHead() != null ? d.getDepartmentHead().getFullName() : null))
                            .assignable(accessService.canAssignProjectToScope(ctx, d, null))
                            .build())
                    .toList();

            List<Team> orgTeams = teamRepository.findByOrganizationIdWithDetails(organization.getId());
            List<Team> visibleTeams = orgTeams.stream()
                    .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                    .filter(t -> accessService.canViewTeam(ctx, t))
                    .toList();

            teamDtos = new ArrayList<>();
            addTeamOptionsFromTeams(visibleTeams, teamDtos);

            allActiveTeamDtos = new ArrayList<>();
            addTeamOptionsFromTeams(orgTeams, allActiveTeamDtos);
        }

        List<String> clients = projectRepository.findByOrganizationIdWithDetails(organization.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .map(Project::getClientName)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .toList();

        return ProjectOptionsDto.builder()
                .owners(ownerDtos)
                .departments(deptDtos)
                .teams(teamDtos)
                .allActiveTeams(allActiveTeamDtos)
                .collaboratorUsers(collaboratorUserDtos)
                .clients(clients)
                .statuses(List.of(STATUS_ACTIVE, STATUS_ON_HOLD, "COMPLETED", "CANCELLED"))
                .priorities(List.of("HIGH", PRIORITY_MEDIUM, "LOW", "URGENT", "High", PRIORITY_LABEL_MEDIUM, "Low", "Urgent"))
                .healthOptions(List.of(HEALTH_ON_TRACK, HEALTH_AT_RISK, "DELAYED"))
                .projectTypes(List.of("Design", "Development", "Engineering", "Marketing", "Internal", "Client Project", "Operations", "Research", "Other"))
                .visibilityOptions(List.of("TEAM_RESTRICTED"))
                .build();
    }

    private void addTeamOptionsFromTeams(List<Team> teams, List<ProjectOptionsDto.TeamOptionDto> teamDtos) {
        if (teams == null) {
            return;
        }
        for (Team t : teams) {
            if (!STATUS_ACTIVE.equalsIgnoreCase(t.getStatus())) {
                continue;
            }
            List<TeamMember> tMembers = teamMemberRepository.findByTeamIdWithEmployee(t.getId());
            List<ProjectOptionsDto.TeamMemberOptionDto> memberDtos = tMembers.stream()
                    .map(this::mapTeamMemberToDto)
                    .toList();

            UUID headUserId = resolveTeamLeadUserId(t.getTeamLead());
            String headName = t.getTeamLead() != null ? t.getTeamLead().getFullName() : null;
            UUID deptId = t.getDepartment() != null ? t.getDepartment().getId() : null;
            String deptName = t.getDepartment() != null ? t.getDepartment().getName() : null;

            teamDtos.add(ProjectOptionsDto.TeamOptionDto.builder()
                    .id(t.getId())
                    .code(t.getCode())
                    .name(t.getName())
                    .subtitle(deptName != null ? deptName + " · " + t.getDescription() : t.getDescription())
                    .departmentId(deptId)
                    .departmentName(deptName)
                    .headUserId(headUserId)
                    .headName(headName)
                    .members(memberDtos)
                    .build());
        }
    }

    private ProjectOptionsDto.TeamMemberOptionDto mapTeamMemberToDto(TeamMember tm) {
        Employee e = tm.getEmployee();
        String role = tm.getMemberRole() != null ? tm.getMemberRole() : e.getJobTitle();
        UUID userId = (e.getUser() != null) ? e.getUser().getId() : null;
        return ProjectOptionsDto.TeamMemberOptionDto.builder()
                .id(e.getId())
                .userId(userId)
                .name(e.getFullName())
                .email(e.getEmail())
                .role(role)
                .initials(e.getInitials())
                .build();
    }

    private UUID resolveTeamLeadUserId(Employee lead) {
        if (lead == null) {
            return null;
        }
        if (lead.getUser() != null) {
            return lead.getUser().getId();
        }
        return lead.getId();
    }

    @Transactional
    public ProjectItemDto createProject(CreateProjectRequestDto req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Project name is required");
        }
        String rawDesc = req.getDescription() != null && !req.getDescription().isBlank()
                ? req.getDescription().trim()
                : (req.getGoals() != null ? req.getGoals().trim() : "");
        if (rawDesc.isBlank()) {
            throw new BadRequestException("Project description is required");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        if (!accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_PROJECTS, OrganizationAccessService.ACTION_CREATE)) {
            throw new ForbiddenException("You do not have permission to create projects");
        }
        User currentUser = ctx.user();
        User projectOwner = resolveProjectOwner(req.getOwnerId(), organization.getId());

        // New projects always start as ACTIVE regardless of any client-supplied status
        ProjectStatus status = ProjectStatus.ACTIVE;
        String health = resolveProjectHealth(req.getHealth());
        String priority = resolveProjectPriority(req.getPriority());
        String projectType = resolveProjectType(req.getCategory() != null ? req.getCategory() : req.getProjectType());

        LocalDate start = parseProjectDate(req.getStartDate(), LocalDate.now(ZoneId.systemDefault()));
        LocalDate due = parseProjectDate(req.getDueDate(), start.plusDays(30));
        if (due.isBefore(start)) {
            throw new BadRequestException("Project deadline cannot be earlier than the start date");
        }

        // Generate unique Project Code
        String projectCode = req.getProjectCode();
        if (projectCode == null || projectCode.isBlank()) {
            long totalCount = projectRepository.countByOrganizationId(organization.getId());
            projectCode = String.format("PRJ-%03d", totalCount + 1);
        }

        boolean isPersonalWorkspace = organization != null && "PERSONAL".equalsIgnoreCase(organization.getAccountType());

        // Optional Team & Department allocation — ignored for PERSONAL workspaces
        Team primaryTeam = null;
        Department resolvedDept = null;
        if (!isPersonalWorkspace) {
            UUID requestedTeamId = req.getTeamId();
            if (requestedTeamId == null && req.getTeamIds() != null && !req.getTeamIds().isEmpty()) {
                requestedTeamId = req.getTeamIds().get(0);
            }
            if (requestedTeamId != null) {
                primaryTeam = teamRepository.findByIdAndOrganizationIdWithDetails(requestedTeamId, organization.getId())
                        .orElseThrow(() -> new BadRequestException("Selected team does not exist in this organization"));
                if (!STATUS_ACTIVE.equalsIgnoreCase(primaryTeam.getStatus())) {
                    throw new BadRequestException("Cannot assign project to an archived team");
                }
            }

            resolvedDept = primaryTeam != null ? primaryTeam.getDepartment() : null;
            if (req.getDepartmentId() != null) {
                Department requestedDept = departmentRepository.findByIdAndOrganizationId(req.getDepartmentId(), organization.getId())
                        .orElseThrow(() -> new BadRequestException("Selected department does not exist in this organization"));
                if (resolvedDept != null && !Objects.equals(resolvedDept.getId(), requestedDept.getId())) {
                    throw new BadRequestException("Selected team does not belong to the selected department");
                }
                resolvedDept = requestedDept;
            }
            if (resolvedDept != null && !STATUS_ACTIVE.equalsIgnoreCase(resolvedDept.getStatus())) {
                throw new BadRequestException("Cannot assign project to an archived department");
            }
        }

        accessService.requireCanAssignProjectToScope(ctx, resolvedDept, primaryTeam);

        String teamName = isPersonalWorkspace ? null : (primaryTeam != null ? primaryTeam.getName() : "General");
        User effectiveOwner = projectOwner != null ? projectOwner : currentUser;
        User teamLead = (req.getTeamLeadId() != null)
                ? resolveOrgMemberUser(req.getTeamLeadId(), organization.getId())
                : null;
        if (teamLead == null && primaryTeam != null && primaryTeam.getTeamLead() != null && primaryTeam.getTeamLead().getUser() != null) {
            teamLead = primaryTeam.getTeamLead().getUser();
        }
        if (teamLead == null) {
            teamLead = effectiveOwner;
        }
        if (teamLead == null) {
            throw new BadRequestException("Active Project Lead is required for project creation");
        }
        if (teamLead.getStatus() != com.brick.user.entity.UserStatus.ACTIVE) {
            throw new BadRequestException("Selected Project Lead must be an active user");
        }
        if (primaryTeam != null) {
            boolean isPrimaryTeamLead = primaryTeam.getTeamLead() != null
                    && primaryTeam.getTeamLead().getUser() != null
                    && Objects.equals(primaryTeam.getTeamLead().getUser().getId(), teamLead.getId());
            UUID leadUserId = teamLead.getId();
            boolean isTeamMemberOrLead = isPrimaryTeamLead || teamMemberRepository.findByTeamIdWithEmployee(primaryTeam.getId()).stream()
                    .anyMatch(tm -> tm.getEmployee() != null && tm.getEmployee().getUser() != null
                            && Objects.equals(tm.getEmployee().getUser().getId(), leadUserId));
            if (!isTeamMemberOrLead) {
                throw new BadRequestException("Selected Team Lead must be assigned to the selected team");
            }
        }

        String visibilityScope = "TEAM_RESTRICTED";
        if (req.getVisibilityScope() != null && !req.getVisibilityScope().isBlank()) {
            String normalizedVis = req.getVisibilityScope().trim().toUpperCase(Locale.ROOT);
            if (!"TEAM_RESTRICTED".equals(normalizedVis)) {
                throw new BadRequestException("Projects must use TEAM_RESTRICTED isolation policy by default");
            }
        }

        String goals = (req.getGoals() != null && !req.getGoals().isBlank()) ? req.getGoals().trim() : rawDesc;
        String deliverables = req.getDeliverables() != null ? req.getDeliverables().trim() : "";

        Project newProject = Project.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .projectCode(projectCode)
                .name(req.getName().trim())
                .description(rawDesc)
                .goals(goals)
                .deliverables(deliverables)
                .teamId(primaryTeam != null ? primaryTeam.getId() : null)
                .departmentId(resolvedDept != null ? resolvedDept.getId() : null)
                .teamName(teamName)
                .teamLead(teamLead)
                .owner(effectiveOwner)
                .createdBy(currentUser)
                .clientName(req.getClientName() != null ? req.getClientName().trim() : null)
                .coverImageUrl(req.getCoverImageUrl() != null ? req.getCoverImageUrl().trim() : null)
                .progress(0)
                .visibilityScope(visibilityScope)
                .accessPolicy("ASSIGNED_TEAM_AND_MANAGEMENT")
                .status(status)
                .health(health)
                .priority(priority)
                .projectType(projectType)
                .startDate(start)
                .dueDate(due)
                .build();

        newProject = projectRepository.save(newProject);
        if (!isPersonalWorkspace && (primaryTeam != null || (req.getTeamIds() != null && !req.getTeamIds().isEmpty()))) {
            saveProjectTeamAssignments(newProject, primaryTeam, req.getTeamIds(), currentUser);
        }
        assignProjectMembers(newProject, req.getMemberIds(), teamLead, effectiveOwner);
        deadlineReminderService.syncProjectSchedule(newProject, null);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.PROJECT, newProject.getId(), false));
        recordProjectCreatedActivity(organization, currentUser, newProject);

        Set<UUID> notifyRecipients = new LinkedHashSet<>();
        if (teamLead != null) notifyRecipients.add(teamLead.getId());
        if (effectiveOwner != null) notifyRecipients.add(effectiveOwner.getId());
        if (primaryTeam != null) {
            for (TeamMember tm : teamMemberRepository.findByTeamIdWithEmployee(primaryTeam.getId())) {
                if (tm.getEmployee() != null && tm.getEmployee().getUser() != null) {
                    notifyRecipients.add(tm.getEmployee().getUser().getId());
                }
            }
        }
        if (currentUser != null) {
            notifyRecipients.remove(currentUser.getId());
        }
        if (!notifyRecipients.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    organization.getId(),
                    new ArrayList<>(notifyRecipients),
                    currentUser != null ? currentUser.getId() : null,
                    currentUser != null ? currentUser.getFullName() : "Workspace Admin",
                    "PROJECT_CREATED",
                    "PROJECTS",
                    "UPDATES",
                    "UPDATE",
                    priority != null ? priority : "NORMAL",
                    "Project created: " + newProject.getName(),
                    newProject.getProjectCode() != null ? newProject.getProjectCode() : "New Project",
                    null,
                    newProject.getDescription(),
                    newProject.getName(),
                    newProject.getId(),
                    "PROJECT",
                    newProject.getId(),
                    newProject.getId(),
                    null,
                    null,
                    newProject.getDueDate() != null ? newProject.getDueDate().toString() : null,
                    "Open Project",
                    "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + newProject.getId(),
                    false,
                    null,
                    null
            ));
        }

        long totalCount = projectRepository.countByOrganizationId(organization.getId());
        String indexNum = String.format("%02d", totalCount);

        return toProjectItemDto(newProject, indexNum);
    }

    @Transactional(readOnly = true)
    public List<TeamDto> getProjectTeams(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByOrganizationIdAndId(ctx.organization().getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }
        return projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId()).stream()
                .map(pta -> TeamDto.builder()
                        .id(pta.getTeam().getId())
                        .code(pta.getTeam().getCode())
                        .name(pta.getTeam().getName())
                        .departmentId(pta.getTeam().getDepartment() != null ? pta.getTeam().getDepartment().getId() : null)
                        .departmentName(pta.getTeam().getDepartment() != null ? pta.getTeam().getDepartment().getName() : null)
                        .status(pta.getTeam().getStatus())
                        .build())
                .toList();
    }

    @Transactional
    public List<TeamDto> assignProjectTeams(UUID projectId, AssignProjectTeamsRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = projectRepository.findByOrganizationIdAndId(org.getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        requireCanEditProjectSpecification(ctx, project);

        Team primaryTeam = null;
        if (req.getPrimaryTeamId() != null) {
            primaryTeam = teamRepository.findByIdAndOrganizationIdWithDetails(req.getPrimaryTeamId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Team not found in organization"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(primaryTeam.getStatus())) {
                throw new BadRequestException("Cannot assign project to an archived team");
            }
            project.setTeamId(primaryTeam.getId());
            project.setTeamName(primaryTeam.getName());
            project.setDepartmentId(primaryTeam.getDepartment() != null ? primaryTeam.getDepartment().getId() : null);
            projectRepository.save(project);
        } else if (req.getTeamIds() != null && !req.getTeamIds().isEmpty()) {
            Team firstTeam = teamRepository.findByIdAndOrganizationIdWithDetails(req.getTeamIds().get(0), org.getId())
                    .orElseThrow(() -> new BadRequestException("Assigned team not found in organization"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(firstTeam.getStatus())) {
                throw new BadRequestException("Cannot assign project to an archived team");
            }
            primaryTeam = firstTeam;
            project.setTeamId(firstTeam.getId());
            project.setTeamName(firstTeam.getName());
            project.setDepartmentId(firstTeam.getDepartment() != null ? firstTeam.getDepartment().getId() : null);
            projectRepository.save(project);
        } else {
            project.setTeamId(null);
            project.setTeamName(null);
            project.setDepartmentId(null);
            projectRepository.save(project);
        }

        projectTeamAssignmentRepository.deleteByProjectId(project.getId());
        projectTeamAssignmentRepository.flush();
        saveProjectTeamAssignments(project, primaryTeam, req.getTeamIds(), ctx.user());

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_TEAM_ASSIGNED", "PROJECT", project.getId(),
                null, Map.of("projectName", project.getName(), "teamIds", req.getTeamIds() != null ? req.getTeamIds() : List.of()), null);

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_TEAM_ASSIGNED)
                .category("EMPLOYEE")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project team updated")
                .description("Updated team assignment to " + (project.getTeamName() != null ? project.getTeamName() : "assigned teams") + ".")
                .actionText("updated project team")
                .targetTitle(project.getName())
                .subMeta(project.getName() + " / Team")
                .badgeType("EMPLOYEE")
                .dotColor("blue")
                .newValue(Map.of("Team", project.getTeamName() != null ? project.getTeamName() : "Workspace"))
                .importantOverride(true)
                .build());

        if (project.getOwner() != null) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), List.of(project.getOwner().getId()),
                    ctx.user().getId(), ctx.user().getFullName(),
                    "PROJECT_TEAM_CHANGED", "PROJECTS", "UPDATES", "UPDATE", "NORMAL",
                    "Project team updated: " + project.getName(),
                    project.getTeamName() != null ? project.getTeamName() : "Teams updated",
                    null, "Project team assignments were updated.",
                    project.getName(), project.getId(), "PROJECT", project.getId(), project.getId(),
                    null, null, null, "Open Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false, null, null
            ));
        }
        deadlineReminderService.syncProjectSchedule(project, project.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(org.getId(), SyncEntityType.PROJECT, project.getId(), false));

        return getProjectTeams(projectId);
    }

    private void saveProjectTeamAssignments(Project project, Team primaryTeam, List<UUID> extraTeamIds, User actorUser) {
        Organization org = project.getOrganization();
        Set<UUID> assignedIds = new LinkedHashSet<>();
        if (primaryTeam != null) {
            assignedIds.add(primaryTeam.getId());
        }
        if (extraTeamIds != null) {
            assignedIds.addAll(extraTeamIds);
        }
        for (UUID tid : assignedIds) {
            Team team = (primaryTeam != null && Objects.equals(primaryTeam.getId(), tid))
                    ? primaryTeam
                    : teamRepository.findByIdAndOrganizationIdWithDetails(tid, org.getId())
                    .orElseThrow(() -> new BadRequestException("Assigned team not found in organization"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
                throw new BadRequestException("Cannot assign project to archived team: " + team.getName());
            }
            boolean isPrimary = (primaryTeam != null && Objects.equals(primaryTeam.getId(), team.getId()))
                    || (primaryTeam == null && assignedIds.iterator().next().equals(team.getId()));
            projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .project(project)
                    .team(team)
                    .primary(isPrimary)
                    .assignedBy(actorUser)
                    .build());
            teamActivityRepository.save(TeamActivity.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .team(team)
                    .actorUser(actorUser)
                    .actorName(actorUser != null ? actorUser.getFullName() : "System")
                    .actionType("PROJECT_ASSIGNED")
                    .summary("Project \"" + project.getName() + "\" assigned to team \"" + team.getName() + "\"")
                    .build());
        }
    }

    private User resolveOrgMemberUser(UUID userOrEmployeeId, UUID orgId) {
        if (userOrEmployeeId == null) {
            return null;
        }
        Optional<User> directUser = userRepository.findById(userOrEmployeeId);
        if (directUser.isPresent()) {
            boolean activeMember = organizationMembershipRepository
                    .findByOrganizationIdAndUserId(orgId, userOrEmployeeId)
                    .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                    .isPresent();
            if (activeMember) {
                return directUser.get();
            }
        }
        Optional<Employee> empOpt = employeeRepository.findByIdAndOrganizationId(userOrEmployeeId, orgId);
        if (empOpt.isPresent() && empOpt.get().getUser() != null) {
            boolean activeMember = organizationMembershipRepository
                    .findByOrganizationIdAndUserId(orgId, empOpt.get().getUser().getId())
                    .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                    .isPresent();
            if (activeMember) {
                return empOpt.get().getUser();
            }
        }
        throw new BadRequestException("Selected team lead is not an active member of this organization");
    }

    private void assignProjectMembers(Project project, List<UUID> memberIds, User teamLead, User effectiveOwner) {
        UUID orgId = project.getOrganization().getId();
        Set<UUID> addedUserIds = new HashSet<>();

        if (teamLead != null) {
            projectMemberRepository.save(ProjectMember.builder()
                    .id(UUID.randomUUID())
                    .organization(project.getOrganization())
                    .project(project)
                    .user(teamLead)
                    .role("TEAM_LEAD")
                    .build());
            addedUserIds.add(teamLead.getId());
        }

        if (effectiveOwner != null && !addedUserIds.contains(effectiveOwner.getId())) {
            projectMemberRepository.save(ProjectMember.builder()
                    .id(UUID.randomUUID())
                    .organization(project.getOrganization())
                    .project(project)
                    .user(effectiveOwner)
                    .role("OWNER")
                    .build());
            addedUserIds.add(effectiveOwner.getId());
        }

        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }
        for (UUID userId : memberIds) {
            if (userId == null || addedUserIds.contains(userId)) {
                continue;
            }
            User memberUser = organizationMembershipRepository.findByOrganizationIdAndUserId(orgId, userId)
                    .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                    .map(OrganizationMembership::getUser)
                    .orElseThrow(() -> new BadRequestException("Project member is not an active member of this organization"));
            ProjectMember member = ProjectMember.builder()
                    .id(UUID.randomUUID())
                    .organization(project.getOrganization())
                    .project(project)
                    .user(memberUser)
                    .role("MEMBER")
                    .build();
            projectMemberRepository.save(member);
            addedUserIds.add(userId);
        }
    }

    private User resolveProjectOwner(UUID ownerId, UUID organizationId) {
        if (ownerId == null) {
            return null;
        }
        return organizationMembershipRepository
                .findByOrganizationIdAndUserId(organizationId, ownerId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .map(OrganizationMembership::getUser)
                .orElseThrow(() -> new BadRequestException("Selected project owner is not an active member of this organization"));
    }

    private String resolveProjectSubMeta(String projectType) {
        if (projectType != null && !projectType.isBlank()) {
            return projectType + " / Workspace";
        }
        return "Workspace / Projects";
    }

    private LocalDate parseProjectDate(String dateStr, LocalDate defaultDate) {
        if (dateStr != null && !dateStr.isBlank()) {
            try {
                return LocalDate.parse(dateStr.trim());
            } catch (java.time.format.DateTimeParseException e) {
                throw new BadRequestException("Invalid date format (expected YYYY-MM-DD): " + dateStr);
            }
        }
        return defaultDate;
    }

    private String resolveProjectHealth(String health) {
        return (health != null && !health.isBlank()) ? health.trim().toUpperCase() : HEALTH_ON_TRACK;
    }

    private String resolveProjectPriority(String priority) {
        return (priority != null && !priority.isBlank()) ? priority.trim().toUpperCase() : PRIORITY_MEDIUM;
    }

    private String resolveProjectType(String projectType) {
        return (projectType != null && !projectType.isBlank()) ? projectType.trim() : PROJECT_TYPE_GENERAL;
    }

    private void recordProjectCreatedActivity(Organization organization, User currentUser, Project newProject) {
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(newProject)
                .actor(currentUser)
                .eventType(ActivityEventType.PROJECT_CREATED)
                .category("PROJECT")
                .categoryKey("project")
                .entityType("PROJECT")
                .entityId(newProject.getId())
                .targetCode(newProject.getProjectCode())
                .title("Project created")
                .description("Created project " + newProject.getName() + ".")
                .actionText("created project")
                .targetTitle(newProject.getName())
                .subMeta(resolveProjectSubMeta(newProject.getProjectType()))
                .badgeType("PROJECT")
                .dotColor(COLOR_GREEN)
                .importantOverride(true)
                .mentionScanText(newProject.getDescription())
                .build());
    }

    @Transactional
    public ProjectDocumentsDto.DocumentItemDto createDocument(CreateDocumentRequestDto req) {
        Organization organization = resolveCurrentOrganization();
        User currentUser = resolveCurrentUser();

        if (req.getTitle() == null || req.getTitle().trim().isEmpty()) {
            throw new BadRequestException("Document title is required");
        }

        Project project = null;
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req.getProjectId() != null) {
            project = projectRepository.findByIdAndOrganizationId(req.getProjectId(), organization.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + req.getProjectId()));
            if (!accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
            if (!accessService.canEditProject(ctx, project)) {
                throw new ForbiddenException("Only Team Leads, Project Leads, Department Heads, or Admins/Owners can add documents in this project");
            }
        } else {
            if (!accessService.hasModulePermission(ctx,
                    OrganizationAccessService.MODULE_DOCUMENTS, OrganizationAccessService.ACTION_CREATE)) {
                throw new ForbiddenException("You do not have permission to create documents");
            }
        }

        long count = projectDocumentRepository.countByOrganizationId(organization.getId());
        String docNumber = String.format("DOCUMENT / %03d", count + 1);

        ProjectDocument doc = ProjectDocument.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .docNumber(docNumber)
                .title(req.getTitle().trim())
                .category(req.getCategory() != null && !req.getCategory().isBlank() ? req.getCategory().trim()
                        : "Meeting Notes")
                .categoryKey(req.getCategory() != null ? req.getCategory().trim() : "Notes")
                .content(req.getContent() != null ? req.getContent().trim() : "")
                .fileType(req.getFileType() != null ? req.getFileType() : "DOC")
                .author(currentUser)
                .isPinned(false)
                .build();

        doc = projectDocumentRepository.save(doc);

        if (project != null) {
            projectDocumentHistoryRepository.save(ProjectDocumentHistory.builder()
                    .id(UUID.randomUUID())
                    .organization(organization)
                    .project(project)
                    .document(doc)
                    .editor(currentUser)
                    .action("CREATED")
                    .changedFields("title, category, content")
                    .newTitle(doc.getTitle())
                    .newCategory(doc.getCategory())
                    .newContent(doc.getContent())
                    .build());
        }

        if (req.getResources() != null && !req.getResources().isEmpty() && project != null) {
            for (CreateDocumentRequestDto.ResourceInput r : req.getResources()) {
                if (r == null || r.getUrl() == null || r.getUrl().isBlank()) continue;
                String rType = normalizeResourceType(r.getResourceType());
                String validUrl = validateResourceUrl(r.getUrl(), rType);
                String label = (r.getLabel() != null && !r.getLabel().isBlank()) ? r.getLabel().trim() : validUrl;
                if (label.length() > 160) label = label.substring(0, 160);
                projectDocumentResourceRepository.save(ProjectDocumentResource.builder()
                        .id(UUID.randomUUID())
                        .organization(organization)
                        .project(project)
                        .document(doc)
                        .resourceType(rType)
                        .label(label)
                        .url(validUrl)
                        .addedBy(currentUser)
                        .build());
            }
        }

        String projectLabel = project != null ? project.getName() : "Workspace";
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser)
                .eventType(ActivityEventType.DOCUMENT_UPLOADED)
                .category("DOCUMENT")
                .categoryKey("documents")
                .entityType("DOCUMENT")
                .entityId(doc.getId())
                .targetCode(doc.getDocNumber())
                .title("Uploaded document")
                .description("Added \"" + doc.getTitle() + "\" to " + projectLabel + ".")
                .actionText("uploaded document")
                .targetTitle(doc.getTitle())
                .subMeta(projectLabel + " / " + doc.getCategory())
                .badgeType("DOCUMENT")
                .dotColor("blue")
                .iconType("document")
                .actionType("document")
                .actionTargetId(doc.getId().toString())
                .actionLabel("Open document")
                .mentionScanText(doc.getContent())
                .build());

        if (project != null && project.getOwner() != null && currentUser != null && !project.getOwner().getId().equals(currentUser.getId())) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    organization.getId(),
                    List.of(project.getOwner().getId()),
                    currentUser.getId(),
                    currentUser.getFullName(),
                    "DOCUMENT_UPLOADED",
                    "DOCUMENTS",
                    "UPDATES",
                    "UPDATE",
                    "NORMAL",
                    "Document uploaded: " + doc.getTitle(),
                    project.getName() + " · " + doc.getDocNumber(),
                    null,
                    "A new document was added to " + project.getName(),
                    project.getName(),
                    project.getId(),
                    "PROJECT",
                    project.getId(),
                    project.getId(),
                    doc.getTitle(),
                    doc.getId(),
                    null,
                    "Open Document",
                    "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=documents",
                    false,
                    null,
                    null
            ));
        }

        return ProjectDocumentsDto.DocumentItemDto.builder()
                .id(doc.getId().toString())
                .title(doc.getTitle())
                .category(doc.getCategory())
                .categoryKey(doc.getCategoryKey())
                .updatedAt("Just now")
                .docNumber(doc.getDocNumber())
                .isSelected(true)
                .build();
    }

    @Transactional
    public ProjectItemDto updateProjectDeadline(UUID projectId, String dueDateStr, String reason) {
        if (projectId == null) {
            throw new BadRequestException("Project ID is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Project project = projectRepository.findByOrganizationIdAndId(organization.getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        requireCanEditProjectSpecification(ctx, project);

        LocalDate nextDueDate = null;
        if (dueDateStr != null && !dueDateStr.isBlank()) {
            try {
                nextDueDate = LocalDate.parse(dueDateStr.trim());
            } catch (Exception e) {
                throw new BadRequestException("Invalid deadline date format (expected YYYY-MM-DD): " + dueDateStr);
            }
        }

        LocalDate previousDueDate = project.getDueDate();
        String prevStr = previousDueDate != null ? previousDueDate.format(DATE_FMT_D_MMM_YYYY) : "Unscheduled";
        String nextStr = nextDueDate != null ? nextDueDate.format(DATE_FMT_D_MMM_YYYY) : "Unscheduled";
        project.setDueDate(nextDueDate);
        project = projectRepository.save(project);

        deadlineReminderService.syncProjectSchedule(project, previousDueDate);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.PROJECT, project.getId(), false));
        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Project deadline updated"));

        String cleanReason = (reason != null && !reason.isBlank()) ? reason.trim() : null;
        Map<String, Object> oldMap = new LinkedHashMap<>();
        oldMap.put("Deadline", prevStr);
        Map<String, Object> newMap = new LinkedHashMap<>();
        newMap.put("Deadline", nextStr);
        if (cleanReason != null) {
            newMap.put("Reason", cleanReason);
        }

        auditLogService.record(organization, currentUser, ctx.role(),
                "PROJECT_DEADLINE_CHANGED", "PROJECT", project.getId(), oldMap, newMap, cleanReason);

        String actorName = currentUser != null && currentUser.getFullName() != null ? currentUser.getFullName() : "Project Member";
        String desc = actorName + " changed the deadline from " + prevStr + " to " + nextStr
                + (cleanReason != null ? " (" + cleanReason + ")" : "") + ".";

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser)
                .eventType(ActivityEventType.PROJECT_DEADLINE_CHANGED)
                .category("DEADLINE")
                .categoryKey("deadlines")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project deadline updated")
                .description(desc)
                .actionText("changed deadline")
                .targetTitle(project.getName())
                .subMeta(project.getName() + " / Timeline")
                .badgeType("DEADLINE")
                .dotColor("amber")
                .statusFrom(prevStr)
                .statusTo(nextStr)
                .oldValue(oldMap)
                .newValue(newMap)
                .importantOverride(true)
                .actionType("overview")
                .actionTargetId(project.getId().toString())
                .actionLabel("Open overview")
                .build());

        return toProjectItemDto(project, "01");
    }

    @Transactional(readOnly = true)
    public List<ProjectItemDto> getUnassignedProjects() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        List<Project> unassigned = projectRepository.findUnassignedByOrganizationId(organization.getId())
                .stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<ProjectItemDto> dtos = new ArrayList<>();
        int idx = 1;
        for (Project p : unassigned) {
            dtos.add(toProjectItemDto(p, String.format("%02d", idx++)));
        }
        return dtos;
    }

    @Transactional
    public ProjectItemDto assignProjectLead(UUID projectId, UUID newOwnerId) {
        if (projectId == null) {
            throw new BadRequestException("Project ID is required");
        }
        if (newOwnerId == null) {
            throw new BadRequestException("Owner ID is required");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Project project = projectRepository.findByOrganizationIdAndId(organization.getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found in this organization"));
        requireCanEditProjectSpecification(ctx, project);

        User newOwner = userRepository.findById(newOwnerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), newOwnerId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(
                        () -> new BadRequestException("Selected user is not an active member of this organization"));

        String previousOwner = project.getOwner() != null ? project.getOwner().getFullName() : "Unassigned";
        project.setOwner(newOwner);
        project = projectRepository.save(project);
        deadlineReminderService.syncProjectSchedule(project, project.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.PROJECT, project.getId(), false));

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser)
                .eventType(ActivityEventType.PROJECT_LEAD_CHANGED)
                .category("EMPLOYEE")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project lead changed")
                .description("Assigned " + newOwner.getFullName() + " as lead for " + project.getName() + ".")
                .actionText("assigned project lead to " + newOwner.getFullName())
                .targetTitle(project.getName())
                .subMeta(resolveProjectSubMeta(project.getProjectType()))
                .badgeType("EMPLOYEE")
                .dotColor("blue")
                .oldValue(Map.of("Project Lead", previousOwner))
                .newValue(Map.of("Project Lead", newOwner.getFullName()))
                .importantOverride(true)
                .mentionedUserIds(List.of(newOwner.getId()))
                .build());

        eventPublisher.publishEvent(new InboxNotificationEvent(
                UUID.randomUUID(),
                organization.getId(),
                List.of(newOwner.getId()),
                currentUser != null ? currentUser.getId() : null,
                currentUser != null ? currentUser.getFullName() : "Workspace Admin",
                "PROJECT_LEAD_ASSIGNED",
                "PROJECTS",
                "UPDATES",
                "ASSIGNMENT",
                "HIGH",
                "Assigned as Project Lead: " + project.getName(),
                project.getProjectCode() != null ? project.getProjectCode() : "Project Assignment",
                null,
                "You were assigned as lead for " + project.getName(),
                project.getName(),
                project.getId(),
                "PROJECT",
                project.getId(),
                project.getId(),
                null,
                null,
                null,
                "Open Project",
                "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                false,
                null,
                null
        ));

        return toProjectItemDto(project, "01");
    }

    private ProjectItemDto toProjectItemDto(Project p, String indexNum) {
        String stat = p.getStatus() != null ? p.getStatus().name() : STATUS_ACTIVE;
        String statLbl = formatProjectStatusLabel(p.getStatus());
        String dueLbl = p.getDueDate() != null
                ? "Due " + p.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : "Upcoming";
        String health = p.getHealth() != null ? p.getHealth() : HEALTH_ON_TRACK;
        String healthLbl = health.replace("_", " ");
        String healthDot = HEALTH_AT_RISK.equalsIgnoreCase(health) ? "red" : COLOR_GREEN;

        String ownerName = (p.getOwner() != null && p.getOwner().getFullName() != null)
                ? p.getOwner().getFullName()
                : "Unassigned";

        List<String> avatars = resolveOwnerAvatars(p, ownerName);

        String priority = p.getPriority() != null ? p.getPriority() : PRIORITY_MEDIUM;
        String priorityLabel = priority.charAt(0) + priority.substring(1).toLowerCase() + " Priority";

        String statusDotColor = resolveProjectStatusDotColor(p.getStatus());

        List<ProjectMilestone> pMilestones = projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(p.getId());
        long completedM = pMilestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
        String mLabel = computeMilestonesProgressLabel(pMilestones, completedM);

        boolean isPersonalFeatured = p.getOrganization() != null
                && "PERSONAL".equalsIgnoreCase(p.getOrganization().getAccountType());
        return ProjectItemDto.builder()
                .id(p.getId().toString())
                .indexNum(indexNum)
                .name(p.getName())
                .description(p.getDescription() != null ? p.getDescription() : "")
                .status(stat)
                .statusLabel(statLbl)
                .statusDotColor(statusDotColor)
                .health(health)
                .healthLabel(healthLbl)
                .healthDotColor(healthDot)
                .team(isPersonalFeatured ? null : (p.getTeamName() != null && !p.getTeamName().isBlank() ? p.getTeamName() : ownerName))
                .teamId(isPersonalFeatured ? null : (p.getTeamId() != null ? p.getTeamId().toString() : null))
                .departmentId(isPersonalFeatured ? null : (p.getDepartmentId() != null ? p.getDepartmentId().toString() : null))
                .visibilityScope(p.getVisibilityScope())
                .dueDate(dueLbl)
                .priority(priorityLabel)
                .milestonesLabel(mLabel)
                .milestonesCompleted((int) completedM)
                .milestonesTotal(pMilestones.size())
                .blockersCount(0)
                .avatars(avatars)
                .avatarOverflow("")
                .build();
    }

    private List<String> resolveOwnerAvatars(Project p, String ownerName) {
        List<String> avatars = new ArrayList<>();
        if (p.getOwner() != null && p.getOwner().getFullName() != null) {
            avatars.add(computeInitials(ownerName, "TM"));
        } else {
            avatars.add("??");
        }
        return avatars;
    }

    private String computeMilestonesProgressLabel(List<ProjectMilestone> pMilestones, long completedM) {
        if (pMilestones.isEmpty()) {
            return "0/0 milestones";
        }
        return String.format("%02d/%02d", completedM, pMilestones.size());
    }

    private String formatProjectStatusLabel(ProjectStatus status) {
        if (status == null) {
            return STATUS_LABEL_ACTIVE;
        }
        return switch (status) {
            case ACTIVE -> "Active";
            case ON_HOLD -> "On Hold";
            case COMPLETED -> "Complete";
            case CANCELLED -> "Cancelled";
        };
    }

    private String resolveProjectStatusDotColor(ProjectStatus status) {
        if (status == null) {
            return COLOR_GREEN;
        }
        return switch (status) {
            case ACTIVE -> COLOR_GREEN;
            case ON_HOLD -> "red";
            case COMPLETED -> "blue";
            case CANCELLED -> "gray";
        };
    }

    private String resolveProjectStatusDotColor(String status) {
        if (status == null || STATUS_ACTIVE.equalsIgnoreCase(status)) {
            return COLOR_GREEN;
        }
        if (STATUS_ON_HOLD.equalsIgnoreCase(status)) {
            return "red";
        }
        if ("COMPLETED".equalsIgnoreCase(status)) {
            return "blue";
        }
        return "gray";
    }

    private Organization resolveCurrentOrganization() {
        return accessService.requireAuthenticatedContext().organization();
    }

    private User resolveCurrentUser() {
        return accessService.requireAuthenticatedContext().user();
    }

    private Project resolveProject(String projectId) {
        return resolveProjectInternal(projectId, false);
    }

    private Project resolveProjectContext(String projectId) {
        return resolveProjectInternal(projectId, true);
    }

    private Project resolveProjectInternal(String projectId, boolean allowLimitedTaskContext) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();

        if (projectId != null && !projectId.isBlank() && !projectId.equalsIgnoreCase("featured-01")) {
            UUID uuid;
            try {
                uuid = UUID.fromString(projectId.trim());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid project ID format: " + projectId);
            }
            Project project = projectRepository.findById(uuid)
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));

            if (!project.getOrganization().getId().equals(org.getId())) {
                throw new BadRequestException("Project not found in this organization");
            }
            boolean permitted = allowLimitedTaskContext
                    ? accessService.canAccessProjectContext(ctx, project)
                    : accessService.canViewProject(ctx, project);
            if (!permitted) {
                throw new ForbiddenException("You do not have access to this project");
            }
            return project;
        }

        List<Project> orgProjects = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(p -> allowLimitedTaskContext
                        ? accessService.canAccessProjectContext(ctx, p)
                        : accessService.canViewProject(ctx, p))
                .toList();
        if (!orgProjects.isEmpty()) {
            return orgProjects.stream()
                    .filter(p -> p.getName().equalsIgnoreCase(DEFAULT_PROJECT_NAME))
                    .findFirst()
                    .orElse(orgProjects.get(0));
        }
        return null;
    }

    @Transactional(readOnly = true)
    public ProjectOverviewDto getProjectOverview(String projectId) {
        Project project = resolveProjectContext(projectId);
        if (project == null) {
            return ProjectOverviewDto.createDefault(projectId, DEFAULT_PROJECT_NAME,
                    "", DEFAULT_WORKSPACE_NAME, DEFAULT_DUE_DATE, STATUS_ACTIVE);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        boolean fullAccess = accessService.canViewProject(ctx, project);
        if (!fullAccess) {
            String dueStr = project.getDueDate() != null ? project.getDueDate().format(DATE_FMT_D_MMM_YYYY) : DEFAULT_DUE_DATE;
            boolean isPersonalOverview = project.getOrganization() != null
                    && "PERSONAL".equalsIgnoreCase(project.getOrganization().getAccountType());
            return ProjectOverviewDto.builder()
                    .id(project.getId().toString())
                    .breadcrumb(BREADCRUMB_PROJECTS_PREFIX + project.getName().toUpperCase())
                    .title(project.getName())
                    .description("Limited task-level collaboration access")
                    .owner(isPersonalOverview ? null : (project.getTeamName() != null ? project.getTeamName() : DEFAULT_TEAM_NAME))
                    .dueDate(dueStr)
                    .projectType(project.getProjectType() != null ? project.getProjectType() : "")
                    .health("On Track")
                    .healthDotColor(COLOR_GREEN)
                    .status(project.getStatus() != null ? project.getStatus().name() : STATUS_LABEL_ACTIVE)
                    .statusDotColor(COLOR_GREEN)
                    .milestonesSummary("00/00 COMPLETED")
                    .milestonesList(List.of())
                    .workInMotion(List.of())
                    .knowledgeDocuments(List.of())
                    .teamMemberInitials(List.of())
                    .totalTeamMembers(0)
                    .build();
        }

        List<ProjectMilestone> milestones = projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(project.getId());
        int milestonesTotal = milestones.size();
        int milestonesCompleted = (int) milestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
        String milestonesSummary = String.format("%02d/%02d COMPLETED", milestonesCompleted, milestonesTotal);
        List<ProjectOverviewDto.MilestoneStageDto> milestoneDtos = buildMilestoneStageDtos(milestones);

        ProjectOverviewDto.SpecificationDto specDto = resolveOrCreateSpecificationDto(project);

        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
        List<ProjectOverviewDto.WorkStatusCardDto> workCards = buildWorkStatusCards(tasks);
        long blockedCount = tasks.stream().filter(t -> t != null && t.isBlocked()).count();

        boolean canViewDocs = accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_DOCUMENTS, OrganizationAccessService.ACTION_VIEW,
                com.brick.security.PermissionScopeType.PROJECT, project.getId());
        List<ProjectDocument> docs = canViewDocs
                ? projectDocumentRepository.findByProjectIdWithAuthor(project.getId()).stream()
                        .filter(d -> accessService.canViewProjectDocument(ctx, d))
                        .toList()
                : List.of();
        List<ProjectOverviewDto.ProjectDocumentDto> docDtos = buildProjectDocumentDtos(docs);

        List<ProjectDecision> decisions = projectDecisionRepository.findByProjectIdWithDecider(project.getId());
        ProjectOverviewDto.PendingDecisionDto pendingDecisionDto = buildPendingDecisionDto(decisions);

        List<ProjectMember> members = projectMemberRepository.findByProjectIdWithUser(project.getId()).stream()
                .filter(m -> m.getStatus() == null || "ACTIVE".equalsIgnoreCase(m.getStatus()))
                .toList();
        List<String> memberInitials = resolveMemberInitials(members);

        String dueStr = project.getDueDate() != null
                ? project.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : DEFAULT_DUE_DATE;
        String ownerStr = project.getOwner() != null ? project.getOwner().getFullName() : DEFAULT_TEAM_NAME;

        ProjectHealthResponseDto healthDetails = projectHealthService != null
                ? projectHealthService.computeForOverview(project)
                : null;
        String resolvedHealthLabel = healthDetails != null
                ? healthDetails.getHealthStatusLabel()
                : (HEALTH_AT_RISK.equalsIgnoreCase(project.getHealth()) ? "At Risk" : "On Track");
        String resolvedHealthDot = healthDetails != null
                ? healthDetails.getHealthDotColor()
                : (HEALTH_AT_RISK.equalsIgnoreCase(project.getHealth()) ? "orange" : COLOR_GREEN);
        int resolvedBlockers = healthDetails != null ? healthDetails.getOpenBlockersCount() : (int) blockedCount;
        String resolvedHeading = healthDetails != null
                ? healthDetails.getSummaryHeading()
                : (blockedCount == 0 ? "No unresolved blockers" : "Unresolved blockers");
        String resolvedDesc = healthDetails != null
                ? healthDetails.getSummaryDescription()
                : (blockedCount == 0 ? "No issues reported." : blockedCount + " issues need attention before the next milestone.");

        return ProjectOverviewDto.builder()
                .id(project.getId().toString())
                .breadcrumb(BREADCRUMB_PROJECTS_PREFIX + project.getName().toUpperCase())
                .title(project.getName())
                .description(project.getDescription() != null ? project.getDescription() : "")
                .owner(ownerStr)
                .dueDate(dueStr)
                .projectType(project.getProjectType() != null ? project.getProjectType() : "")
                .health(resolvedHealthLabel)
                .healthDotColor(resolvedHealthDot)
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_LABEL_ACTIVE)
                .statusDotColor(COLOR_GREEN)
                .specification(specDto)
                .milestonesSummary(milestonesSummary)
                .milestonesCompleted(milestonesCompleted)
                .milestonesTotal(milestonesTotal)
                .milestonesList(milestoneDtos)
                .workInMotion(workCards)
                .knowledgeDocuments(docDtos)
                .unresolvedBlockersCount(resolvedBlockers)
                .healthHeading(resolvedHeading)
                .healthDescription(resolvedDesc)
                .healthDetails(healthDetails)
                .pendingDecision(pendingDecisionDto)
                .moreDecisionsCount(Math.max(0, decisions.size() - 1))
                .teamMemberInitials(memberInitials)
                .totalTeamMembers(memberInitials.size())
                .build();
    }

    private List<ProjectOverviewDto.MilestoneStageDto> buildMilestoneStageDtos(List<ProjectMilestone> milestones) {
        return milestones.stream()
                .map(m -> ProjectOverviewDto.MilestoneStageDto.builder()
                        .id(m.getId().toString())
                        .seqNum(String.format("%02d", m.getSeqNum()))
                        .name(m.getName())
                        .status(m.getStatus().name())
                        .statusLabel(m.getStatusLabel() != null ? m.getStatusLabel() : m.getStatus().name())
                        .build())
                .toList();
    }

    @Transactional
    public ProjectOverviewDto.SpecificationDto updateProjectSpecification(
            String projectId,
            UpdateProjectSpecificationRequestDto req) {
        if (req == null) {
            throw new BadRequestException("Specification update payload is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = resolveProject(projectId);
        if (project == null) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        requireCanEditProjectSpecification(ctx, project);

        String title = req.getTitle() != null ? req.getTitle().trim() : "";
        if (title.isEmpty()) {
            throw new BadRequestException("Specification title is required");
        }
        if (title.length() > 255) {
            throw new BadRequestException("Specification title must be 255 characters or fewer");
        }

        String objectivesText = joinSpecificationLines(req.getObjectives());
        String deliverablesText = joinSpecificationLines(req.getDeliverables());
        String criteriaText = joinSpecificationLines(req.getSuccessCriteria());
        String clientName = normalizeOptionalField(req.getClientName(), 150);
        String focusArea = normalizeOptionalField(req.getFocusArea(), 255);
        String projectType = normalizeOptionalField(req.getProjectType(), 100);

        ProjectSpecification spec = projectSpecificationRepository.findByProjectId(project.getId())
                .orElseGet(() -> ProjectSpecification.builder()
                        .id(UUID.randomUUID())
                        .organization(organization)
                        .project(project)
                        .build());

        spec.setTitle(title);
        spec.setObjectives(objectivesText);
        spec.setDeliverables(deliverablesText);
        spec.setSuccessCriteria(criteriaText);
        spec.setClientName(clientName);
        spec.setFocusArea(focusArea);
        projectSpecificationRepository.save(spec);

        if (projectType != null) {
            project.setProjectType(projectType);
        }
        project.setClientName(clientName);
        project.setGoals(objectivesText);
        project.setDeliverables(deliverablesText);
        projectRepository.save(project);

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_UPDATED)
                .category("PROJECT")
                .categoryKey("documents")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("updated project specification")
                .description("Updated specification \"" + spec.getTitle() + "\" for " + project.getName() + ".")
                .actionText("updated project specification")
                .targetTitle(project.getName())
                .subMeta(resolveProjectSubMeta(project.getProjectType()))
                .badgeType("DOCUMENT")
                .dotColor("blue")
                .importantOverride(false)
                .mentionScanText(objectivesText + "\n" + deliverablesText)
                .build());

        return resolveOrCreateSpecificationDto(project);
    }

    private void requireCanEditProjectSpecification(AccessContext ctx, Project project) {
        if (!accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to edit this project");
        }
    }

    private String joinSpecificationLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return null;
        }
        List<String> cleaned = lines.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return cleaned.isEmpty() ? null : String.join("\n", cleaned);
    }

    private String normalizeOptionalField(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    private ProjectOverviewDto.SpecificationDto resolveOrCreateSpecificationDto(Project project) {
        Optional<ProjectSpecification> specOpt = projectSpecificationRepository.findByProjectId(project.getId());
        if (specOpt.isEmpty()) {
            String client = project.getClientName() != null && !project.getClientName().isBlank()
                    ? project.getClientName()
                    : (project.getOrganization() != null && project.getOrganization().getName() != null
                        ? project.getOrganization().getName() : DEFAULT_WORKSPACE_NAME);
            return ProjectOverviewDto.SpecificationDto.builder()
                    .title("")
                    .objectives(List.of())
                    .deliverables(List.of())
                    .successCriteria(List.of())
                    .projectContext(Map.of(
                            "Client", client,
                            "Type", project.getProjectType() != null ? project.getProjectType() : "",
                            "Focus", ""))
                    .build();
        }
        ProjectSpecification spec = specOpt.get();

        List<String> objectives = parseDelimitedLines(spec.getObjectives());
        List<String> deliverables = parseDelimitedLines(spec.getDeliverables());
        List<String> successCriteria = parseDelimitedLines(spec.getSuccessCriteria());

        String clientName = resolveClientName(spec.getClientName(), project.getOrganization());

        return ProjectOverviewDto.SpecificationDto.builder()
                .title(spec.getTitle() != null ? spec.getTitle() : "")
                .objectives(objectives)
                .deliverables(deliverables)
                .successCriteria(successCriteria)
                .projectContext(Map.of(
                        "Client", clientName,
                        "Type", project.getProjectType() != null ? project.getProjectType() : "",
                        "Focus", spec.getFocusArea() != null ? spec.getFocusArea() : ""))
                .build();
    }

    private String resolveClientName(String clientName, Organization organization) {
        if (clientName != null && !clientName.isBlank()) {
            return clientName;
        }
        if (organization != null && organization.getName() != null) {
            return organization.getName();
        }
        return DEFAULT_WORKSPACE_NAME;
    }

    private List<String> parseDelimitedLines(String text) {
        return (text != null) ? Arrays.asList(text.split(REGEX_LINE_BREAK)) : List.of();
    }

    private List<ProjectOverviewDto.WorkStatusCardDto> buildWorkStatusCards(List<Task> tasks) {
        return List.of(
                buildWorkStatusCard("TODO", "TO DO", "gray",
                        tasks.stream().filter(t -> t != null && t.getStatus() == TaskStatus.TODO).toList()),
                buildWorkStatusCard("IN_PROGRESS", "IN PROGRESS", COLOR_AMBER,
                        tasks.stream().filter(t -> t != null && t.getStatus() == TaskStatus.IN_PROGRESS).toList()),
                buildWorkStatusCard("IN_REVIEW", "IN REVIEW", "blue",
                        tasks.stream().filter(t -> t != null && t.getStatus() == TaskStatus.IN_REVIEW).toList()),
                buildWorkStatusCard(STATUS_BLOCKED, STATUS_BLOCKED, "red",
                        tasks.stream().filter(t -> t != null && t.isBlocked()).toList()));
    }

    private ProjectOverviewDto.WorkStatusCardDto buildWorkStatusCard(
            String statusKey, String statusLabel, String dotColor, List<Task> matchingTasks) {
        Optional<Task> first = matchingTasks.stream().findFirst();
        String exampleTask = first.map(Task::getTitle).orElse("No tasks");
        String initials = first
                .map(Task::getAssignee)
                .map(u -> computeInitials(u.getFullName(), ""))
                .orElse("");
        return ProjectOverviewDto.WorkStatusCardDto.builder()
                .statusKey(statusKey)
                .statusLabel(statusLabel)
                .dotColor(dotColor)
                .count(String.format("%02d", matchingTasks.size()))
                .exampleTask(exampleTask)
                .assigneeAvatar(initials)
                .build();
    }

    private List<ProjectOverviewDto.ProjectDocumentDto> buildProjectDocumentDtos(List<ProjectDocument> docs) {
        return docs.stream()
                .map(d -> ProjectOverviewDto.ProjectDocumentDto.builder()
                        .name(d.getTitle())
                        .fileType(d.getFileType())
                        .fileSize(d.getFileSize() != null ? d.getFileSize() : "1.2 MB")
                        .iconType(d.getFileType().toLowerCase())
                        .build())
                .toList();
    }

    private ProjectOverviewDto.PendingDecisionDto buildPendingDecisionDto(List<ProjectDecision> decisions) {
        Optional<ProjectDecision> firstPending = decisions.stream().filter(d -> d.getStatus() == DecisionStatus.PENDING)
                .findFirst();
        ProjectOverviewDto.PendingDecisionDto pendingDecisionDto = null;
        if (firstPending.isPresent()) {
            ProjectDecision dec = firstPending.get();
            String ownerName = dec.getDecider() != null ? dec.getDecider().getFullName() : "Lead Reviewer";
            String initials = computeInitials(ownerName, "LR");
            String dueLbl = dec.getDueDate() != null ? dec.getDueDate().format(DATE_FMT_D_MMM)
                    : "Soon";
            pendingDecisionDto = ProjectOverviewDto.PendingDecisionDto.builder()
                    .title(dec.getTitle())
                    .description(dec.getDescription() != null ? dec.getDescription() : "Decision awaiting review.")
                    .statusLabel("Awaiting Your Review")
                    .dueDateLabel(dueLbl)
                    .ownerName(ownerName)
                    .ownerInitials(initials)
                    .build();
        }
        return pendingDecisionDto;
    }

    private List<String> resolveMemberInitials(List<ProjectMember> members) {
        List<String> memberInitials = new ArrayList<>();
        for (ProjectMember m : members) {
            if (m.getUser() != null) {
                memberInitials.add(computeInitials(m.getUser().getFullName(), "MB"));
            }
        }
        return memberInitials;
    }

    @Transactional(readOnly = true)
    public ProjectTasksDto getProjectTasks(String projectId) {
        Project project = resolveProjectContext(projectId);
        if (project == null) {
            return ProjectTasksDto.createDefault(projectId, DEFAULT_PROJECT_NAME, DEFAULT_WORKSPACE_NAME, DEFAULT_DUE_DATE,
                    STATUS_ACTIVE);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        boolean fullAccess = accessService.canViewProject(ctx, project);

        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId()).stream()
                .filter(t -> accessService.canViewTask(ctx, t))
                .toList();
        List<ProjectMilestone> milestones = fullAccess
                ? projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(project.getId())
                : List.of();
        List<ProjectDocument> docs = projectDocumentRepository.findByProjectIdWithAuthor(project.getId()).stream()
                .filter(d -> accessService.canViewProjectDocument(ctx, d))
                .toList();

        ProjectTasksDto.WorkStatusSummaryDto workStatus = buildWorkStatusSummary(tasks);
        List<ProjectTasksDto.TaskGroupDto> taskGroups = buildTaskGroups(tasks);

        List<ProjectTasksDto.BlockedTaskDto> blockedList = tasks.stream()
                .filter(t -> t != null && t.isBlocked())
                .map(t -> ProjectTasksDto.BlockedTaskDto.builder()
                        .id(t.getTaskCode() != null ? t.getTaskCode() : "T-" + t.getId().toString().substring(0, 4))
                        .title(t.getTitle())
                        .reason(t.getBlockerReason() != null ? t.getBlockerReason() : "Awaiting input")
                        .build())
                .toList();

        long inProgCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        long blockedCount = tasks.stream().filter(t -> t != null && t.isBlocked()).count();
        ProjectTasksDto.CurrentMilestoneDto currDto = buildCurrentMilestoneDto(milestones, tasks, (int) inProgCount, (int) blockedCount);

        List<ProjectTasksDto.MilestoneSummaryDto> byMilestone = milestones.stream().map(m -> {
            long count = tasks.stream()
                    .filter(t -> t.getMilestone() != null && t.getMilestone().getId().equals(m.getId())
                            && t.getStatus() != TaskStatus.CANCELLED)
                    .count();
            return ProjectTasksDto.MilestoneSummaryDto.builder()
                    .num(m.getCode())
                    .title(m.getName())
                    .count((int) count)
                    .isActive(m.getStatus() == MilestoneStatus.CURRENT)
                    .build();
        }).toList();

        Map<UUID, Integer> docTaskCounts = new HashMap<>();
        for (Task t : tasks) {
            for (var tld : taskLinkedDocumentRepository.findByTaskIdWithDocument(t.getId())) {
                if (tld.getDocument() != null) {
                    docTaskCounts.merge(tld.getDocument().getId(), 1, Integer::sum);
                }
            }
        }
        List<ProjectTasksDto.KnowledgeDocDto> linkedKnowledge = docs.stream()
                .limit(5)
                .map(d -> ProjectTasksDto.KnowledgeDocDto.builder()
                        .title(d.getTitle())
                        .linkedTasksCount(docTaskCounts.getOrDefault(d.getId(), 0))
                        .icon("file")
                        .build())
                .toList();

        String dueStr = project.getDueDate() != null
                ? project.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : DEFAULT_DUE_DATE;
        String ownerStr = project.getOwner() != null ? project.getOwner().getFullName() : DEFAULT_TEAM_NAME;

        return ProjectTasksDto.builder()
                .id(project.getId().toString())
                .breadcrumb(BREADCRUMB_PROJECTS_PREFIX + project.getName().toUpperCase())
                .title(project.getName())
                .owner(ownerStr)
                .dueDate(dueStr)
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_LABEL_ACTIVE)
                .workStatus(workStatus)
                .taskGroups(taskGroups)
                .currentMilestone(currDto)
                .blockedTasks(blockedList)
                .tasksByMilestone(byMilestone)
                .linkedKnowledge(linkedKnowledge)
                .quickActions(List.of(
                        ProjectTasksDto.QuickActionDto.builder().actionKey("add_task").title("Add new task")
                                .icon("plus").build(),
                        ProjectTasksDto.QuickActionDto.builder().actionKey("filter_mine").title("Filter my tasks")
                                .icon("filter").build()))
                .build();
    }

    private ProjectTasksDto.WorkStatusSummaryDto buildWorkStatusSummary(List<Task> tasks) {
        int totalTasks = tasks.size();
        long todoCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.TODO).count();
        long inProgCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        long inRevCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_REVIEW).count();
        long completedCount = tasks.stream().filter(t -> t != null && t.getStatus() == TaskStatus.COMPLETED).count();
        long blockedCount = tasks.stream().filter(t -> t != null && t.isBlocked()).count();

        return ProjectTasksDto.WorkStatusSummaryDto.builder()
                .totalTasks(totalTasks)
                .todoCount((int) todoCount)
                .todoPercent(totalTasks > 0 ? (todoCount * 100 / totalTasks) + "%" : "0%")
                .inProgressCount((int) inProgCount)
                .inProgressPercent(totalTasks > 0 ? (inProgCount * 100 / totalTasks) + "%" : "0%")
                .inReviewCount((int) inRevCount)
                .inReviewPercent(totalTasks > 0 ? (inRevCount * 100 / totalTasks) + "%" : "0%")
                .completedCount((int) completedCount)
                .completedPercent(totalTasks > 0 ? (completedCount * 100 / totalTasks) + "%" : "0%")
                .blockedCount((int) blockedCount)
                .blockedSubtitle("of " + totalTasks + " tasks")
                .build();
    }

    private List<ProjectTasksDto.TaskGroupDto> buildTaskGroups(List<Task> tasks) {
        List<ProjectTasksDto.TaskItemDto> inProgressItems = tasks.stream()
                .filter(t -> t != null && t.getStatus() == TaskStatus.IN_PROGRESS)
                .map(this::mapToTaskItemDto)
                .toList();

        List<ProjectTasksDto.TaskItemDto> todoItems = tasks.stream()
                .filter(t -> t != null && t.getStatus() == TaskStatus.TODO)
                .map(this::mapToTaskItemDto)
                .toList();

        List<ProjectTasksDto.TaskItemDto> inReviewItems = tasks.stream()
                .filter(t -> t != null && t.getStatus() == TaskStatus.IN_REVIEW)
                .map(this::mapToTaskItemDto)
                .toList();

        List<ProjectTasksDto.TaskItemDto> completedItems = tasks.stream()
                .filter(t -> t != null && t.getStatus() == TaskStatus.COMPLETED)
                .map(this::mapToTaskItemDto)
                .toList();

        return List.of(
                ProjectTasksDto.TaskGroupDto.builder().key("in_progress").label("In Progress")
                        .count(inProgressItems.size()).dotColor(COLOR_AMBER).isExpanded(true).tasks(inProgressItems)
                        .build(),
                ProjectTasksDto.TaskGroupDto.builder().key("todo").label("To Do").count(todoItems.size())
                        .dotColor("gray").isExpanded(false).tasks(todoItems).build(),
                ProjectTasksDto.TaskGroupDto.builder().key("in_review").label("In Review").count(inReviewItems.size())
                        .dotColor("blue").isExpanded(false).tasks(inReviewItems).build(),
                ProjectTasksDto.TaskGroupDto.builder().key("completed").label("Completed").count(completedItems.size())
                        .dotColor(COLOR_GREEN).isCheckIcon(true).isExpanded(false).tasks(completedItems).build());
    }

    private ProjectTasksDto.CurrentMilestoneDto buildCurrentMilestoneDto(
            List<ProjectMilestone> milestones, List<Task> tasks, int inProgCount, int blockedCount) {
        ProjectMilestone currMilestone = milestones.stream()
                .filter(m -> m.getStatus() == MilestoneStatus.CURRENT)
                .findFirst()
                .orElse(null);
        if (currMilestone == null && !milestones.isEmpty()) {
            currMilestone = milestones.get(0);
        }

        if (currMilestone == null) {
            return null;
        }

        UUID currId = currMilestone.getId();
        List<Task> mTasks = tasks.stream()
                .filter(t -> t != null && t.getMilestone() != null && currId.equals(t.getMilestone().getId())
                        && t.getStatus() != TaskStatus.CANCELLED)
                .toList();
        long mCompleted = mTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        int pct = mTasks.isEmpty() ? (currMilestone.getStatus() == MilestoneStatus.COMPLETED ? 100 : 0)
                : (int) Math.round((mCompleted * 100.0) / mTasks.size());

        return ProjectTasksDto.CurrentMilestoneDto.builder()
                .number("Milestone " + currMilestone.getCode())
                .name(currMilestone.getName())
                .activeTasksCount(inProgCount)
                .blockedTasksCount(blockedCount)
                .progressPercent(pct)
                .build();
    }

    private ProjectTasksDto.TaskItemDto mapToTaskItemDto(Task t) {
        String milestoneName = t.getMilestone() != null ? "Milestone " + t.getMilestone().getCode() : PROJECT_TYPE_GENERAL;
        String assigneeName = t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned";
        String initials = computeInitials(assigneeName, "UA");
        String dueStr = t.getDueDate() != null ? t.getDueDate().format(DATE_FMT_D_MMM) : "TBD";

        int linkedDocsCount = (int) taskLinkedDocumentRepository.countByTaskId(t.getId());

        return ProjectTasksDto.TaskItemDto.builder()
                .id(t.getTaskCode() != null ? t.getTaskCode() : "T-" + t.getId().toString().substring(0, 4))
                .title(t.getTitle())
                .milestone(milestoneName)
                .subtasksCount(t.getSubtasksCount())
                .linkedDocsCount(linkedDocsCount)
                .assigneeInitials(initials)
                .assigneeName(assigneeName)
                .assigneeColor("#3B82F6")
                .priority(t.getPriority() != null ? t.getPriority().name() : PRIORITY_MEDIUM)
                .priorityStyle(t.getPriority() != null ? t.getPriority().name().toLowerCase() : PRIORITY_LABEL_MEDIUM.toLowerCase())
                .dueDate(dueStr)
                .dueDateColor(t.isBlocked() ? "#DC2626" : "#111111")
                .attachmentsCount(0)
                .isBlocked(t.isBlocked())
                .blockerReason(t.getBlockerReason())
                .build();
    }

    @Transactional
    public ProjectDocumentsDto getProjectDocuments(String projectId) {
        Project project = resolveProjectContext(projectId);
        if (project == null) {
            return ProjectDocumentsDto.createDefault(projectId, DEFAULT_PROJECT_NAME, DEFAULT_WORKSPACE_NAME, DEFAULT_DUE_DATE,
                    STATUS_ACTIVE);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_DOCUMENTS, OrganizationAccessService.ACTION_VIEW,
                com.brick.security.PermissionScopeType.PROJECT, project.getId())) {
            throw new ForbiddenException("You do not have permission to view documents in this project");
        }

        List<ProjectDocument> docs = projectDocumentRepository.findByProjectIdWithAuthor(project.getId()).stream()
                .filter(d -> accessService.canViewProjectDocument(ctx, d))
                .toList();
        List<ProjectDocumentsDto.DocumentItemDto> docDtos = docs.stream()
                .map(d -> ProjectDocumentsDto.DocumentItemDto.builder()
                        .id(d.getId().toString())
                        .title(d.getTitle())
                        .category(d.getCategory())
                        .categoryKey(d.getCategoryKey())
                        .updatedAt("Updated recently")
                        .docNumber(d.getDocNumber())
                        .isSelected(d.isPinned())
                        .build())
                .toList();

        ProjectDocumentsDto.LibraryDto library = ProjectDocumentsDto.LibraryDto.builder()
                .title("PROJECT LIBRARY")
                .categories(List.of("All", "Needs", "Notes", "Plans", "Design", "Other"))
                .activeCategory("All")
                .documents(docDtos)
                .build();

        ProjectDocument activeDoc = docs.stream().filter(d -> Boolean.TRUE.equals(d.isPinned())).findFirst()
                .orElse(null);
        if (activeDoc == null && !docs.isEmpty()) {
            activeDoc = docs.get(0);
        }
        ProjectDocumentsDto.DocumentViewerDto viewer = activeDoc != null
                ? buildDocumentViewerDto(ctx, project, activeDoc)
                : null;

        String dueStr = project.getDueDate() != null
                ? project.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : DEFAULT_DUE_DATE;
        String ownerStr = project.getOwner() != null ? project.getOwner().getFullName() : DEFAULT_TEAM_NAME;

        return ProjectDocumentsDto.builder()
                .id(project.getId().toString())
                .breadcrumb(BREADCRUMB_PROJECTS_PREFIX + project.getName().toUpperCase())
                .title(project.getName())
                .owner(ownerStr)
                .dueDate(dueStr)
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_LABEL_ACTIVE)
                .canCreateDocument(accessService.canEditProject(ctx, project))
                .library(library)
                .activeDocument(viewer)
                .build();
    }

    @Transactional
    public ProjectActivityDto getProjectActivity(String projectId) {
        Project project = resolveProject(projectId);
        if (project == null) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = project.getOrganization();
        final String projectName = project.getName() != null ? project.getName() : "Team";

        List<ActivityEvent> events = activityEventRepository
                .findByOrganizationIdAndProjectIdOrderByEventTimestampDesc(org.getId(), project.getId()).stream()
                .filter(e -> accessService.canViewActivityEvent(ctx, e))
                .toList();

        ZoneId zone = ZoneId.systemDefault();
        DateTimeFormatter fullDateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone);

        ActivityCounts counts = new ActivityCounts();
        Map<String, List<ActivityEvent>> groupedByDate = groupActivityEventsByDate(events, fullDateFmt, counts);

        List<ProjectActivityDto.ActivityDateGroupDto> dateGroups = buildActivityDateGroups(groupedByDate, projectName, zone);

        ProjectActivityDto.SinceLastVisitDto sinceLastVisit = ProjectActivityDto.SinceLastVisitDto.builder()
                .count(counts.important)
                .title(counts.important + " important updates since your last visit")
                .description("Includes milestone completions, mentions, and key decisions.")
                .actionLabel("Dismiss")
                .build();

        ProjectActivityDto.ActivityFilterCountsDto filterCounts = ProjectActivityDto.ActivityFilterCountsDto.builder()
                .milestones(counts.milestones)
                .decisions(counts.decisions)
                .taskUpdates(counts.tasks)
                .documentActivity(counts.docs)
                .comments(counts.comments)
                .filesAndAttachments(counts.files)
                .mentions(counts.mentions)
                .build();

        String dueStr = project.getDueDate() != null
                ? project.getDueDate().format(DATE_FMT_D_MMM_YYYY)
                : DEFAULT_DUE_DATE;
        String ownerStr = project.getOwner() != null ? project.getOwner().getFullName() : DEFAULT_TEAM_NAME;

        return ProjectActivityDto.builder()
                .id(project.getId().toString())
                .breadcrumb(BREADCRUMB_PROJECTS_PREFIX + project.getName().toUpperCase())
                .title(project.getName())
                .owner(ownerStr)
                .dueDate(dueStr)
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_LABEL_ACTIVE)
                .sinceLastVisit(sinceLastVisit)
                .filterCounts(filterCounts)
                .dateGroups(dateGroups)
                .build();
    }

    private static class ActivityCounts {
        int milestones;
        int decisions;
        int tasks;
        int docs;
        int comments;
        int files;
        int mentions;
        int important;
    }

    private Map<String, List<ActivityEvent>> groupActivityEventsByDate(
            List<ActivityEvent> events, DateTimeFormatter fullDateFmt, ActivityCounts counts) {
        Map<String, List<ActivityEvent>> groupedByDate = new LinkedHashMap<>();
        for (ActivityEvent e : events) {
            Instant ts = e.getEventTimestamp() != null ? e.getEventTimestamp() : Instant.now();
            String dateKey = fullDateFmt.format(ts);
            groupedByDate.computeIfAbsent(dateKey, k -> new ArrayList<>()).add(e);

            tallyActivityEvent(e, counts);
        }
        return groupedByDate;
    }

    private void tallyActivityEvent(ActivityEvent e, ActivityCounts counts) {
        String catKey = e.getCategoryKey() != null ? e.getCategoryKey().toLowerCase() : "";
        switch (catKey) {
            case "milestones" -> counts.milestones++;
            case "decisions" -> counts.decisions++;
            case "tasks" -> counts.tasks++;
            case "documents" -> counts.docs++;
            case "comments" -> counts.comments++;
            case "files" -> counts.files++;
            default -> { /* other categories ignored */ }
        }
        if (e.isMention()) {
            counts.mentions++;
        }
        if (e.isImportant()) {
            counts.important++;
        }
    }

    private List<ProjectActivityDto.ActivityDateGroupDto> buildActivityDateGroups(
            Map<String, List<ActivityEvent>> groupedByDate, String projectName, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        LocalDate yesterday = today.minusDays(1);

        DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("HH:mm").withZone(zone);
        DateTimeFormatter dayNumFmt = DateTimeFormatter.ofPattern("dd").withZone(zone);
        DateTimeFormatter monthYearFmt = DateTimeFormatter.ofPattern("MMM yyyy").withZone(zone);
        DateTimeFormatter weekdayFmt = DateTimeFormatter.ofPattern("EEE").withZone(zone);

        List<ProjectActivityDto.ActivityDateGroupDto> dateGroups = new ArrayList<>();
        for (Map.Entry<String, List<ActivityEvent>> entry : groupedByDate.entrySet()) {
            String fullDate = entry.getKey();
            List<ActivityEvent> dayEvents = entry.getValue();
            Instant firstTs = dayEvents.get(0).getEventTimestamp() != null ? dayEvents.get(0).getEventTimestamp()
                    : Instant.now();
            LocalDate eventLocalDate = LocalDate.ofInstant(firstTs, zone);

            String weekday = resolveWeekdayLabel(eventLocalDate, today, yesterday, weekdayFmt, firstTs);

            List<ProjectActivityDto.ActivityEventDto> eventDtos = dayEvents.stream()
                    .map(e -> mapToActivityEventDto(e, timeFmt, projectName))
                    .toList();

            dateGroups.add(ProjectActivityDto.ActivityDateGroupDto.builder()
                    .dayNumber(dayNumFmt.format(firstTs))
                    .monthYear(monthYearFmt.format(firstTs).toUpperCase())
                    .weekday(weekday)
                    .fullDate(fullDate)
                    .events(eventDtos)
                    .build());
        }
        return dateGroups;
    }

    private String resolveWeekdayLabel(LocalDate eventDate, LocalDate today, LocalDate yesterday,
                                       DateTimeFormatter weekdayFmt, Instant firstTs) {
        if (eventDate.equals(today)) {
            return "TODAY";
        }
        if (eventDate.equals(yesterday)) {
            return "YESTERDAY";
        }
        return weekdayFmt.format(firstTs).toUpperCase();
    }

    private ProjectActivityDto.ActivityEventDto mapToActivityEventDto(
            ActivityEvent e, DateTimeFormatter timeFmt, String projectName) {
        Instant et = e.getEventTimestamp() != null ? e.getEventTimestamp() : Instant.now();
        String actorName = (e.getActor() != null && e.getActor().getFullName() != null)
                ? e.getActor().getFullName() : "Team Member";
        String initials = computeInitials(actorName, "BR");

        return ProjectActivityDto.ActivityEventDto.builder()
                .id(e.getId().toString())
                .time(timeFmt.format(et))
                .category(e.getBadgeType() != null ? e.getBadgeType() : "ACTIVITY")
                .categoryKey(e.getCategoryKey() != null ? e.getCategoryKey() : "tasks")
                .dotColor(e.getDotColor() != null ? e.getDotColor() : "blue")
                .iconType(e.getIconType() != null ? e.getIconType() : "check-circle")
                .iconBgClass(e.getIconBgClass() != null ? e.getIconBgClass() : "icon-bg-blue")
                .title(e.getTitle())
                .description(e.getDescription())
                .statusFrom(e.getStatusFrom())
                .statusTo(e.getStatusTo())
                .userInitials(initials)
                .userName(actorName)
                .userTeam(projectName)
                .avatarColor("#3B82F6")
                .actionLabel(e.getActionLabel())
                .actionType(e.getActionType())
                .actionTargetId(e.getActionTargetId())
                .isImportant(e.isImportant())
                .isMention(e.isMention())
                .build();
    }

    @Transactional(readOnly = true)
    public List<PinnedProjectDto> getPinnedProjectsForCurrentUser() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        List<UserPinnedProject> pinned = userPinnedProjectRepository
                .findByUserIdAndOrganizationIdWithProject(currentUser.getId(), organization.getId());

        return pinned.stream()
                .filter(upp -> upp.getProject() != null && accessService.canViewProject(ctx, upp.getProject()))
                .map(upp -> {
                    Project p = upp.getProject();
                    String status = p.getStatus() != null ? p.getStatus().name() : STATUS_ACTIVE;
                    String statusDot = resolveProjectStatusDotColor(status);
                    return PinnedProjectDto.builder()
                            .id(p.getId().toString())
                            .name(p.getName())
                            .status(status)
                            .statusLabel(status.replace("_", " "))
                            .statusDotColor(statusDot)
                            .url("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId())
                            .sortOrder(upp.getSortOrder())
                            .build();
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OngoingProjectOptionDto> getOngoingProjectsAvailableForPinning() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(organization.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<UserPinnedProject> pinnedList = userPinnedProjectRepository
                .findByUserIdAndOrganizationIdWithProject(currentUser.getId(), organization.getId());

        Set<UUID> pinnedProjectIds = pinnedList.stream()
                .filter(upp -> upp.getProject() != null)
                .map(upp -> upp.getProject().getId())
                .collect(Collectors.toSet());

        return allProjects.stream()
                .filter(p -> p.getStatus() != ProjectStatus.COMPLETED && p.getStatus() != ProjectStatus.CANCELLED)
                .map(p -> {
                    String status = p.getStatus() != null ? p.getStatus().name() : STATUS_ACTIVE;
                    String statusDot = resolveProjectStatusDotColor(status);
                    return OngoingProjectOptionDto.builder()
                            .id(p.getId().toString())
                            .name(p.getName())
                            .status(status)
                            .statusLabel(status.replace("_", " "))
                            .statusDotColor(statusDot)
                            .isPinned(pinnedProjectIds.contains(p.getId()))
                            .build();
                })
                .toList();
    }

    @Transactional
    public PinnedProjectDto pinProjectForCurrentUser(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();

        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to pin this project");
        }

        if (project.getStatus() == ProjectStatus.COMPLETED || project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BadRequestException("Only ongoing projects can be pinned");
        }

        Optional<UserPinnedProject> existing = userPinnedProjectRepository
                .findByUserIdAndProjectId(currentUser.getId(), projectId);

        UserPinnedProject upp;
        if (existing.isPresent()) {
            upp = existing.get();
        } else {
            long currentCount = userPinnedProjectRepository.countByUserIdAndOrganizationId(currentUser.getId(), organization.getId());
            upp = UserPinnedProject.builder()
                    .id(UUID.randomUUID())
                    .organization(organization)
                    .user(currentUser)
                    .project(project)
                    .sortOrder((int) currentCount)
                    .build();
            upp = userPinnedProjectRepository.save(upp);
        }

        String status = project.getStatus() != null ? project.getStatus().name() : STATUS_ACTIVE;
        String statusDot = resolveProjectStatusDotColor(status);

        return PinnedProjectDto.builder()
                .id(project.getId().toString())
                .name(project.getName())
                .status(status)
                .statusLabel(status.replace("_", " "))
                .statusDotColor(statusDot)
                .url("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId())
                .sortOrder(upp.getSortOrder())
                .build();
    }

    @Transactional
    public void unpinProjectForCurrentUser(UUID projectId) {
        resolveCurrentOrganization();
        User currentUser = resolveCurrentUser();
        userPinnedProjectRepository.deleteByUserIdAndProjectId(currentUser.getId(), projectId);
    }

    @Transactional
    public ProjectItemDto updateProjectStatus(UUID projectId, UpdateProjectStatusRequestDto req) {
        if (req == null || req.getStatus() == null || req.getStatus().isBlank()) {
            throw new BadRequestException("Project status is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        accessService.requireCanChangeProjectStatus(ctx, project);

        String normalized = req.getStatus().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        if ("COMPLETE".equals(normalized)) {
            normalized = "COMPLETED";
        }
        ProjectStatus nextStatus;
        try {
            nextStatus = ProjectStatus.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported project status: " + req.getStatus());
        }

        ProjectStatus prevStatus = project.getStatus() != null ? project.getStatus() : ProjectStatus.ACTIVE;
        if (prevStatus == nextStatus) {
            throw new BadRequestException("Project is already in status " + formatProjectStatusLabel(nextStatus));
        }

        boolean validTransition = switch (prevStatus) {
            case ACTIVE -> nextStatus == ProjectStatus.ON_HOLD
                    || nextStatus == ProjectStatus.COMPLETED
                    || nextStatus == ProjectStatus.CANCELLED;
            case ON_HOLD -> nextStatus == ProjectStatus.ACTIVE
                    || nextStatus == ProjectStatus.COMPLETED
                    || nextStatus == ProjectStatus.CANCELLED;
            case COMPLETED, CANCELLED -> nextStatus == ProjectStatus.ACTIVE;
        };
        if (!validTransition) {
            throw new BadRequestException("Invalid project status transition from " + prevStatus.name() + " to " + nextStatus.name());
        }

        String reason = req.getReason() != null ? req.getReason().trim() : "";
        boolean isReopen = (prevStatus == ProjectStatus.COMPLETED || prevStatus == ProjectStatus.CANCELLED)
                && nextStatus == ProjectStatus.ACTIVE;
        boolean reasonRequired = nextStatus == ProjectStatus.ON_HOLD
                || nextStatus == ProjectStatus.CANCELLED
                || isReopen;
        if (reasonRequired && reason.isBlank()) {
            throw new BadRequestException("A reason is required when changing project status to " + formatProjectStatusLabel(nextStatus));
        }

        project.setStatus(nextStatus);
        if (nextStatus == ProjectStatus.COMPLETED) {
            project.setCompletedAt(Instant.now());
        } else if (prevStatus == ProjectStatus.COMPLETED) {
            project.setCompletedAt(null);
        }
        project = projectRepository.save(project);
        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Project status changed to " + nextStatus.name()));

        projectStatusHistoryRepository.save(ProjectStatusHistory.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .oldStatus(prevStatus.name())
                .newStatus(nextStatus.name())
                .changedBy(ctx.user())
                .changeReason(reason.isBlank() ? null : reason)
                .changedAt(Instant.now())
                .build());

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_UPDATED)
                .category("STATUS")
                .categoryKey("status")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project status updated")
                .description("Changed status from " + formatProjectStatusLabel(prevStatus)
                        + " to " + formatProjectStatusLabel(nextStatus)
                        + (!reason.isBlank() ? " (" + reason + ")" : "") + ".")
                .actionText("updated project status")
                .targetTitle(project.getName())
                .subMeta(project.getName())
                .badgeType("STATUS")
                .dotColor(resolveProjectStatusDotColor(nextStatus))
                .iconType("project")
                .build());

        Set<UUID> stakeholders = new LinkedHashSet<>();
        if (project.getOwner() != null) stakeholders.add(project.getOwner().getId());
        if (project.getTeamLead() != null) stakeholders.add(project.getTeamLead().getId());
        for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(
                organization.getId(), project.getId(), STATUS_ACTIVE)) {
            if (pm.getUser() != null) stakeholders.add(pm.getUser().getId());
        }
        if (ctx.user() != null) {
            stakeholders.remove(ctx.user().getId());
        }
        if (!stakeholders.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    organization.getId(),
                    new ArrayList<>(stakeholders),
                    ctx.user() != null ? ctx.user().getId() : null,
                    ctx.user() != null ? ctx.user().getFullName() : "Project Manager",
                    "PROJECT_STATUS_CHANGED",
                    "PROJECTS",
                    "UPDATES",
                    "STATUS",
                    project.getPriority() != null ? project.getPriority() : "NORMAL",
                    project.getName() + " marked " + formatProjectStatusLabel(nextStatus),
                    project.getProjectCode() != null ? project.getProjectCode() : "Project Status",
                    null,
                    !reason.isBlank() ? reason : "Status changed from " + formatProjectStatusLabel(prevStatus) + " to " + formatProjectStatusLabel(nextStatus),
                    project.getName(),
                    project.getId(),
                    "PROJECT",
                    project.getId(),
                    project.getId(),
                    null,
                    null,
                    project.getDueDate() != null ? project.getDueDate().toString() : null,
                    "View Project",
                    "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false,
                    null,
                    null
            ));
        }

        ProjectItemDto resultDto = toProjectItemDto(project, "01");
        if ("PERSONAL".equalsIgnoreCase(organization.getAccountType()) && nextStatus == ProjectStatus.COMPLETED) {
            List<Task> projTasks = taskRepository.findByProjectIdWithDetails(project.getId());
            long openCount = projTasks.stream()
                    .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                    .count();
            long inReviewCount = projTasks.stream()
                    .filter(t -> t.getStatus() == TaskStatus.IN_REVIEW)
                    .count();
            List<String> warnings = new ArrayList<>();
            if (openCount > 0) {
                warnings.add(openCount + " open task(s) remain on this project");
            }
            if (inReviewCount > 0) {
                warnings.add(inReviewCount + " task(s) are still In review");
            }
            long activeIncompleteChecklists = checklistRepository != null
                    ? checklistRepository.countActiveIncompleteByProjectId(project.getId()) : 0L;
            if (activeIncompleteChecklists > 0) {
                warnings.add(activeIncompleteChecklists + " active incomplete checklist(s) are still linked to this project");
            }
            if (!warnings.isEmpty()) {
                resultDto.setWarnings(warnings);
            }
        }
        return resultDto;
    }

    @Transactional(readOnly = true)
    public List<ProjectStatusHistoryDto> getProjectStatusHistory(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }
        return projectStatusHistoryRepository.findByOrganizationIdAndProjectIdWithActor(organization.getId(), project.getId())
                .stream()
                .map(h -> ProjectStatusHistoryDto.builder()
                        .id(h.getId())
                        .projectId(project.getId())
                        .oldStatus(h.getOldStatus())
                        .newStatus(h.getNewStatus())
                        .changedByUserId(h.getChangedBy() != null ? h.getChangedBy().getId() : null)
                        .changedByName(h.getChangedBy() != null ? h.getChangedBy().getFullName() : "System")
                        .changeReason(h.getChangeReason())
                        .changedAt(h.getChangedAt())
                        .build())
                .toList();
    }

    @Transactional
    public ProjectDecisionResponseDto createProjectDecision(UUID projectId, CreateProjectDecisionRequestDto req) {
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Decision title is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        requireCanEditProjectSpecification(ctx, project);

        User decider = ctx.user();
        if (req.getDeciderId() != null) {
            decider = userRepository.findById(req.getDeciderId())
                    .orElseThrow(() -> new BadRequestException("Selected decider user not found"));
        }

        long count = projectDecisionRepository.findByProjectIdWithDecider(project.getId()).size();
        ProjectDecision decision = ProjectDecision.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .decisionCode(String.format("DEC-%03d", count + 1))
                .title(req.getTitle().trim())
                .subTitle(req.getSubTitle() != null && !req.getSubTitle().isBlank() ? req.getSubTitle().trim() : project.getName())
                .description(req.getDescription() != null ? req.getDescription().trim() : null)
                .status(DecisionStatus.PENDING)
                .dueDate(req.getDueDate())
                .decider(decider)
                .actionLabel(req.getActionLabel() != null && !req.getActionLabel().isBlank() ? req.getActionLabel().trim() : "Resolve")
                .indicatorColor("amber")
                .build();
        decision = projectDecisionRepository.save(decision);

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.DECISION_RECORDED)
                .category("DECISION")
                .categoryKey("decisions")
                .entityType("DECISION")
                .entityId(decision.getId())
                .targetCode(decision.getDecisionCode())
                .title("Decision requested")
                .description("Recorded decision \"" + decision.getTitle() + "\" for " + project.getName() + ".")
                .actionText("recorded decision")
                .targetTitle(decision.getTitle())
                .subMeta(project.getName())
                .badgeType("DECISION")
                .dotColor("amber")
                .iconType("decision")
                .build());

        return ProjectDecisionResponseDto.builder()
                .id(decision.getId())
                .projectId(project.getId())
                .decisionCode(decision.getDecisionCode())
                .title(decision.getTitle())
                .subTitle(decision.getSubTitle())
                .description(decision.getDescription())
                .status(decision.getStatus().name())
                .dueDate(decision.getDueDate())
                .deciderId(decider != null ? decider.getId() : null)
                .deciderName(decider != null ? decider.getFullName() : null)
                .actionLabel(decision.getActionLabel())
                .decidedAt(decision.getDecidedAt())
                .createdAt(decision.getCreatedAt())
                .build();
    }

    @Transactional
    public ProjectDocumentsDto.DocumentItemDto updateDocument(UUID projectId, UUID docId, UpdateProjectDocumentRequestDto req) {
        if (req == null) {
            throw new BadRequestException("Document update payload is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = projectDocumentRepository.findById(docId)
                .filter(d -> d.getOrganization().getId().equals(organization.getId())
                        && d.getProject() != null && d.getProject().getId().equals(project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + docId));
        if (!accessService.canViewProjectDocument(ctx, doc)) {
            throw new ForbiddenException("You do not have access to this document");
        }
        if (!accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("Only Team Leads, Project Leads, Department Heads, or Admins/Owners can edit this document");
        }

        String prevTitle = doc.getTitle();
        String prevCategory = doc.getCategory();
        String prevContent = doc.getContent();
        List<String> changed = new ArrayList<>();

        if (req.getTitle() != null && !req.getTitle().isBlank() && !Objects.equals(req.getTitle().trim(), prevTitle)) {
            doc.setTitle(req.getTitle().trim());
            changed.add("title");
        }
        if (req.getCategory() != null && !req.getCategory().isBlank() && !Objects.equals(req.getCategory().trim(), prevCategory)) {
            doc.setCategory(req.getCategory().trim());
            doc.setCategoryKey(req.getCategory().trim());
            changed.add("category");
        }
        if (req.getContent() != null && !Objects.equals(req.getContent(), prevContent)) {
            doc.setContent(req.getContent());
            changed.add("content");
        }
        if (req.getFileType() != null && !req.getFileType().isBlank()) {
            doc.setFileType(req.getFileType().trim());
        }
        if (req.getIsPinned() != null) {
            doc.setPinned(req.getIsPinned());
        }
        doc = projectDocumentRepository.save(doc);

        if (!changed.isEmpty()) {
            projectDocumentHistoryRepository.save(ProjectDocumentHistory.builder()
                    .id(UUID.randomUUID())
                    .organization(organization)
                    .project(project)
                    .document(doc)
                    .editor(ctx.user())
                    .action("EDITED")
                    .changedFields(String.join(", ", changed))
                    .previousTitle(prevTitle)
                    .newTitle(doc.getTitle())
                    .previousCategory(prevCategory)
                    .newCategory(doc.getCategory())
                    .previousContent(prevContent)
                    .newContent(doc.getContent())
                    .build());
        }

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.DOCUMENT_EDITED)
                .category("DOCUMENT")
                .categoryKey("documents")
                .entityType("DOCUMENT")
                .entityId(doc.getId())
                .targetCode(doc.getDocNumber())
                .title("Updated document")
                .description("Updated \"" + doc.getTitle() + "\" in " + project.getName() + ".")
                .actionText("updated document")
                .targetTitle(doc.getTitle())
                .subMeta(project.getName() + " / " + doc.getCategory())
                .badgeType("DOCUMENT")
                .dotColor("blue")
                .iconType("document")
                .build());

        return ProjectDocumentsDto.DocumentItemDto.builder()
                .id(doc.getId().toString())
                .title(doc.getTitle())
                .category(doc.getCategory())
                .categoryKey(doc.getCategoryKey())
                .updatedAt("Just now")
                .docNumber(doc.getDocNumber())
                .isSelected(true)
                .build();
    }

    @Transactional
    public void deleteDocument(UUID projectId, UUID docId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, organization.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = projectDocumentRepository.findById(docId)
                .filter(d -> d.getOrganization().getId().equals(organization.getId())
                        && d.getProject() != null && d.getProject().getId().equals(project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + docId));
        if (!accessService.canViewProjectDocument(ctx, doc)) {
            throw new ForbiddenException("You do not have access to this document");
        }
        boolean isAuthor = doc.getAuthor() != null && doc.getAuthor().getId().equals(ctx.user().getId());
        if (!isAuthor && !accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_DOCUMENTS,
                OrganizationAccessService.ACTION_DELETE, com.brick.security.PermissionScopeType.PROJECT, project.getId())) {
            throw new ForbiddenException("You do not have permission to delete this document");
        }
        var linkedTasks = taskLinkedDocumentRepository.findByDocumentIdWithTask(doc.getId());
        if (!linkedTasks.isEmpty()) {
            taskLinkedDocumentRepository.deleteAll(linkedTasks);
        }
        var docComments = projectDocumentCommentRepository.findByDocumentIdWithAuthor(doc.getId());
        if (!docComments.isEmpty()) {
            projectDocumentCommentRepository.deleteAll(docComments);
        }
        var docResources = projectDocumentResourceRepository.findByDocumentIdWithAddedBy(doc.getId());
        if (!docResources.isEmpty()) {
            projectDocumentResourceRepository.deleteAll(docResources);
        }
        var docHistory = projectDocumentHistoryRepository.findByDocumentIdWithEditorOrderByEditedAtDesc(doc.getId());
        if (!docHistory.isEmpty()) {
            projectDocumentHistoryRepository.deleteAll(docHistory);
        }
        projectDocumentRepository.delete(doc);
    }

    @Transactional(readOnly = true)
    public ProjectDocumentsDto.DocumentViewerDto getProjectDocumentDetail(UUID projectId, UUID docId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        return buildDocumentViewerDto(ctx, project, doc);
    }

    @Transactional
    public ProjectDocumentsDto.DocumentResourceDto addDocumentResource(
            UUID projectId, UUID docId, String resourceType, String label, String url) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        if (!accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("Only Team Leads, Project Leads, Department Heads, or Admins/Owners can attach resources to this document");
        }
        String rType = normalizeResourceType(resourceType);
        String validUrl = validateResourceUrl(url, rType);
        String cleanLabel = (label != null && !label.isBlank()) ? label.trim() : validUrl;
        if (cleanLabel.length() > 160) cleanLabel = cleanLabel.substring(0, 160);

        ProjectDocumentResource saved = projectDocumentResourceRepository.save(ProjectDocumentResource.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .project(project)
                .document(doc)
                .resourceType(rType)
                .label(cleanLabel)
                .url(validUrl)
                .addedBy(ctx.user())
                .build());

        return mapResourceDto(ctx, project, doc, saved);
    }

    @Transactional
    public ProjectDocumentsDto.DocumentResourceDto addDocumentImageUpload(
            UUID projectId, UUID docId, org.springframework.web.multipart.MultipartFile file, String label) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        if (!accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("Only Team Leads, Project Leads, Department Heads, or Admins/Owners can upload images to this document");
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Image file is required");
        }
        if (file.getSize() > 5L * 1024L * 1024L) {
            throw new BadRequestException("Image size must not exceed 5 MB");
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        String ext = switch (contentType) {
            case "image/png" -> ".png";
            case "image/jpeg", "image/jpg" -> ".jpg";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> throw new BadRequestException("Only PNG, JPEG, WEBP, or GIF images are allowed");
        };
        try {
            java.nio.file.Path dir = java.nio.file.Paths.get("uploads", "project-docs", doc.getId().toString());
            java.nio.file.Files.createDirectories(dir);
            String filename = UUID.randomUUID() + ext;
            java.nio.file.Files.copy(file.getInputStream(), dir.resolve(filename),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            String publicUrl = "/uploads/project-docs/" + doc.getId() + "/" + filename;
            String cleanLabel = (label != null && !label.isBlank()) ? label.trim()
                    : (file.getOriginalFilename() != null ? file.getOriginalFilename() : "Project Image");
            if (cleanLabel.length() > 160) cleanLabel = cleanLabel.substring(0, 160);

            ProjectDocumentResource saved = projectDocumentResourceRepository.save(ProjectDocumentResource.builder()
                    .id(UUID.randomUUID())
                    .organization(ctx.organization())
                    .project(project)
                    .document(doc)
                    .resourceType("IMAGE")
                    .label(cleanLabel)
                    .url(publicUrl)
                    .mimeType(contentType)
                    .fileSizeBytes(file.getSize())
                    .addedBy(ctx.user())
                    .build());
            return mapResourceDto(ctx, project, doc, saved);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to store uploaded image", e);
        }
    }

    @Transactional
    public void deleteDocumentResource(UUID projectId, UUID docId, UUID resourceId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        ProjectDocumentResource resource = projectDocumentResourceRepository.findByIdAndDocumentId(resourceId, doc.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found: " + resourceId));
        boolean isAdder = resource.getAddedBy() != null && resource.getAddedBy().getId().equals(ctx.user().getId());
        boolean isDocAuthor = doc.getAuthor() != null && doc.getAuthor().getId().equals(ctx.user().getId());
        if (!isAdder && !isDocAuthor && !accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to delete this resource");
        }
        projectDocumentResourceRepository.delete(resource);
    }

    @Transactional
    public ProjectDocumentsDto.DocumentCommentDto addDocumentComment(
            UUID projectId, UUID docId, UUID parentCommentId, String body) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Comment body is required");
        }
        String cleanBody = body.trim();
        if (cleanBody.length() > 2000) {
            throw new BadRequestException("Comment must not exceed 2000 characters");
        }
        if (parentCommentId != null) {
            projectDocumentCommentRepository.findByIdAndDocumentId(parentCommentId, doc.getId())
                    .orElseThrow(() -> new BadRequestException("Parent comment not found in this document"));
        }

        ProjectDocumentComment saved = projectDocumentCommentRepository.save(ProjectDocumentComment.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .project(project)
                .document(doc)
                .author(ctx.user())
                .parentCommentId(parentCommentId)
                .body(cleanBody)
                .build());

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(ctx.organization())
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.COMMENT_ADDED)
                .category("DOCUMENT")
                .categoryKey("documents")
                .entityType("DOCUMENT")
                .entityId(doc.getId())
                .targetCode(doc.getDocNumber())
                .title("Commented on document")
                .description("Commented on \"" + doc.getTitle() + "\"")
                .actionText("commented on document")
                .targetTitle(doc.getTitle())
                .subMeta(project.getName() + " / " + doc.getCategory())
                .badgeType("DOCUMENT")
                .dotColor("blue")
                .build());

        return mapCommentDto(ctx, project, saved);
    }

    @Transactional
    public void deleteDocumentComment(UUID projectId, UUID docId, UUID commentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        ProjectDocumentComment comment = projectDocumentCommentRepository.findByIdAndDocumentId(commentId, doc.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
        boolean isAuthor = comment.getAuthor() != null && comment.getAuthor().getId().equals(ctx.user().getId());
        if (!isAuthor && !accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to delete this comment");
        }
        projectDocumentCommentRepository.delete(comment);
    }

    private ProjectDocument resolveDocumentInProject(AccessContext ctx, Project project, UUID docId) {
        ProjectDocument doc = projectDocumentRepository.findById(docId)
                .filter(d -> d.getOrganization().getId().equals(ctx.organization().getId())
                        && d.getProject() != null && d.getProject().getId().equals(project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + docId));
        if (!accessService.canViewProjectDocument(ctx, doc)) {
            throw new ForbiddenException("You do not have access to this document");
        }
        return doc;
    }

    private ProjectDocumentsDto.DocumentViewerDto buildDocumentViewerDto(
            AccessContext ctx, Project project, ProjectDocument activeDoc) {
        Instant docTimestamp = activeDoc.getUpdatedAt() != null ? activeDoc.getUpdatedAt() : activeDoc.getCreatedAt();
        LocalDate docDate = docTimestamp != null
                ? docTimestamp.atZone(ZoneId.systemDefault()).toLocalDate()
                : LocalDate.now(ZoneId.systemDefault());
        String savedStatus = docTimestamp != null
                ? "Saved " + docDate.format(DATE_FMT_D_MMM_YYYY)
                : "Saved in workspace";
        List<ProjectDocumentsDto.DocumentResourceDto> resources = projectDocumentResourceRepository
                .findByDocumentIdWithAddedBy(activeDoc.getId()).stream()
                .map(r -> mapResourceDto(ctx, project, activeDoc, r))
                .toList();
        List<ProjectDocumentsDto.DocumentCommentDto> comments = projectDocumentCommentRepository
                .findByDocumentIdWithAuthor(activeDoc.getId()).stream()
                .map(c -> mapCommentDto(ctx, project, c))
                .toList();
        List<ProjectDocumentsDto.DocumentHistoryDto> history = projectDocumentHistoryRepository
                .findByDocumentIdWithEditorOrderByEditedAtDesc(activeDoc.getId()).stream()
                .map(this::mapHistoryDto)
                .toList();

        return ProjectDocumentsDto.DocumentViewerDto.builder()
                .id(activeDoc.getId().toString())
                .docNumber(activeDoc.getDocNumber())
                .title(activeDoc.getTitle())
                .category(activeDoc.getCategory())
                .categoryKey(activeDoc.getCategoryKey())
                .date(docDate.format(DATE_FMT_D_MMM_YYYY))
                .team(project.getName())
                .authorName(activeDoc.getAuthor() != null ? activeDoc.getAuthor().getFullName() : null)
                .savedStatus(savedStatus)
                .canEditDocument(accessService.canEditProject(ctx, project))
                .discussionParagraph1(activeDoc.getContent() != null ? activeDoc.getContent() : "")
                .discussionHighlighted(null)
                .discussionParagraph2Remainder(null)
                .collaborators(List.of())
                .attendees(List.of())
                .resources(resources)
                .comments(comments)
                .history(history)
                .build();
    }

    @Transactional(readOnly = true)
    public List<ProjectDocumentsDto.DocumentHistoryDto> getProjectDocumentHistory(UUID projectId, UUID docId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        ProjectDocument doc = resolveDocumentInProject(ctx, project, docId);
        return projectDocumentHistoryRepository.findByDocumentIdWithEditorOrderByEditedAtDesc(doc.getId()).stream()
                .map(this::mapHistoryDto)
                .toList();
    }

    private ProjectDocumentsDto.DocumentHistoryDto mapHistoryDto(ProjectDocumentHistory h) {
        User editor = h.getEditor();
        String name = editor != null && editor.getFullName() != null ? editor.getFullName() : "Member";
        return ProjectDocumentsDto.DocumentHistoryDto.builder()
                .id(h.getId().toString())
                .editorId(editor != null ? editor.getId().toString() : null)
                .editorName(name)
                .editorInitials(OrganizationAccessService.computeInitials(name))
                .action(h.getAction())
                .changedFields(h.getChangedFields())
                .previousTitle(h.getPreviousTitle())
                .newTitle(h.getNewTitle())
                .previousCategory(h.getPreviousCategory())
                .newCategory(h.getNewCategory())
                .previousContent(h.getPreviousContent())
                .newContent(h.getNewContent())
                .editedAt(h.getEditedAt() != null ? h.getEditedAt().toString() : null)
                .build();
    }

    private ProjectDocumentsDto.DocumentResourceDto mapResourceDto(
            AccessContext ctx, Project project, ProjectDocument doc, ProjectDocumentResource r) {
        boolean isAdder = r.getAddedBy() != null && r.getAddedBy().getId().equals(ctx.user().getId());
        boolean isDocAuthor = doc.getAuthor() != null && doc.getAuthor().getId().equals(ctx.user().getId());
        boolean canDel = isAdder || isDocAuthor || accessService.canEditProject(ctx, project);
        return ProjectDocumentsDto.DocumentResourceDto.builder()
                .id(r.getId().toString())
                .resourceType(r.getResourceType())
                .label(r.getLabel())
                .url(r.getUrl())
                .mimeType(r.getMimeType())
                .addedByName(r.getAddedBy() != null ? r.getAddedBy().getFullName() : "Team Member")
                .createdAt(r.getCreatedAt() != null ? r.getCreatedAt().toString() : null)
                .canDelete(canDel)
                .build();
    }

    private ProjectDocumentsDto.DocumentCommentDto mapCommentDto(
            AccessContext ctx, Project project, ProjectDocumentComment c) {
        User author = c.getAuthor();
        String name = author != null && author.getFullName() != null ? author.getFullName() : "Member";
        boolean isAuthor = author != null && author.getId().equals(ctx.user().getId());
        boolean canDel = isAuthor || accessService.canEditProject(ctx, project);
        return ProjectDocumentsDto.DocumentCommentDto.builder()
                .id(c.getId().toString())
                .parentCommentId(c.getParentCommentId() != null ? c.getParentCommentId().toString() : null)
                .authorId(author != null ? author.getId().toString() : null)
                .authorName(name)
                .authorInitials(OrganizationAccessService.computeInitials(name))
                .body(c.getBody())
                .createdAt(c.getCreatedAt() != null ? c.getCreatedAt().toString() : null)
                .canDelete(canDel)
                .build();
    }

    private String normalizeResourceType(String raw) {
        if (raw == null || raw.isBlank()) return "URL";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        if (!"IMAGE".equals(up) && !"URL".equals(up)) {
            throw new BadRequestException("resourceType must be IMAGE or URL");
        }
        return up;
    }

    private String validateResourceUrl(String rawUrl, String resourceType) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("URL is required");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 1000) {
            throw new BadRequestException("URL must not exceed 1000 characters");
        }
        if ("IMAGE".equals(resourceType) && trimmed.startsWith("/uploads/project-docs/")) {
            return trimmed;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            throw new BadRequestException("URL must start with https:// or http://");
        }
        return trimmed;
    }
}
