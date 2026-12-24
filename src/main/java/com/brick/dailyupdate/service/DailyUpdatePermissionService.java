package com.brick.dailyupdate.service;

import com.brick.common.exception.ForbiddenException;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DailyUpdatePermissionService {

    private final OrganizationAccessService accessService;
    private final EmployeeRepository employeeRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final OrganizationMembershipRepository membershipRepository;

    @Transactional(readOnly = true)
    public boolean canSubmitToProject(AccessContext ctx, Project project) {
        if (ctx == null || project == null) return false;
        if (!Objects.equals(ctx.organization().getId(), project.getOrganization().getId())) return false;
        return accessService.canViewProject(ctx, project);
    }

    @Transactional(readOnly = true)
    public boolean canReviewProjectUpdates(AccessContext ctx, Project project) {
        if (ctx == null || project == null) return false;
        if (!Objects.equals(ctx.organization().getId(), project.getOrganization().getId())) return false;

        UUID userId = ctx.user().getId();
        if (project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), userId)) {
            return true;
        }
        if (project.getDepartmentId() != null && ctx.employee() != null) {
            Optional<Department> deptOpt = departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), ctx.organization().getId());
            if (deptOpt.isPresent() && accessService.isDepartmentLeader(ctx, deptOpt.get())) {
                return true;
            }
        }
        for (Team t : resolveProjectTeams(ctx.organization().getId(), project)) {
            if (accessService.isTeamLeader(ctx, t)
                    || (t.getDepartment() != null && accessService.isDepartmentLeader(ctx, t.getDepartment()))) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canViewDailyUpdate(AccessContext ctx, DailyUpdate update) {
        if (ctx == null || update == null) return false;
        if (update.isPersonalCheckin()) return false;
        if (!Objects.equals(ctx.organization().getId(), update.getOrganization().getId())) return false;

        UUID callerId = ctx.user().getId();
        if (update.getUser() != null && Objects.equals(update.getUser().getId(), callerId)) {
            return true;
        }
        // Unsubmitted drafts/not-started updates are strictly private to the author
        DailyUpdateStatus st = update.getStatus();
        if (st == null
                || st == DailyUpdateStatus.DRAFT
                || st == DailyUpdateStatus.NOT_STARTED
                || st == DailyUpdateStatus.PENDING_SUBMISSION) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (canReviewDailyUpdate(ctx, update)) {
            return true;
        }
        if (update.getProject() != null && accessService.canViewProject(ctx, update.getProject())) {
            return true;
        }
        if (ctx.employee() != null && update.getUser() != null) {
            Optional<Employee> authorEmpOpt = employeeRepository.findByOrganizationIdAndUserId(
                    ctx.organization().getId(), update.getUser().getId());
            if (authorEmpOpt.isPresent()
                    && sharesActiveTeam(ctx.organization().getId(), ctx.employee().getId(), authorEmpOpt.get().getId())) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canReviewDailyUpdate(AccessContext ctx, DailyUpdate update) {
        if (ctx == null || update == null) return false;
        if (update.isPersonalCheckin()) return false;
        if (!Objects.equals(ctx.organization().getId(), update.getOrganization().getId())) return false;

        UUID callerId = ctx.user().getId();
        Project project = update.getProject();
        if (project != null && project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), callerId)) {
            return true;
        }

        User author = update.getUser();
        if (author == null) return false;
        Optional<Employee> authorEmpOpt = employeeRepository.findByOrganizationIdAndUserId(ctx.organization().getId(), author.getId());

        if (authorEmpOpt.isPresent()) {
            Employee authorEmp = authorEmpOpt.get();
            if (accessService.isEmployeeInLedDepartment(ctx, authorEmp)) {
                return true;
            }
            if (ctx.employee() != null && leadsUsersSharedTeam(ctx.organization().getId(), ctx.employee().getId(), authorEmp.getId())) {
                return true;
            }
        }

        if (project != null && ctx.employee() != null) {
            if (project.getTeamId() != null) {
                Optional<Team> directTeamOpt = teamRepository.findByIdAndOrganizationId(project.getTeamId(), ctx.organization().getId());
                if (directTeamOpt.isPresent()) {
                    Team dt = directTeamOpt.get();
                    if (accessService.isTeamLeader(ctx, dt)
                            || (dt.getDepartment() != null && accessService.isDepartmentLeader(ctx, dt.getDepartment()))) {
                        return true;
                    }
                }
            }
            if (project.getDepartmentId() != null) {
                Optional<Department> deptOpt = departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), ctx.organization().getId());
                if (deptOpt.isPresent() && accessService.isDepartmentLeader(ctx, deptOpt.get())) {
                    return true;
                }
            }
            for (var link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
                if (link.getTeam() != null && (accessService.isTeamLeader(ctx, link.getTeam())
                        || accessService.isDepartmentLeader(ctx, link.getTeam().getDepartment()))) {
                    return true;
                }
            }
        }
        return false;
    }

    public void requireCanReviewDailyUpdate(AccessContext ctx, DailyUpdate update) {
        if (!canReviewDailyUpdate(ctx, update)) {
            throw new ForbiddenException("You do not have permission to review this daily update");
        }
    }

    @Transactional(readOnly = true)
    public boolean canManageBlocker(AccessContext ctx, DailyUpdateBlocker blocker) {
        if (ctx == null || blocker == null) return false;
        if (blocker.getReporter() != null && Objects.equals(blocker.getReporter().getId(), ctx.user().getId())) {
            return true;
        }
        return canReviewDailyUpdate(ctx, blocker.getDailyUpdate());
    }

    public boolean canConfigurePolicy(AccessContext ctx) {
        if (ctx == null) return false;
        return ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
    }

    @Transactional(readOnly = true)
    public List<UUID> resolveReviewRecipients(Organization org, Project project, User author) {
        if (org == null) return List.of();
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();

        if (project != null) {
            if (project.getTeamLead() != null) recipients.add(project.getTeamLead().getId());
            if (project.getOwner() != null) recipients.add(project.getOwner().getId());
            projectMemberRepository.findByOrganizationIdAndProjectId(org.getId(), project.getId()).stream()
                    .filter(pm -> pm.getUser() != null && pm.getRole() != null)
                    .filter(pm -> {
                        String r = pm.getRole().toUpperCase(Locale.ROOT);
                        return r.contains("OWNER") || r.contains("LEAD") || r.contains("MANAGER");
                    })
                    .forEach(pm -> recipients.add(pm.getUser().getId()));
        }

        if (author != null) {
            employeeRepository.findByOrganizationIdAndUserId(org.getId(), author.getId()).ifPresent(emp -> {
                if (emp.getReportingManager() != null && emp.getReportingManager().getUser() != null) {
                    recipients.add(emp.getReportingManager().getUser().getId());
                }
                List<TeamMember> memberships = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
                for (TeamMember tm : memberships) {
                    Team t = tm.getTeam();
                    if (t != null && t.getTeamLead() != null && t.getTeamLead().getUser() != null) {
                        recipients.add(t.getTeamLead().getUser().getId());
                    }
                    if (t != null) {
                        teamLeadAssignmentRepository.findByTeamIdWithDetails(t.getId()).stream()
                                .filter(TeamLeadAssignment::isActive)
                                .map(TeamLeadAssignment::getLeadEmployee)
                                .filter(Objects::nonNull)
                                .map(Employee::getUser)
                                .filter(Objects::nonNull)
                                .forEach(u -> recipients.add(u.getId()));
                    }
                }
            });
        }

        if (author != null) {
            recipients.remove(author.getId());
        }
        return new ArrayList<>(recipients);
    }

    @Transactional(readOnly = true)
    public List<UUID> resolveEscalationRecipients(Organization org, Project project, User author) {
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>(resolveReviewRecipients(org, project, author));

        if (project != null && project.getDepartmentId() != null) {
            departmentRepository.findByIdAndOrganizationIdWithDetails(project.getDepartmentId(), org.getId())
                    .ifPresent(dept -> {
                        if (dept.getDepartmentHead() != null) recipients.add(dept.getDepartmentHead().getId());
                        if (dept.getHeadEmployee() != null && dept.getHeadEmployee().getUser() != null) {
                            recipients.add(dept.getHeadEmployee().getUser().getId());
                        }
                    });
            departmentHeadAssignmentRepository.findByDepartmentIdWithEmployee(project.getDepartmentId()).stream()
                    .filter(dha -> dha.isActive() && dha.getEmployee() != null && dha.getEmployee().getUser() != null)
                    .forEach(dha -> recipients.add(dha.getEmployee().getUser().getId()));
        }

        membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE).stream()
                .filter(m -> m.getRole() == MembershipRole.OWNER)
                .map(m -> m.getUser().getId())
                .forEach(recipients::add);

        if (author != null) {
            recipients.remove(author.getId());
        }
        return new ArrayList<>(recipients);
    }

    private boolean leadsUsersSharedTeam(UUID orgId, UUID callerEmpId, UUID authorEmpId) {
        Set<UUID> authorTeamIds = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, authorEmpId).stream()
                .map(tm -> tm.getTeam().getId())
                .collect(Collectors.toSet());
        if (authorTeamIds.isEmpty()) return false;

        for (TeamLeadAssignment tla : teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, callerEmpId)) {
            if (tla.getTeam() != null && authorTeamIds.contains(tla.getTeam().getId())) {
                return true;
            }
        }
        for (UUID teamId : authorTeamIds) {
            Optional<Team> tOpt = teamRepository.findByIdAndOrganizationId(teamId, orgId);
            if (tOpt.isPresent()) {
                Team t = tOpt.get();
                if ((t.getTeamLead() != null && Objects.equals(t.getTeamLead().getId(), callerEmpId))
                        || (t.getAssistantTeamLead() != null && Objects.equals(t.getAssistantTeamLead().getId(), callerEmpId))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean sharesActiveTeam(UUID orgId, UUID callerEmpId, UUID authorEmpId) {
        Set<UUID> callerTeamIds = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, callerEmpId).stream()
                .map(tm -> tm.getTeam().getId())
                .collect(Collectors.toSet());
        if (callerTeamIds.isEmpty()) return false;
        return teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, authorEmpId).stream()
                .anyMatch(tm -> tm.getTeam() != null && callerTeamIds.contains(tm.getTeam().getId()));
    }

    private List<Team> resolveProjectTeams(UUID orgId, Project project) {
        List<Team> result = new ArrayList<>();
        if (project.getTeamId() != null) {
            teamRepository.findByIdAndOrganizationId(project.getTeamId(), orgId).ifPresent(result::add);
        }
        for (ProjectTeamAssignment link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
            if (link.getTeam() != null && result.stream().noneMatch(t -> t.getId().equals(link.getTeam().getId()))) {
                result.add(link.getTeam());
            }
        }
        return result;
    }
}
