package com.brick.profile.service;

import com.brick.activity.repository.ActivityEventRepository;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.common.exception.ForbiddenException;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.profile.dto.RoleProfileContextDto.*;
import com.brick.profile.overview.repository.TimesheetRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.OrganizationAccessService.ManagerScopeSnapshot;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamActivityRepository;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Computes strictly authorized role-specific operational tabs for the Profile page
 * (My Team, My Department, Organization Performance, HR / Operations) without exposing
 * out-of-scope records or unrelated employee private fields.
 */
@Service
@RequiredArgsConstructor
public class RoleProfileContextService {

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final OrganizationAccessService accessService;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final TeamActivityRepository teamActivityRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TaskRepository taskRepository;
    private final ActivityEventRepository activityEventRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final TimesheetRepository timesheetRepository;

    @Transactional(readOnly = true)
    public TeamRoleContextDto getTeamContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        UUID orgId = org.getId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<Team> visibleTeams = teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .filter(t -> accessService.canViewTeam(ctx, t))
                .toList();

        List<Task> orgTasks = taskRepository.findByOrganizationId(orgId);
        List<Project> orgProjects = projectRepository.findByOrganizationIdWithDetails(orgId);
        Map<UUID, Instant> leadSinceMap = new HashMap<>();
        if (ctx.employee() != null) {
            for (TeamLeadAssignment tla : teamLeadAssignmentRepository
                    .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, ctx.employee().getId())) {
                leadSinceMap.put(tla.getTeam().getId(), tla.getAssignedAt());
            }
        }

        List<TeamLeadershipSummaryDto> teamSummaries = new ArrayList<>();
        Set<UUID> distinctMemberIds = new HashSet<>();
        Set<UUID> distinctProjectIds = new HashSet<>();
        Set<UUID> distinctTaskIds = new HashSet<>();
        Set<UUID> distinctDoneTaskIds = new HashSet<>();
        Set<UUID> distinctOverdueTaskIds = new HashSet<>();
        boolean canManageAny = false;

        for (Team t : visibleTeams) {
            boolean isLeader = accessService.isTeamLeader(ctx, t);
            boolean canManage = accessService.canEditTeam(ctx, t);
            canManageAny |= canManage;

            List<TeamMember> activeMembers = teamMemberRepository.findByTeamIdWithEmployee(t.getId());
            Set<UUID> teamProjIds = resolveTeamProjectIds(ctx, orgId, t.getId(), orgProjects);
            Set<UUID> memberUserIds = new HashSet<>();
            for (TeamMember tm : activeMembers) {
                distinctMemberIds.add(tm.getEmployee().getId());
                if (tm.getEmployee().getUser() != null) {
                    memberUserIds.add(tm.getEmployee().getUser().getId());
                }
            }
            distinctProjectIds.addAll(teamProjIds);

            List<Task> teamTasks = orgTasks.stream()
                    .filter(tk -> {
                        boolean matchProj = tk.getProject() != null && teamProjIds.contains(tk.getProject().getId());
                        boolean matchAssignee = tk.getAssignee() != null && memberUserIds.contains(tk.getAssignee().getId());
                        return (matchProj || matchAssignee) && accessService.canViewTask(ctx, tk);
                    })
                    .toList();

            int completed = 0;
            int overdue = 0;
            Map<UUID, int[]> memberStats = new HashMap<>();
            for (Task tk : teamTasks) {
                distinctTaskIds.add(tk.getId());
                boolean isDone = tk.getStatus() == TaskStatus.COMPLETED;
                boolean isOpen = tk.getStatus() != null && tk.getStatus().isOpen();
                boolean isOver = isOpen && tk.getDueDate() != null && tk.getDueDate().isBefore(today);
                if (isDone) {
                    completed++;
                    distinctDoneTaskIds.add(tk.getId());
                }
                if (isOver) {
                    overdue++;
                    distinctOverdueTaskIds.add(tk.getId());
                }
                if (tk.getAssignee() != null) {
                    int[] arr = memberStats.computeIfAbsent(tk.getAssignee().getId(), k -> new int[4]);
                    arr[0]++;
                    if (isOpen) arr[1]++;
                    if (isDone) arr[2]++;
                    if (isOver) arr[3]++;
                }
            }

            List<MemberWorkloadRowDto> workload = (canManage || isLeader)
                    ? activeMembers.stream().map(tm -> {
                        UUID uid = tm.getEmployee().getUser() != null ? tm.getEmployee().getUser().getId() : null;
                        int[] st = uid != null ? memberStats.getOrDefault(uid, new int[4]) : new int[4];
                        return MemberWorkloadRowDto.builder()
                                .employeeId(tm.getEmployee().getId())
                                .fullName(tm.getEmployee().getFullName())
                                .memberRole(tm.getMemberRole())
                                .assignedTasks(st[0])
                                .openTasks(st[1])
                                .completedTasks(st[2])
                                .overdueTasks(st[3])
                                .build();
                    }).toList()
                    : List.of();

            List<RoleActivitySummaryDto> teamActivity = teamActivityRepository
                    .findByTeamIdAndOrganizationIdOrderByCreatedAtDesc(t.getId(), orgId, PageRequest.of(0, 6))
                    .getContent().stream()
                    .map(a -> RoleActivitySummaryDto.builder()
                            .id(a.getId())
                            .summary(a.getSummary())
                            .actorName(a.getActorName())
                            .category(a.getActionType())
                            .timestamp(a.getCreatedAt())
                            .build())
                    .toList();

            Double rate = teamTasks.isEmpty() ? null : round1((completed * 100.0) / teamTasks.size());
            String roleInTeam = isLeader ? "Team Lead" : (canManage ? "Manager" : "Member");

            teamSummaries.add(TeamLeadershipSummaryDto.builder()
                    .teamId(t.getId())
                    .teamCode(t.getCode())
                    .teamName(t.getName())
                    .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : "Workspace")
                    .myRoleInTeam(roleInTeam)
                    .leader(isLeader)
                    .leadSince(leadSinceMap.get(t.getId()))
                    .teamLeadName(t.getTeamLead() != null ? t.getTeamLead().getFullName() : "Unassigned")
                    .assistantLeadName(t.getAssistantTeamLead() != null ? t.getAssistantTeamLead().getFullName() : null)
                    .memberCount(activeMembers.size())
                    .activeProjectsCount(teamProjIds.size())
                    .totalTasksCount(teamTasks.size())
                    .completedTasksCount(completed)
                    .overdueTasksCount(overdue)
                    .completionRatePercent(rate)
                    .memberWorkload(workload)
                    .recentActivity(teamActivity)
                    .build());
        }

        Double overallRate = distinctTaskIds.isEmpty() ? null : round1((distinctDoneTaskIds.size() * 100.0) / distinctTaskIds.size());
        return TeamRoleContextDto.builder()
                .canManageAnyTeam(canManageAny)
                .teamCount(teamSummaries.size())
                .totalMembers(distinctMemberIds.size())
                .activeProjects(distinctProjectIds.size())
                .totalTasks(distinctTaskIds.size())
                .completedTasks(distinctDoneTaskIds.size())
                .overdueTasks(distinctOverdueTaskIds.size())
                .completionRatePercent(overallRate)
                .teams(teamSummaries)
                .build();
    }

    @Transactional(readOnly = true)
    public DepartmentRoleContextDto getDepartmentContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!canAccessDepartmentContext(ctx)) {
            throw new ForbiddenException("Department management context requires Department Head, Manager, Admin, or Owner authority");
        }
        Organization org = ctx.organization();
        UUID orgId = org.getId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<Department> scopedDepts = departmentRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .filter(d -> {
                    if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) return true;
                    if (ctx.role() == MembershipRole.MANAGER) return accessService.isDepartmentInManagerScope(ctx, d);
                    return accessService.isDepartmentLeader(ctx, d);
                })
                .toList();

        List<Team> allOrgTeams = teamRepository.findByOrganizationIdWithDetails(orgId);
        List<Project> orgProjects = projectRepository.findByOrganizationIdWithDetails(orgId);
        List<Task> orgTasks = taskRepository.findByOrganizationId(orgId);

        List<DepartmentScopeSummaryDto> summaries = new ArrayList<>();
        Set<UUID> allMembers = new HashSet<>();
        int totalTeams = 0;
        Set<UUID> allActiveProjs = new HashSet<>();
        Set<UUID> allTasks = new HashSet<>();
        Set<UUID> allCompletedTasks = new HashSet<>();
        Set<UUID> allOverdueTasks = new HashSet<>();

        for (Department dept : scopedDepts) {
            List<DepartmentMember> deptMembers = departmentMemberRepository.findByDepartmentIdAndStatusWithEmployee(dept.getId(), STATUS_ACTIVE);
            deptMembers.forEach(dm -> allMembers.add(dm.getEmployee().getId()));

            List<Team> deptTeams = allOrgTeams.stream()
                    .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus())
                            && t.getDepartment() != null && Objects.equals(t.getDepartment().getId(), dept.getId())
                            && accessService.canViewTeam(ctx, t))
                    .toList();
            totalTeams += deptTeams.size();

            Set<UUID> deptProjIds = new HashSet<>();
            for (Project p : orgProjects) {
                if (Objects.equals(p.getDepartmentId(), dept.getId())
                        && accessService.canViewProject(ctx, p)) {
                    deptProjIds.add(p.getId());
                    if (isProjectActive(p)) allActiveProjs.add(p.getId());
                }
            }
            for (Team dt : deptTeams) {
                deptProjIds.addAll(resolveTeamProjectIds(ctx, orgId, dt.getId(), orgProjects));
            }

            Set<UUID> deptMemberUserIds = new HashSet<>();
            for (DepartmentMember dm : deptMembers) {
                if (dm.getEmployee().getUser() != null) deptMemberUserIds.add(dm.getEmployee().getUser().getId());
            }

            int deptDone = 0;
            int deptOverdue = 0;
            List<Task> deptTasks = new ArrayList<>();
            for (Task tk : orgTasks) {
                boolean matchProj = tk.getProject() != null && deptProjIds.contains(tk.getProject().getId());
                boolean matchUser = tk.getAssignee() != null && deptMemberUserIds.contains(tk.getAssignee().getId());
                if ((matchProj || matchUser) && accessService.canViewTask(ctx, tk)) {
                    deptTasks.add(tk);
                    allTasks.add(tk.getId());
                    if (tk.getStatus() == TaskStatus.COMPLETED) {
                        deptDone++;
                        allCompletedTasks.add(tk.getId());
                    }
                    if (tk.getStatus() != null && tk.getStatus().isOpen() && tk.getDueDate() != null && tk.getDueDate().isBefore(today)) {
                        deptOverdue++;
                        allOverdueTasks.add(tk.getId());
                    }
                }
            }

            List<DepartmentTeamRowDto> teamRows = deptTeams.stream()
                    .map(t -> {
                        int mCount = teamMemberRepository.findByTeamIdWithEmployee(t.getId()).size();
                        Set<UUID> tProjIds = resolveTeamProjectIds(ctx, orgId, t.getId(), orgProjects);
                        int openT = (int) orgTasks.stream()
                                .filter(tk -> tk.getStatus() != null && tk.getStatus().isOpen()
                                        && tk.getProject() != null && tProjIds.contains(tk.getProject().getId())
                                        && accessService.canViewTask(ctx, tk))
                                .count();
                        return DepartmentTeamRowDto.builder()
                                .teamId(t.getId())
                                .teamName(t.getName())
                                .teamLeadName(t.getTeamLead() != null ? t.getTeamLead().getFullName() : "Unassigned")
                                .memberCount(mCount)
                                .openTasksCount(openT)
                                .build();
                    })
                    .toList();

            List<RoleActivitySummaryDto> recentAct = activityEventRepository
                    .findRecentByOrganizationId(orgId, PageRequest.of(0, 40))
                    .stream()
                    .filter(ev -> "DEPARTMENT".equalsIgnoreCase(ev.getEntityType()) && Objects.equals(ev.getEntityId(), dept.getId()))
                    .limit(6)
                    .map(ev -> RoleActivitySummaryDto.builder()
                            .id(ev.getId())
                            .summary(ev.getTitle())
                            .actorName(ev.getActor() != null ? ev.getActor().getFullName() : "System")
                            .category(ev.getCategoryKey())
                            .timestamp(ev.getEventTimestamp())
                            .build())
                    .toList();

            String headName = dept.getHeadEmployee() != null ? dept.getHeadEmployee().getFullName()
                    : (dept.getDepartmentHead() != null ? dept.getDepartmentHead().getFullName() : "Unassigned");
            String myDeptRole = accessService.isDepartmentLeader(ctx, dept) ? "Department Head"
                    : (ctx.role() == MembershipRole.OWNER ? "Business Unit Owner" : "Manager");

            summaries.add(DepartmentScopeSummaryDto.builder()
                    .departmentId(dept.getId())
                    .departmentCode(dept.getDepartmentCode())
                    .departmentName(dept.getName())
                    .departmentHeadName(headName)
                    .myRoleInDepartment(myDeptRole)
                    .memberCount(deptMembers.size())
                    .teamCount(deptTeams.size())
                    .activeProjectsCount(deptProjIds.size())
                    .totalTasksCount(deptTasks.size())
                    .completedTasksCount(deptDone)
                    .overdueTasksCount(deptOverdue)
                    .completionRatePercent(deptTasks.isEmpty() ? null : round1((deptDone * 100.0) / deptTasks.size()))
                    .teams(teamRows)
                    .recentActivity(recentAct)
                    .build());
        }

        return DepartmentRoleContextDto.builder()
                .canManageDepartment(true)
                .departmentsCount(summaries.size())
                .totalMembers(allMembers.size())
                .totalTeams(totalTeams)
                .activeProjects(allActiveProjs.size())
                .completedTasks(allCompletedTasks.size())
                .overdueTasks(allOverdueTasks.size())
                .completionRatePercent(allTasks.isEmpty() ? null : round1((allCompletedTasks.size() * 100.0) / allTasks.size()))
                .departments(summaries)
                .build();
    }

    @Transactional(readOnly = true)
    public OrganizationRoleContextDto getOrganizationContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!canAccessOrganizationContext(ctx)) {
            throw new ForbiddenException("Organization performance view requires Business Unit Owner, Admin, or Manager authority");
        }
        Organization org = ctx.organization();
        UUID orgId = org.getId();
        boolean isOwner = ctx.role() == MembershipRole.OWNER;
        boolean isAdmin = ctx.role() == MembershipRole.ADMIN;
        ManagerScopeSnapshot mgrScope = accessService.loadManagerScope(ctx);
        boolean orgWide = isOwner || isAdmin || mgrScope.orgWide();

        List<Department> visibleDepts = departmentRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()) && accessService.canViewDepartment(ctx, d))
                .toList();
        List<Team> visibleTeams = teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()) && accessService.canViewTeam(ctx, t))
                .toList();
        List<Employee> visibleEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId).stream()
                .filter(e -> STATUS_ACTIVE.equalsIgnoreCase(e.getStatus()) && accessService.canViewEmployee(ctx, e))
                .toList();
        List<Project> visibleProjects = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<Task> visibleTasks = taskRepository.findByOrganizationId(orgId).stream()
                .filter(t -> accessService.canViewTask(ctx, t))
                .toList();

        long activeProj = visibleProjects.stream().filter(this::isProjectActive).count();
        long completedProj = visibleProjects.stream().filter(p -> p.getStatus() == ProjectStatus.COMPLETED).count();
        long completedTasks = visibleTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long deadlineTasks = visibleTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getDueDate() != null).count();
        long onTimeTasks = visibleTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getDueDate() != null
                && t.getCompletedAt() != null
                && !LocalDate.ofInstant(t.getCompletedAt(), ZoneOffset.UTC).isAfter(t.getDueDate())).count();

        long pendingInvites = 0L;

        long pendingTimesheets = orgWide ? countPendingTimesheetsForScope(orgId, null) : 0L;

        List<LeadershipAssignmentSummaryDto> leadership = new ArrayList<>();
        for (Department d : visibleDepts) {
            String hName = d.getHeadEmployee() != null ? d.getHeadEmployee().getFullName()
                    : (d.getDepartmentHead() != null ? d.getDepartmentHead().getFullName() : "Unassigned");
            leadership.add(LeadershipAssignmentSummaryDto.builder()
                    .level("Department")
                    .unitName(d.getName())
                    .leaderName(hName)
                    .roleLabel("Department Head")
                    .build());
        }
        for (Team t : visibleTeams) {
            leadership.add(LeadershipAssignmentSummaryDto.builder()
                    .level("Team")
                    .unitName(t.getName())
                    .leaderName(t.getTeamLead() != null ? t.getTeamLead().getFullName() : "Unassigned")
                    .roleLabel("Team Lead")
                    .build());
        }

        List<RoleActivitySummaryDto> orgActivity = activityEventRepository
                .findRecentByOrganizationId(orgId, PageRequest.of(0, 20))
                .stream()
                .filter(ev -> accessService.canViewActivityEvent(ctx, ev))
                .limit(10)
                .map(ev -> RoleActivitySummaryDto.builder()
                        .id(ev.getId())
                        .summary(ev.getTitle())
                        .actorName(ev.getActor() != null ? ev.getActor().getFullName() : "System")
                        .category(ev.getCategoryKey())
                        .timestamp(ev.getEventTimestamp())
                        .build())
                .toList();

        return OrganizationRoleContextDto.builder()
                .organizationName(org.getName())
                .scopeLabel(orgWide ? "Business-Unit Scope" : "Assigned Manager Scope")
                .orgWide(orgWide)
                .canManageOrganization(accessService.canManageOrganizationAdmin(ctx))
                .departmentsCount(visibleDepts.size())
                .teamsCount(visibleTeams.size())
                .employeesCount(visibleEmployees.size())
                .activeProjectsCount(activeProj)
                .completedProjectsCount(completedProj)
                .totalTasksCount(visibleTasks.size())
                .completedTasksCount(completedTasks)
                .onTimeCompletionRate(deadlineTasks > 0 ? round1((onTimeTasks * 100.0) / deadlineTasks) : null)
                .pendingInvitationsCount(pendingInvites)
                .pendingTimesheetsCount(pendingTimesheets)
                .leadershipAssignments(leadership)
                .recentActivity(orgActivity)
                .build();
    }

    @Transactional(readOnly = true)
    public HrRoleContextDto getHrContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.role() != MembershipRole.OWNER && !accessService.isHrOrOperations(ctx)) {
            throw new ForbiddenException("HR profile view requires HR / Operations or Owner authorization");
        }
        Organization org = ctx.organization();
        UUID orgId = org.getId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<Employee> allEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        long active = allEmployees.stream().filter(e -> STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())).count();
        long suspended = allEmployees.stream().filter(e -> "SUSPENDED".equalsIgnoreCase(e.getStatus())).count();
        long deactivated = allEmployees.stream().filter(e -> "DEACTIVATED".equalsIgnoreCase(e.getStatus())).count();

        long pendingInvites = 0L;
        long presentToday = attendanceRecordRepository.countByOrganizationIdAndAttendanceDateAndStatusIn(
                orgId, today, List.of(AttendanceStatus.PRESENT, AttendanceStatus.HALF_DAY));
        long onLeaveToday = attendanceRecordRepository.countByOrganizationIdAndAttendanceDateAndStatusIn(
                orgId, today, List.of(AttendanceStatus.ON_LEAVE));

        List<HrEmployeeSummaryDto> summaries = allEmployees.stream()
                .limit(40)
                .map(e -> HrEmployeeSummaryDto.builder()
                        .employeeId(e.getId())
                        .employeeCode(e.getEmployeeIdNumber())
                        .fullName(e.getFullName())
                        .departmentName(e.getDepartment() != null ? e.getDepartment().getName() : e.getDepartmentName())
                        .jobTitle(e.getJobTitle())
                        .status(e.getStatus())
                        .joiningDate(e.getJoiningDate())
                        .build())
                .toList();

        List<RoleActivitySummaryDto> hrActivity = activityEventRepository
                .findRecentByOrganizationId(orgId, PageRequest.of(0, 30))
                .stream()
                .filter(ev -> "EMPLOYEE".equalsIgnoreCase(ev.getEntityType()) || "INVITATION".equalsIgnoreCase(ev.getEntityType()))
                .limit(10)
                .map(ev -> RoleActivitySummaryDto.builder()
                        .id(ev.getId())
                        .summary(ev.getTitle())
                        .actorName(ev.getActor() != null ? ev.getActor().getFullName() : "System")
                        .category(ev.getCategoryKey())
                        .timestamp(ev.getEventTimestamp())
                        .build())
                .toList();

        return HrRoleContextDto.builder()
                .activeEmployeesCount(active)
                .suspendedEmployeesCount(suspended)
                .deactivatedEmployeesCount(deactivated)
                .pendingInvitationsCount(pendingInvites)
                .presentTodayCount(presentToday)
                .onLeaveTodayCount(onLeaveToday)
                .employees(summaries)
                .recentLifecycleActivity(hrActivity)
                .build();
    }

    public boolean canAccessDepartmentContext(AccessContext ctx) {
        if (ctx == null) return false;
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) return true;
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.loadManagerScope(ctx).hasAnyScope();
        }
        return accessService.isDepartmentHeadOrAssistant(ctx);
    }

    public boolean canAccessOrganizationContext(AccessContext ctx) {
        if (ctx == null) return false;
        return ctx.role() == MembershipRole.OWNER
                || ctx.role() == MembershipRole.ADMIN
                || (ctx.role() == MembershipRole.MANAGER && accessService.loadManagerScope(ctx).hasAnyScope());
    }

    private Set<UUID> resolveTeamProjectIds(AccessContext ctx, UUID orgId, UUID teamId, List<Project> orgProjects) {
        Set<UUID> ids = new HashSet<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdInWithDetails(orgId, List.of(teamId))) {
            if (pta.getProject() != null && accessService.canViewProject(ctx, pta.getProject())) {
                ids.add(pta.getProject().getId());
            }
        }
        for (Project p : orgProjects) {
            if (Objects.equals(p.getTeamId(), teamId) && accessService.canViewProject(ctx, p)) {
                ids.add(p.getId());
            }
        }
        return ids;
    }

    private long countPendingTimesheetsForScope(UUID orgId, UUID filterUserId) {
        return filterUserId != null
                ? timesheetRepository.countByOrganizationIdAndUserIdAndStatusIgnoreCase(orgId, filterUserId, "PENDING")
                : timesheetRepository.countByOrganizationIdAndStatusIgnoreCase(orgId, "PENDING");
    }

    private boolean isProjectActive(Project p) {
        return p.getStatus() == ProjectStatus.ACTIVE
                || p.getStatus() == ProjectStatus.ON_HOLD;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
