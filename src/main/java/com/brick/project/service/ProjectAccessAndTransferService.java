package com.brick.project.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.AuditLogService;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.dto.*;
import com.brick.project.entity.*;
import com.brick.project.repository.*;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.entity.OrgRole;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamActivity;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamActivityRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProjectAccessAndTransferService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_REVOKED = "REVOKED";
    private static final String SCOPE_FULL = "FULL_COLLABORATION";
    private static final String SCOPE_LIMITED = "LIMITED_COLLABORATION";

    private final OrganizationAccessService accessService;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectAccessGrantRepository accessGrantRepository;
    private final ProjectTaskAccessRepository taskAccessRepository;
    private final ProjectDocumentAccessRepository documentAccessRepository;
    private final ProjectDocumentRepository projectDocumentRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final TaskRepository taskRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamActivityRepository teamActivityRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final OrgRoleRepository orgRoleRepository;
    private final AuditLogService auditLogService;
    private final ProjectActivityRecorder projectActivityRecorder;
    private final ApplicationEventPublisher eventPublisher;
    private final DeadlineReminderService deadlineReminderService;

    @Transactional(readOnly = true)
    public ProjectAccessSummaryDto getProjectSummary(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = resolveProjectInOrg(ctx, projectId);
        if (!accessService.canAccessProjectContext(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }
        boolean fullAccess = accessService.canViewProject(ctx, project);
        if (!fullAccess) {
            return buildLimitedSummary(ctx, project);
        }
        return buildFullAccessSummary(ctx, project);
    }

    @Transactional(readOnly = true)
    public ProjectAccessSummaryDto getProjectAccessSummary(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = resolveProjectInOrg(ctx, projectId);
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to view this project's access details");
        }
        return buildFullAccessSummary(ctx, project);
    }

    @Transactional(readOnly = true)
    public ProjectTransferPreviewDto previewTeamTransfer(UUID projectId, UUID targetTeamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        if (targetTeamId == null) {
            throw new BadRequestException("Target team is required");
        }
        Team targetTeam = teamRepository.findByIdAndOrganizationIdWithDetails(targetTeamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target team not found: " + targetTeamId));
        if (!STATUS_ACTIVE.equalsIgnoreCase(targetTeam.getStatus())) {
            throw new BadRequestException("Cannot transfer a project to an archived team");
        }
        if (Objects.equals(project.getTeamId(), targetTeamId)) {
            throw new BadRequestException("Project is already assigned to " + targetTeam.getName());
        }

        Team currentTeam = project.getTeamId() != null
                ? teamRepository.findByIdAndOrganizationIdWithDetails(project.getTeamId(), org.getId()).orElse(null)
                : null;
        Department currentDept = project.getDepartmentId() != null
                ? departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), org.getId()).orElse(null)
                : (currentTeam != null ? currentTeam.getDepartment() : null);
        Department targetDept = targetTeam.getDepartment();

        List<TeamMember> oldMembers = currentTeam != null
                ? teamMemberRepository.findByTeamIdWithEmployee(currentTeam.getId()).stream()
                        .filter(tm -> STATUS_ACTIVE.equalsIgnoreCase(tm.getStatus())).toList()
                : List.of();
        List<TeamMember> targetMembers = teamMemberRepository.findByTeamIdWithEmployee(targetTeam.getId()).stream()
                .filter(tm -> STATUS_ACTIVE.equalsIgnoreCase(tm.getStatus())).toList();

        Set<UUID> targetUserIds = new HashSet<>();
        List<ProjectTransferPreviewDto.AffectedUserDto> targetCandidates = new ArrayList<>();
        for (TeamMember tm : targetMembers) {
            Employee e = tm.getEmployee();
            if (e != null && e.getUser() != null) {
                targetUserIds.add(e.getUser().getId());
                targetCandidates.add(ProjectTransferPreviewDto.AffectedUserDto.builder()
                        .userId(e.getUser().getId())
                        .fullName(e.getFullName())
                        .role(tm.getMemberRole())
                        .jobTitle(e.getJobTitle())
                        .build());
            }
        }

        Set<UUID> oldUserIds = new HashSet<>();
        List<ProjectTransferPreviewDto.AffectedUserDto> losingAccess = new ArrayList<>();
        for (TeamMember tm : oldMembers) {
            Employee e = tm.getEmployee();
            if (e == null || e.getUser() == null) continue;
            UUID uid = e.getUser().getId();
            oldUserIds.add(uid);
            if (!targetUserIds.contains(uid)) {
                losingAccess.add(ProjectTransferPreviewDto.AffectedUserDto.builder()
                        .userId(uid)
                        .fullName(e.getFullName())
                        .role(tm.getMemberRole())
                        .jobTitle(e.getJobTitle())
                        .build());
            }
        }

        List<ProjectTransferPreviewDto.AffectedUserDto> gainingAccess = targetCandidates.stream()
                .filter(c -> !oldUserIds.contains(c.getUserId()))
                .toList();

        User currentLead = project.getTeamLead() != null ? project.getTeamLead() : project.getOwner();
        boolean leadEligible = currentLead != null && targetUserIds.contains(currentLead.getId());
        User recommendedLead = targetTeam.getTeamLead() != null && targetTeam.getTeamLead().getUser() != null
                ? targetTeam.getTeamLead().getUser()
                : currentLead;

        int openTasks = (int) taskRepository.findByProjectIdWithDetails(project.getId()).stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .count();
        int activeGrants = accessGrantRepository
                .findByOrganizationIdAndProjectIdAndStatus(org.getId(), project.getId(), STATUS_ACTIVE).size();

        return ProjectTransferPreviewDto.builder()
                .projectId(project.getId())
                .projectName(project.getName())
                .currentDepartmentId(currentDept != null ? currentDept.getId() : null)
                .currentDepartmentName(currentDept != null ? currentDept.getName() : null)
                .currentTeamId(currentTeam != null ? currentTeam.getId() : null)
                .currentTeamName(currentTeam != null ? currentTeam.getName() : project.getTeamName())
                .currentLeadUserId(currentLead != null ? currentLead.getId() : null)
                .currentLeadName(currentLead != null ? currentLead.getFullName() : null)
                .targetDepartmentId(targetDept != null ? targetDept.getId() : null)
                .targetDepartmentName(targetDept != null ? targetDept.getName() : null)
                .targetTeamId(targetTeam.getId())
                .targetTeamName(targetTeam.getName())
                .recommendedLeadUserId(recommendedLead != null ? recommendedLead.getId() : null)
                .recommendedLeadName(recommendedLead != null ? recommendedLead.getFullName() : null)
                .leadEligibleInTargetTeam(leadEligible)
                .requiresLeadSelection(!leadEligible && recommendedLead == null)
                .openTasksCount(openTasks)
                .activeGrantsCount(activeGrants)
                .usersLosingAccess(losingAccess)
                .usersGainingAccess(gainingAccess)
                .targetTeamCandidates(targetCandidates)
                .build();
    }

    @Transactional
    public ProjectAccessSummaryDto transferProjectTeam(UUID projectId, TransferProjectTeamRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        if (req == null || req.getTargetTeamId() == null) {
            throw new BadRequestException("Target team is required");
        }
        Team targetTeam = teamRepository.findByIdAndOrganizationIdWithDetails(req.getTargetTeamId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target team not found: " + req.getTargetTeamId()));
        if (!STATUS_ACTIVE.equalsIgnoreCase(targetTeam.getStatus())) {
            throw new BadRequestException("Cannot transfer project to an archived team");
        }
        Department targetDept = targetTeam.getDepartment();
        if (targetDept == null || !STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus())) {
            throw new BadRequestException("Target team must belong to an active department");
        }
        if (req.getTargetDepartmentId() != null && !Objects.equals(req.getTargetDepartmentId(), targetDept.getId())) {
            throw new BadRequestException("Target team does not belong to the selected target department");
        }
        if (Objects.equals(project.getTeamId(), targetTeam.getId())) {
            throw new BadRequestException("Project is already allocated to " + targetTeam.getName());
        }

        // Caller must have authority to allocate into the target team as well
        requireCanTransferIntoTargetScope(ctx, targetDept, targetTeam);

        UUID oldTeamId = project.getTeamId();
        String oldTeamName = project.getTeamName();
        UUID oldDeptId = project.getDepartmentId();

        // Resolve new Project Lead
        User newLead = null;
        if (req.getNewTeamLeadId() != null) {
            newLead = resolveActiveOrgUser(org.getId(), req.getNewTeamLeadId(), "New project lead");
        } else if (targetTeam.getTeamLead() != null && targetTeam.getTeamLead().getUser() != null) {
            newLead = targetTeam.getTeamLead().getUser();
        } else if (Boolean.TRUE.equals(req.getApproveCrossTeamLead()) && project.getTeamLead() != null) {
            newLead = project.getTeamLead();
        } else {
            throw new ConflictException("Please assign an eligible Project Lead from " + targetTeam.getName());
        }

        // Update project assignment
        project.setTeamId(targetTeam.getId());
        project.setTeamName(targetTeam.getName());
        project.setDepartmentId(targetDept.getId());
        project.setTeamLead(newLead);
        if (project.getOwner() == null || (oldTeamId != null && project.getOwner() != null && isOnlyInOldTeam(org.getId(), project.getOwner().getId(), oldTeamId, targetTeam.getId()))) {
            project.setOwner(newLead);
        }
        projectRepository.save(project);

        // Replace ProjectTeamAssignment (do NOT silently keep previous team full access)
        projectTeamAssignmentRepository.deleteByProjectId(project.getId());
        projectTeamAssignmentRepository.flush();
        projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .team(targetTeam)
                .primary(true)
                .assignedBy(ctx.user())
                .build());

        // Revoke previous team's non-explicit project members unless they belong to target team
        revokeMembersOfOldTeam(org, project, oldTeamId, targetTeam.getId());

        // Optionally revoke existing access grants or previous team grants
        if (!Boolean.TRUE.equals(req.getPreserveExistingAccessGrants())) {
            Instant now = Instant.now();
            for (ProjectAccessGrant g : accessGrantRepository.findByOrganizationIdAndProjectIdAndStatus(org.getId(), project.getId(), STATUS_ACTIVE)) {
                revokeGrantEntities(g, ctx.user(), now);
            }
        }
        if (Boolean.TRUE.equals(req.getPreservePreviousTeamLimitedAccess()) && oldTeamId != null) {
            ProjectAccessGrant oldTeamLimited = accessGrantRepository.save(ProjectAccessGrant.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .project(project)
                    .granteeType("TEAM")
                    .granteeId(oldTeamId)
                    .accessScope(SCOPE_LIMITED)
                    .permissionLevel("VIEWER")
                    .grantedBy(ctx.user())
                    .reason(req.getReason() != null ? "Post-transfer limited visibility: " + req.getReason() : "Post-transfer limited visibility")
                    .build());
            accessGrantRepository.flush();
            if (oldTeamLimited.getId() != null) {
                // Created limited grant record without exposing unrelated tasks unless explicitly granted
            }
        }

        teamActivityRepository.save(TeamActivity.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(targetTeam)
                .actorUser(ctx.user())
                .actorName(ctx.user().getFullName())
                .actionType("PROJECT_TRANSFERRED_IN")
                .summary("Project \"" + project.getName() + "\" transferred to team \"" + targetTeam.getName() + "\"")
                .build());

        Map<String, Object> oldAudit = new LinkedHashMap<>();
        oldAudit.put("teamId", oldTeamId != null ? oldTeamId.toString() : "none");
        oldAudit.put("teamName", oldTeamName != null ? oldTeamName : "none");
        oldAudit.put("departmentId", oldDeptId != null ? oldDeptId.toString() : "none");

        Map<String, Object> newAudit = new LinkedHashMap<>();
        newAudit.put("teamId", targetTeam.getId().toString());
        newAudit.put("teamName", targetTeam.getName());
        newAudit.put("departmentId", targetDept.getId().toString());
        newAudit.put("newLeadId", newLead.getId().toString());

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_TEAM_TRANSFERRED", "PROJECT", project.getId(),
                oldAudit, newAudit, req.getReason());

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_TEAM_ASSIGNED)
                .category("PROJECT")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project transferred to " + targetTeam.getName())
                .description("Transferred project from " + (oldTeamName != null ? oldTeamName : "previous team")
                        + " to " + targetTeam.getName() + " (" + targetDept.getName() + ").")
                .actionText("transferred project team")
                .targetTitle(project.getName())
                .subMeta(targetDept.getName() + " / " + targetTeam.getName())
                .badgeType("PROJECT")
                .dotColor("blue")
                .importantOverride(true)
                .build());

        List<UUID> notifyIds = new ArrayList<>();
        if (newLead != null) notifyIds.add(newLead.getId());
        if (!notifyIds.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), notifyIds,
                    ctx.user().getId(), ctx.user().getFullName(),
                    "PROJECT_TEAM_TRANSFERRED", "PROJECTS", "UPDATES", "ASSIGNMENT", "HIGH",
                    "Project transferred: " + project.getName(),
                    "Now assigned to " + targetTeam.getName(),
                    null, req.getReason() != null ? req.getReason() : "Project ownership was transferred to " + targetTeam.getName(),
                    project.getName(), project.getId(), "PROJECT", project.getId(), project.getId(),
                    null, null, null, "Open Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false, null, null
            ));
        }

        deadlineReminderService.syncProjectSchedule(project, project.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(org.getId(), SyncEntityType.PROJECT, project.getId(), false));

        return buildFullAccessSummary(ctx, project);
    }

    @Transactional
    public ProjectAccessSummaryDto.AccessGrantDto createAccessGrant(UUID projectId, CreateProjectAccessGrantRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        if (req == null || req.getGranteeId() == null || req.getGranteeType() == null) {
            throw new BadRequestException("Grantee type and grantee ID are required");
        }
        String granteeType = req.getGranteeType().trim().toUpperCase(Locale.ROOT);
        if (!"TEAM".equals(granteeType) && !"USER".equals(granteeType)) {
            throw new BadRequestException("granteeType must be TEAM or USER");
        }
        String accessScope = req.getAccessScope() != null && !req.getAccessScope().isBlank()
                ? req.getAccessScope().trim().toUpperCase(Locale.ROOT)
                : SCOPE_LIMITED;
        if (!SCOPE_FULL.equals(accessScope) && !SCOPE_LIMITED.equals(accessScope)) {
            throw new BadRequestException("accessScope must be FULL_COLLABORATION or LIMITED_COLLABORATION");
        }
        String permissionLevel = req.getPermissionLevel() != null && !req.getPermissionLevel().isBlank()
                ? req.getPermissionLevel().trim().toUpperCase(Locale.ROOT)
                : "CONTRIBUTOR";
        if (!Set.of("VIEWER", "CONTRIBUTOR", "MANAGER").contains(permissionLevel)) {
            throw new BadRequestException("permissionLevel must be VIEWER, CONTRIBUTOR, or MANAGER");
        }

        String granteeName;
        List<UUID> notifyTargets = new ArrayList<>();
        if ("TEAM".equals(granteeType)) {
            Team team = teamRepository.findByIdAndOrganizationIdWithDetails(req.getGranteeId(), org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target team not found"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
                throw new BadRequestException("Cannot grant access to an archived team");
            }
            granteeName = team.getName();
            if (team.getTeamLead() != null && team.getTeamLead().getUser() != null) {
                notifyTargets.add(team.getTeamLead().getUser().getId());
            }
        } else {
            User targetUser = resolveActiveOrgUser(org.getId(), req.getGranteeId(), "Target collaborator");
            granteeName = targetUser.getFullName();
            notifyTargets.add(targetUser.getId());
        }

        OrgRole permissionSet = null;
        if (req.getPermissionSetId() != null) {
            permissionSet = orgRoleRepository.findByIdAndOrganizationId(req.getPermissionSetId(), org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Permission set role not found"));
        }

        if (SCOPE_LIMITED.equals(accessScope)
                && (req.getTaskIds() == null || req.getTaskIds().isEmpty())
                && (req.getDocumentIds() == null || req.getDocumentIds().isEmpty())) {
            throw new BadRequestException("Select at least one task or document for limited collaboration access");
        }

        Instant now = Instant.now();
        ProjectAccessGrant grant = accessGrantRepository.save(ProjectAccessGrant.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .granteeType(granteeType)
                .granteeId(req.getGranteeId())
                .accessScope(accessScope)
                .permissionLevel(permissionLevel)
                .permissionSet(permissionSet)
                .grantedBy(ctx.user())
                .reason(req.getReason() != null ? req.getReason().trim() : null)
                .validFrom(req.getValidFrom() != null ? req.getValidFrom() : now)
                .validUntil(req.getValidUntil())
                .status(STATUS_ACTIVE)
                .build());

        List<UUID> linkedTaskIds = new ArrayList<>();
        if (req.getTaskIds() != null) {
            for (UUID taskId : new LinkedHashSet<>(req.getTaskIds())) {
                Task task = taskRepository.findById(taskId)
                        .filter(t -> t.getOrganization() != null && Objects.equals(t.getOrganization().getId(), org.getId())
                                && t.getProject() != null && Objects.equals(t.getProject().getId(), project.getId()))
                        .orElseThrow(() -> new BadRequestException("Task " + taskId + " does not belong to this project"));
                taskAccessRepository.save(ProjectTaskAccess.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .project(project)
                        .task(task)
                        .grant(grant)
                        .granteeType(granteeType)
                        .granteeId(req.getGranteeId())
                        .canEdit(!"VIEWER".equals(permissionLevel) && (Boolean.TRUE.equals(req.getCanEditTasks()) || "CONTRIBUTOR".equals(permissionLevel) || "MANAGER".equals(permissionLevel)))
                        .canComment(Boolean.TRUE.equals(req.getCanCommentTasks()) || !"VIEWER".equals(permissionLevel))
                        .canViewAttachments(!Boolean.FALSE.equals(req.getCanViewAttachments()))
                        .status(STATUS_ACTIVE)
                        .grantedBy(ctx.user())
                        .build());
                linkedTaskIds.add(task.getId());
            }
        }

        List<UUID> linkedDocIds = new ArrayList<>();
        if (req.getDocumentIds() != null) {
            for (UUID docId : new LinkedHashSet<>(req.getDocumentIds())) {
                ProjectDocument doc = projectDocumentRepository.findById(docId)
                        .filter(d -> d.getOrganization() != null && Objects.equals(d.getOrganization().getId(), org.getId())
                                && d.getProject() != null && Objects.equals(d.getProject().getId(), project.getId()))
                        .orElseThrow(() -> new BadRequestException("Document " + docId + " does not belong to this project"));
                documentAccessRepository.save(ProjectDocumentAccess.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .project(project)
                        .document(doc)
                        .grant(grant)
                        .granteeType(granteeType)
                        .granteeId(req.getGranteeId())
                        .status(STATUS_ACTIVE)
                        .grantedBy(ctx.user())
                        .build());
                linkedDocIds.add(doc.getId());
            }
        }

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_ACCESS_GRANTED", "PROJECT", project.getId(),
                null, Map.of("grantId", grant.getId(), "granteeType", granteeType, "granteeName", granteeName,
                        "accessScope", accessScope, "permissionLevel", permissionLevel,
                        "taskCount", linkedTaskIds.size(), "docCount", linkedDocIds.size()),
                req.getReason());

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_UPDATED)
                .category("PROJECT")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Cross-team access granted")
                .description("Granted " + accessScope.replace('_', ' ').toLowerCase(Locale.ROOT)
                        + " access to " + granteeName + ".")
                .actionText("granted project access")
                .targetTitle(project.getName())
                .subMeta(project.getName() + " / Access")
                .badgeType("PROJECT")
                .dotColor("blue")
                .importantOverride(true)
                .build());

        if (!notifyTargets.isEmpty()) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), org.getId(), notifyTargets,
                    ctx.user().getId(), ctx.user().getFullName(),
                    "PROJECT_ACCESS_GRANTED", "PROJECTS", "UPDATES", "ASSIGNMENT", "NORMAL",
                    "Access granted to " + project.getName(),
                    SCOPE_FULL.equals(accessScope) ? "Full project collaboration" : "Limited task collaboration",
                    null, req.getReason() != null ? req.getReason() : "You received collaboration access on " + project.getName(),
                    project.getName(), project.getId(), "PROJECT", project.getId(), project.getId(),
                    null, null, null, "Open Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false, null, null
            ));
        }

        return mapGrantDto(org.getId(), grant);
    }

    @Transactional
    public void revokeAccessGrant(UUID projectId, UUID grantId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        ProjectAccessGrant grant = accessGrantRepository.findById(grantId)
                .filter(g -> g.getOrganization() != null && Objects.equals(g.getOrganization().getId(), org.getId())
                        && g.getProject() != null && Objects.equals(g.getProject().getId(), project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Access grant not found: " + grantId));

        Instant now = Instant.now();
        revokeGrantEntities(grant, ctx.user(), now);

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_ACCESS_REVOKED", "PROJECT", project.getId(),
                Map.of("grantId", grant.getId(), "granteeType", grant.getGranteeType(), "granteeId", grant.getGranteeId()),
                null, "Revoked by " + ctx.user().getFullName());

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_UPDATED)
                .category("PROJECT")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project access grant revoked")
                .description("Revoked external collaboration grant " + grant.getId() + " on " + project.getName() + ".")
                .actionText("revoked project access")
                .targetTitle(project.getName())
                .subMeta(project.getName() + " / Access")
                .badgeType("PROJECT")
                .dotColor("amber")
                .importantOverride(true)
                .build());
    }

    @Transactional(readOnly = true)
    public List<ProjectAccessSummaryDto.MemberAccessDto> listProjectMembers(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = resolveProjectInOrg(ctx, projectId);
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to view project members");
        }
        return projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(
                        ctx.organization().getId(), project.getId(), STATUS_ACTIVE).stream()
                .map(this::mapMemberDto)
                .toList();
    }

    @Transactional
    public ProjectAccessSummaryDto updateProjectLead(UUID projectId, UUID teamLeadUserId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanChangeProjectLead(ctx, project);

        if (teamLeadUserId == null) {
            throw new BadRequestException("teamLeadId is required");
        }
        User previousLead = project.getTeamLead();
        User newLead = resolveActiveOrgUser(org.getId(), teamLeadUserId, "Team Lead");
        project.setTeamLead(newLead);
        projectRepository.save(project);

        Optional<ProjectMember> existing = projectMemberRepository
                .findByOrganizationIdAndProjectId(org.getId(), project.getId()).stream()
                .filter(pm -> pm.getUser() != null && Objects.equals(pm.getUser().getId(), newLead.getId()))
                .findFirst();
        if (existing.isPresent()) {
            ProjectMember pm = existing.get();
            pm.setStatus(STATUS_ACTIVE);
            pm.setRole("TEAM_LEAD");
            pm.setRevokedAt(null);
            pm.setGrantedBy(ctx.user());
            projectMemberRepository.save(pm);
        } else {
            projectMemberRepository.save(ProjectMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .project(project)
                    .user(newLead)
                    .role("TEAM_LEAD")
                    .status(STATUS_ACTIVE)
                    .sourceType("LEAD_ASSIGNMENT")
                    .grantedBy(ctx.user())
                    .build());
        }

        String oldName = previousLead != null ? previousLead.getFullName() : "Unassigned";
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(ctx.user())
                .eventType(ActivityEventType.PROJECT_LEAD_CHANGED)
                .category("PROJECT")
                .categoryKey("team")
                .entityType("PROJECT")
                .entityId(project.getId())
                .targetCode(project.getProjectCode())
                .title("Project Team Lead updated")
                .description(oldName + " -> " + newLead.getFullName())
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_LEAD_CHANGED", "PROJECT", project.getId(),
                previousLead != null ? Map.of("teamLeadId", previousLead.getId()) : null,
                Map.of("teamLeadId", newLead.getId(), "teamLeadName", newLead.getFullName()), null);

        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Project team lead updated"));
        return buildFullAccessSummary(ctx, project);
    }

    @Transactional
    public ProjectAccessSummaryDto.MemberAccessDto addProjectMember(UUID projectId, ProjectMemberRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        if (req == null || req.getUserId() == null) {
            throw new BadRequestException("userId is required");
        }
        User memberUser = resolveActiveOrgUser(org.getId(), req.getUserId(), "Project member");
        String role = req.getRole() != null && !req.getRole().isBlank()
                ? req.getRole().trim().toUpperCase(Locale.ROOT)
                : "CONTRIBUTOR";

        Optional<ProjectMember> existing = projectMemberRepository
                .findByOrganizationIdAndProjectId(org.getId(), project.getId()).stream()
                .filter(pm -> pm.getUser() != null && Objects.equals(pm.getUser().getId(), memberUser.getId()))
                .findFirst();

        ProjectMember saved;
        if (existing.isPresent()) {
            saved = existing.get();
            saved.setStatus(STATUS_ACTIVE);
            saved.setRole(role);
            saved.setSourceType("EXPLICIT_GRANT");
            saved.setGrantedBy(ctx.user());
            saved.setRevokedAt(null);
            saved = projectMemberRepository.save(saved);
        } else {
            saved = projectMemberRepository.save(ProjectMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .project(project)
                    .user(memberUser)
                    .role(role)
                    .status(STATUS_ACTIVE)
                    .sourceType("EXPLICIT_GRANT")
                    .grantedBy(ctx.user())
                    .build());
        }

        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_MEMBER_ADDED", "PROJECT", project.getId(),
                null, Map.of("userId", memberUser.getId(), "memberName", memberUser.getFullName(), "role", role), null);
        return mapMemberDto(saved);
    }

    @Transactional
    public void removeProjectMember(UUID projectId, UUID userId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        accessService.requireCanManageProjectAccess(ctx, project);

        List<ProjectMember> matches = projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(
                org.getId(), project.getId(), STATUS_ACTIVE).stream()
                .filter(pm -> pm.getUser() != null && Objects.equals(pm.getUser().getId(), userId))
                .toList();
        if (matches.isEmpty()) {
            throw new ResourceNotFoundException("Active project member not found");
        }
        Instant now = Instant.now();
        for (ProjectMember pm : matches) {
            pm.setStatus(STATUS_REVOKED);
            pm.setRevokedAt(now);
            projectMemberRepository.save(pm);
        }
        auditLogService.record(org, ctx.user(), ctx.role(), "PROJECT_MEMBER_REMOVED", "PROJECT", project.getId(),
                Map.of("userId", userId), null, null);
    }

    @Transactional(readOnly = true)
    public ProjectReportSummaryDto getProjectReportSummary(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = resolveProjectInOrg(ctx, projectId);
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to view this project's reports");
        }

        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
        int totalTasks = tasks.size();
        int completedTasks = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        int inProgressTasks = (int) tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        int blockedTasks = (int) tasks.stream().filter(Task::isBlocked).count();
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int overdueTasks = (int) tasks.stream()
                .filter(t -> t.getDueDate() != null && t.getDueDate().isBefore(today)
                        && t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .count();
        List<ProjectMilestone> milestones = milestoneRepository.findByProjectIdOrderBySeqNumAsc(project.getId());
        int completedMilestones = (int) milestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();
        Department dept = project.getDepartmentId() != null
                ? departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), org.getId()).orElse(null)
                : null;
        int activeMembers = projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(org.getId(), project.getId(), STATUS_ACTIVE).size();
        int activeGrants = accessGrantRepository.findByOrganizationIdAndProjectIdAndStatus(org.getId(), project.getId(), STATUS_ACTIVE).size();

        return ProjectReportSummaryDto.builder()
                .projectId(project.getId())
                .projectCode(project.getProjectCode())
                .projectName(project.getName())
                .departmentName(dept != null ? dept.getName() : null)
                .teamName(project.getTeamName())
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_ACTIVE)
                .visibilityScope(project.getVisibilityScope())
                .startDate(project.getStartDate())
                .dueDate(project.getDueDate())
                .progressPercent(project.getProgress() != null ? project.getProgress() : (totalTasks > 0 ? completedTasks * 100 / totalTasks : 0))
                .totalTasks(totalTasks)
                .completedTasks(completedTasks)
                .inProgressTasks(inProgressTasks)
                .blockedTasks(blockedTasks)
                .overdueTasks(overdueTasks)
                .totalMilestones(milestones.size())
                .completedMilestones(completedMilestones)
                .activeMembersCount(activeMembers)
                .activeGrantsCount(activeGrants)
                .build();
    }

    private Project resolveProjectInOrg(AccessContext ctx, UUID projectId) {
        if (projectId == null) {
            throw new BadRequestException("Project ID is required");
        }
        return projectRepository.findByOrganizationIdAndId(ctx.organization().getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private void requireCanTransferIntoTargetScope(AccessContext ctx, Department targetDept, Team targetTeam) {
        if (ctx.role() == MembershipRole.OWNER) {
            return;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PROJECTS, OrganizationAccessService.ACTION_EDIT)) {
            return;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            OrganizationAccessService.ManagerScopeSnapshot scope = accessService.loadManagerScope(ctx);
            if (scope.canManageWork() && (scope.orgWide() || accessService.isTeamInManagerScope(ctx, targetTeam))) {
                return;
            }
            throw new ForbiddenException("Target team is outside your management scope");
        }
        if (accessService.isDepartmentLeader(ctx, targetDept) || accessService.isTeamLeader(ctx, targetTeam)) {
            return;
        }
        throw new ForbiddenException("You do not have permission to transfer this project to " + targetTeam.getName());
    }

    private boolean isOnlyInOldTeam(UUID orgId, UUID userId, UUID oldTeamId, UUID targetTeamId) {
        Optional<Employee> empOpt = employeeRepository.findByOrganizationIdAndUserId(orgId, userId);
        if (empOpt.isEmpty()) return false;
        Set<UUID> teamIds = new HashSet<>();
        for (TeamMember tm : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, empOpt.get().getId())) {
            if (tm.getTeam() != null) teamIds.add(tm.getTeam().getId());
        }
        return teamIds.contains(oldTeamId) && !teamIds.contains(targetTeamId);
    }

    private void revokeMembersOfOldTeam(Organization org, Project project, UUID oldTeamId, UUID targetTeamId) {
        if (oldTeamId == null) return;
        for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(org.getId(), project.getId(), STATUS_ACTIVE)) {
            if (pm.getUser() == null || "EXPLICIT_GRANT".equalsIgnoreCase(pm.getSourceType())) continue;
            if (isOnlyInOldTeam(org.getId(), pm.getUser().getId(), oldTeamId, targetTeamId)) {
                pm.setStatus(STATUS_REVOKED);
                pm.setRevokedAt(Instant.now());
                projectMemberRepository.save(pm);
            }
        }
    }

    private void revokeGrantEntities(ProjectAccessGrant grant, User actor, Instant now) {
        grant.setStatus(STATUS_REVOKED);
        grant.setRevokedAt(now);
        grant.setRevokedBy(actor);
        accessGrantRepository.save(grant);
        for (ProjectTaskAccess pta : taskAccessRepository.findByGrantIdAndStatus(grant.getId(), STATUS_ACTIVE)) {
            pta.setStatus(STATUS_REVOKED);
            pta.setRevokedAt(now);
            taskAccessRepository.save(pta);
        }
        for (ProjectDocumentAccess pda : documentAccessRepository.findByGrantIdAndStatus(grant.getId(), STATUS_ACTIVE)) {
            pda.setStatus(STATUS_REVOKED);
            pda.setRevokedAt(now);
            documentAccessRepository.save(pda);
        }
    }

    private User resolveActiveOrgUser(UUID orgId, UUID userId, String label) {
        OrganizationMembership mem = membershipRepository.findByOrganizationIdAndUserId(orgId, userId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException(label + " is not an active member of this organization"));
        return userRepository.findById(mem.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException(label + " user not found"));
    }

    private ProjectAccessSummaryDto buildLimitedSummary(AccessContext ctx, Project project) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> myTeams = accessService.resolveActiveTeamIds(ctx);
        Department dept = project.getDepartmentId() != null
                ? departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId).orElse(null)
                : null;

        List<ProjectAccessSummaryDto.TaskAccessGrantDto> myTaskGrants = taskAccessRepository
                .findActiveByOrganizationIdAndProjectIdWithTask(orgId, project.getId()).stream()
                .filter(pta -> ("USER".equalsIgnoreCase(pta.getGranteeType()) && Objects.equals(pta.getGranteeId(), userId))
                        || ("TEAM".equalsIgnoreCase(pta.getGranteeType()) && myTeams.contains(pta.getGranteeId())))
                .map(pta -> mapTaskGrantDto(orgId, pta))
                .toList();

        return ProjectAccessSummaryDto.builder()
                .projectId(project.getId())
                .projectCode(project.getProjectCode())
                .projectName(project.getName())
                .description(null) // Hide confidential project overview/description for limited task-only grants
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_ACTIVE)
                .priority(project.getPriority())
                .startDate(project.getStartDate())
                .dueDate(project.getDueDate())
                .visibilityScope(project.getVisibilityScope())
                .accessPolicy(project.getAccessPolicy())
                .callerAccessMode("LIMITED_TASK_ONLY")
                .canEditProject(false)
                .canManageAccess(false)
                .canManageMembers(false)
                .canChangeLead(false)
                .canTransferTeam(false)
                .departmentId(project.getDepartmentId())
                .departmentName(dept != null ? dept.getName() : null)
                .primaryTeamId(project.getTeamId())
                .primaryTeamName(project.getTeamName())
                .assignedTeams(List.of())
                .explicitMembers(List.of())
                .accessGrants(List.of())
                .taskAccessGrants(myTaskGrants)
                .build();
    }

    private ProjectAccessSummaryDto buildFullAccessSummary(AccessContext ctx, Project project) {
        UUID orgId = ctx.organization().getId();
        Department dept = project.getDepartmentId() != null
                ? departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId).orElse(null)
                : null;

        List<ProjectTeamAssignment> links = projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId());
        List<ProjectAccessSummaryDto.AssignedTeamDto> teamDtos = new ArrayList<>();
        List<Team> resolvedTeams = new ArrayList<>();
        Map<UUID, ProjectAccessSummaryDto.MemberAccessDto> teamMembersByEmpId = new LinkedHashMap<>();
        for (ProjectTeamAssignment link : links) {
            Team t = link.getTeam();
            if (t == null) continue;
            resolvedTeams.add(t);
            List<TeamMember> activeTms = teamMemberRepository.findByTeamIdWithEmployee(t.getId()).stream()
                    .filter(tm -> STATUS_ACTIVE.equalsIgnoreCase(tm.getStatus()))
                    .toList();
            for (TeamMember tm : activeTms) {
                addTeamMemberAccessDto(teamMembersByEmpId, tm, t.getName());
            }
            Employee tl = t.getTeamLead();
            Employee atl = t.getAssistantTeamLead();
            teamDtos.add(ProjectAccessSummaryDto.AssignedTeamDto.builder()
                    .teamId(t.getId())
                    .teamCode(t.getCode())
                    .teamName(t.getName())
                    .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                    .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : null)
                    .primary(link.isPrimary() || Objects.equals(t.getId(), project.getTeamId()))
                    .teamLeadName(tl != null ? tl.getFullName() : null)
                    .teamLeadUserId(tl != null && tl.getUser() != null ? tl.getUser().getId() : null)
                    .teamLeadEmail(tl != null ? resolveEmpEmail(tl) : null)
                    .assistantTeamLeadName(atl != null ? atl.getFullName() : null)
                    .assistantTeamLeadUserId(atl != null && atl.getUser() != null ? atl.getUser().getId() : null)
                    .assistantTeamLeadEmail(atl != null ? resolveEmpEmail(atl) : null)
                    .memberCount(activeTms.size())
                    .build());
        }
        if (teamDtos.isEmpty() && project.getTeamId() != null) {
            teamRepository.findByIdAndOrganizationIdWithDetails(project.getTeamId(), orgId).ifPresent(t -> {
                resolvedTeams.add(t);
                List<TeamMember> activeTms = teamMemberRepository.findByTeamIdWithEmployee(t.getId()).stream()
                        .filter(tm -> STATUS_ACTIVE.equalsIgnoreCase(tm.getStatus()))
                        .toList();
                for (TeamMember tm : activeTms) {
                    addTeamMemberAccessDto(teamMembersByEmpId, tm, t.getName());
                }
                Employee tl = t.getTeamLead();
                Employee atl = t.getAssistantTeamLead();
                teamDtos.add(ProjectAccessSummaryDto.AssignedTeamDto.builder()
                        .teamId(t.getId())
                        .teamCode(t.getCode())
                        .teamName(t.getName())
                        .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                        .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : null)
                        .primary(true)
                        .teamLeadName(tl != null ? tl.getFullName() : null)
                        .teamLeadUserId(tl != null && tl.getUser() != null ? tl.getUser().getId() : null)
                        .teamLeadEmail(tl != null ? resolveEmpEmail(tl) : null)
                        .assistantTeamLeadName(atl != null ? atl.getFullName() : null)
                        .assistantTeamLeadUserId(atl != null && atl.getUser() != null ? atl.getUser().getId() : null)
                        .assistantTeamLeadEmail(atl != null ? resolveEmpEmail(atl) : null)
                        .memberCount(activeTms.size())
                        .build());
            });
        }

        List<ProjectAccessSummaryDto.MemberAccessDto> memberDtos = projectMemberRepository
                .findByOrganizationIdAndProjectIdAndStatus(orgId, project.getId(), STATUS_ACTIVE).stream()
                .map(this::mapMemberDto)
                .toList();

        List<ProjectAccessSummaryDto.AccessGrantDto> grantDtos = accessGrantRepository
                .findByOrganizationIdAndProjectIdWithDetails(orgId, project.getId()).stream()
                .filter(g -> STATUS_ACTIVE.equalsIgnoreCase(g.getStatus()))
                .map(g -> mapGrantDto(orgId, g))
                .toList();

        List<ProjectAccessSummaryDto.TaskAccessGrantDto> taskGrantDtos = taskAccessRepository
                .findActiveByOrganizationIdAndProjectIdWithTask(orgId, project.getId()).stream()
                .map(pta -> mapTaskGrantDto(orgId, pta))
                .toList();

        boolean canEdit = accessService.canEditProject(ctx, project);
        boolean canManage = accessService.canManageProjectAccess(ctx, project);
        boolean canChangeLead = accessService.canChangeProjectLead(ctx, project);

        return ProjectAccessSummaryDto.builder()
                .projectId(project.getId())
                .projectCode(project.getProjectCode())
                .projectName(project.getName())
                .description(project.getDescription())
                .status(project.getStatus() != null ? project.getStatus().name() : STATUS_ACTIVE)
                .priority(project.getPriority())
                .startDate(project.getStartDate())
                .dueDate(project.getDueDate())
                .visibilityScope(project.getVisibilityScope())
                .accessPolicy(project.getAccessPolicy())
                .callerAccessMode("FULL")
                .canEditProject(canEdit)
                .canManageAccess(canManage)
                .canManageMembers(canManage)
                .canChangeLead(canChangeLead)
                .canTransferTeam(canManage)
                .departmentId(project.getDepartmentId())
                .departmentName(dept != null ? dept.getName() : null)
                .departmentCode(dept != null ? dept.getDepartmentCode() : null)
                .departmentStatus(dept != null ? dept.getStatus() : null)
                .departmentDescription(dept != null ? dept.getDescription() : null)
                .primaryTeamId(project.getTeamId())
                .primaryTeamName(project.getTeamName())
                .projectOwnerId(project.getOwner() != null ? project.getOwner().getId() : null)
                .projectOwnerName(project.getOwner() != null ? project.getOwner().getFullName() : null)
                .projectLeadId(project.getTeamLead() != null ? project.getTeamLead().getId() : null)
                .projectLeadName(project.getTeamLead() != null ? project.getTeamLead().getFullName() : null)
                .leadershipContacts(buildProjectLeadershipContacts(project, dept, resolvedTeams))
                .assignedTeams(teamDtos)
                .teamMembers(new ArrayList<>(teamMembersByEmpId.values()))
                .explicitMembers(memberDtos)
                .accessGrants(grantDtos)
                .taskAccessGrants(taskGrantDtos)
                .build();
    }

    private String resolveEmpEmail(Employee emp) {
        if (emp == null) return null;
        if (emp.getEmail() != null && !emp.getEmail().isBlank()) return emp.getEmail();
        return emp.getUser() != null ? emp.getUser().getEmail() : null;
    }

    private List<ProjectAccessSummaryDto.LeaderContactDto> buildProjectLeadershipContacts(
            Project project, Department dept, List<Team> teams) {
        List<ProjectAccessSummaryDto.LeaderContactDto> contacts = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        if (dept != null) {
            Employee headEmp = dept.getHeadEmployee();
            User headUser = dept.getDepartmentHead();
            String headName = headEmp != null && headEmp.getFullName() != null
                    ? headEmp.getFullName()
                    : (headUser != null ? headUser.getFullName() : null);
            UUID headUserId = headEmp != null && headEmp.getUser() != null
                    ? headEmp.getUser().getId()
                    : (headUser != null ? headUser.getId() : null);
            String headEmail = headEmp != null ? resolveEmpEmail(headEmp) : (headUser != null ? headUser.getEmail() : null);
            if (headName != null && seen.add("DEPT_HEAD:" + headUserId + ":" + headName)) {
                contacts.add(ProjectAccessSummaryDto.LeaderContactDto.builder()
                        .roleLabel("Department Head")
                        .unitType("DEPARTMENT")
                        .unitName(dept.getName())
                        .userId(headUserId)
                        .employeeId(headEmp != null ? headEmp.getId() : null)
                        .fullName(headName)
                        .initials(computeInitials(headName))
                        .email(headEmail)
                        .jobTitle(headEmp != null && headEmp.getJobTitle() != null ? headEmp.getJobTitle() : "Department Head")
                        .build());
            }
            Employee asstHead = dept.getAssistantDepartmentHead();
            if (asstHead != null && asstHead.getFullName() != null
                    && seen.add("ASST_DEPT_HEAD:" + asstHead.getId())) {
                contacts.add(ProjectAccessSummaryDto.LeaderContactDto.builder()
                        .roleLabel("Assistant Department Head")
                        .unitType("DEPARTMENT")
                        .unitName(dept.getName())
                        .userId(asstHead.getUser() != null ? asstHead.getUser().getId() : null)
                        .employeeId(asstHead.getId())
                        .fullName(asstHead.getFullName())
                        .initials(computeInitials(asstHead.getFullName()))
                        .email(resolveEmpEmail(asstHead))
                        .jobTitle(asstHead.getJobTitle() != null ? asstHead.getJobTitle() : "Assistant Department Head")
                        .build());
            }
        }

        if (project.getTeamLead() != null && project.getTeamLead().getFullName() != null) {
            User pLead = project.getTeamLead();
            if (seen.add("PROJECT_LEAD:" + pLead.getId())) {
                contacts.add(ProjectAccessSummaryDto.LeaderContactDto.builder()
                        .roleLabel("Project Lead")
                        .unitType("PROJECT")
                        .unitName(project.getName())
                        .userId(pLead.getId())
                        .fullName(pLead.getFullName())
                        .initials(computeInitials(pLead.getFullName()))
                        .email(pLead.getEmail())
                        .jobTitle("Project Lead")
                        .build());
            }
        }

        for (Team t : teams) {
            Employee tl = t.getTeamLead();
            if (tl != null && tl.getFullName() != null && seen.add("TEAM_LEAD:" + t.getId() + ":" + tl.getId())) {
                contacts.add(ProjectAccessSummaryDto.LeaderContactDto.builder()
                        .roleLabel("Team Lead")
                        .unitType("TEAM")
                        .unitName(t.getName())
                        .userId(tl.getUser() != null ? tl.getUser().getId() : null)
                        .employeeId(tl.getId())
                        .fullName(tl.getFullName())
                        .initials(computeInitials(tl.getFullName()))
                        .email(resolveEmpEmail(tl))
                        .jobTitle(tl.getJobTitle() != null ? tl.getJobTitle() : "Team Lead")
                        .build());
            }
            Employee atl = t.getAssistantTeamLead();
            if (atl != null && atl.getFullName() != null && seen.add("ASST_TEAM_LEAD:" + t.getId() + ":" + atl.getId())) {
                contacts.add(ProjectAccessSummaryDto.LeaderContactDto.builder()
                        .roleLabel("Assistant Team Lead")
                        .unitType("TEAM")
                        .unitName(t.getName())
                        .userId(atl.getUser() != null ? atl.getUser().getId() : null)
                        .employeeId(atl.getId())
                        .fullName(atl.getFullName())
                        .initials(computeInitials(atl.getFullName()))
                        .email(resolveEmpEmail(atl))
                        .jobTitle(atl.getJobTitle() != null ? atl.getJobTitle() : "Assistant Team Lead")
                        .build());
            }
        }
        return contacts;
    }

    private ProjectAccessSummaryDto.MemberAccessDto mapMemberDto(ProjectMember pm) {
        User u = pm.getUser();
        String name = u != null && u.getFullName() != null ? u.getFullName() : "Member";
        return ProjectAccessSummaryDto.MemberAccessDto.builder()
                .memberId(pm.getId())
                .userId(u != null ? u.getId() : null)
                .fullName(name)
                .email(u != null ? u.getEmail() : null)
                .initials(computeInitials(name))
                .role(pm.getRole())
                .status(pm.getStatus())
                .sourceType(pm.getSourceType())
                .createdAt(pm.getCreatedAt())
                .build();
    }

    private void addTeamMemberAccessDto(
            Map<UUID, ProjectAccessSummaryDto.MemberAccessDto> target,
            TeamMember tm,
            String teamName) {
        Employee emp = tm.getEmployee();
        if (emp == null || target.containsKey(emp.getId())) return;
        User u = emp.getUser();
        String name = emp.getFullName() != null ? emp.getFullName() : (u != null ? u.getFullName() : "Team Member");
        String email = emp.getEmail() != null ? emp.getEmail() : (u != null ? u.getEmail() : "");
        target.put(emp.getId(), ProjectAccessSummaryDto.MemberAccessDto.builder()
                .memberId(tm.getId())
                .userId(u != null ? u.getId() : null)
                .fullName(name)
                .email(email)
                .initials(emp.getInitials())
                .role(tm.getMemberRole() != null ? tm.getMemberRole() : "Member")
                .status(tm.getStatus())
                .sourceType(teamName != null ? "TEAM: " + teamName : "TEAM")
                .createdAt(tm.getCreatedAt())
                .build());
    }

    private ProjectAccessSummaryDto.AccessGrantDto mapGrantDto(UUID orgId, ProjectAccessGrant g) {
        String name = resolveGranteeName(orgId, g.getGranteeType(), g.getGranteeId());
        String sub = "TEAM".equalsIgnoreCase(g.getGranteeType()) ? "Team" : "Employee";
        List<UUID> tIds = taskAccessRepository.findByGrantIdAndStatus(g.getId(), STATUS_ACTIVE).stream()
                .map(pta -> pta.getTask().getId())
                .toList();
        List<UUID> dIds = documentAccessRepository.findByGrantIdAndStatus(g.getId(), STATUS_ACTIVE).stream()
                .map(pda -> pda.getDocument().getId())
                .toList();
        return ProjectAccessSummaryDto.AccessGrantDto.builder()
                .id(g.getId())
                .granteeType(g.getGranteeType())
                .granteeId(g.getGranteeId())
                .granteeName(name)
                .granteeSub(sub)
                .accessScope(g.getAccessScope())
                .permissionLevel(g.getPermissionLevel())
                .permissionSetId(g.getPermissionSet() != null ? g.getPermissionSet().getId() : null)
                .permissionSetName(g.getPermissionSet() != null ? g.getPermissionSet().getName() : null)
                .grantedByName(g.getGrantedBy() != null ? g.getGrantedBy().getFullName() : null)
                .reason(g.getReason())
                .validFrom(g.getValidFrom())
                .validUntil(g.getValidUntil())
                .status(g.getStatus())
                .createdAt(g.getCreatedAt())
                .grantedTaskIds(tIds)
                .grantedDocumentIds(dIds)
                .build();
    }

    private ProjectAccessSummaryDto.TaskAccessGrantDto mapTaskGrantDto(UUID orgId, ProjectTaskAccess pta) {
        return ProjectAccessSummaryDto.TaskAccessGrantDto.builder()
                .id(pta.getId())
                .grantId(pta.getGrant() != null ? pta.getGrant().getId() : null)
                .taskId(pta.getTask() != null ? pta.getTask().getId() : null)
                .taskCode(pta.getTask() != null ? pta.getTask().getTaskCode() : null)
                .taskTitle(pta.getTask() != null ? pta.getTask().getTitle() : null)
                .granteeType(pta.getGranteeType())
                .granteeId(pta.getGranteeId())
                .granteeName(resolveGranteeName(orgId, pta.getGranteeType(), pta.getGranteeId()))
                .canEdit(pta.isCanEdit())
                .canComment(pta.isCanComment())
                .canViewAttachments(pta.isCanViewAttachments())
                .status(pta.getStatus())
                .createdAt(pta.getCreatedAt())
                .build();
    }

    private String resolveGranteeName(UUID orgId, String granteeType, UUID granteeId) {
        if (granteeId == null) return "Unknown";
        if ("TEAM".equalsIgnoreCase(granteeType)) {
            return teamRepository.findByIdAndOrganizationId(granteeId, orgId)
                    .map(Team::getName)
                    .orElse("Team");
        }
        return userRepository.findById(granteeId)
                .map(User::getFullName)
                .orElse("User");
    }

    private String computeInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) return "TM";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length > 1) {
            return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
        }
        return fullName.substring(0, Math.min(2, fullName.length())).toUpperCase(Locale.ROOT);
    }
}
