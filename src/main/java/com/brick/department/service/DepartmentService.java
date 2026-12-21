package com.brick.department.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.dto.*;
import com.brick.department.dto.DepartmentDetailResponseDto.Capabilities;
import com.brick.department.dto.DepartmentDetailResponseDto.DepartmentHeadHistoryDto;
import com.brick.department.dto.DepartmentListingResponseDto.SummaryStats;
import com.brick.department.dto.DepartmentMemberDto.TeamBadge;
import com.brick.department.dto.DepartmentOptionsDto.ParentDepartmentOption;
import com.brick.department.dto.DepartmentTransferPreviewDto.TeamRef;
import com.brick.department.entity.DepartmentActivity;
import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.entity.EmployeeTransfer;
import com.brick.department.repository.DepartmentActivityRepository;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.department.repository.EmployeeTransferRepository;
import com.brick.employee.dto.CreateDepartmentRequestDto;
import com.brick.employee.dto.DepartmentDto;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.notification.service.NotificationService;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.dto.TeamDto;
import com.brick.team.dto.TeamMemberDto;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class DepartmentService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_ARCHIVED = "ARCHIVED";
    public static final String STATUS_INACTIVE = "INACTIVE";
    public static final String STATUS_REMOVED = "REMOVED";

    public static final String VIS_ORG_WIDE = "ORGANIZATION_WIDE";
    public static final String VIS_RESTRICTED = "RESTRICTED";

    public static final String ROLE_TYPE_HEAD = "DEPARTMENT_HEAD";
    public static final String ROLE_TYPE_ASSISTANT = "ASSISTANT_HEAD";

    private static final List<String> CATEGORIES = List.of(
            "Technical", "Creative", "Business", "Administrative", "Operations", "Support", "Other"
    );
    private static final List<String> ICONS = List.of(
            "building", "code", "palette", "megaphone", "trending-up", "users", "wallet", "cog", "headphones", "layers"
    );
    private static final List<String> VISIBILITY_OPTIONS = List.of("Organization-wide", "Restricted");

    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final DepartmentHeadAssignmentRepository headAssignmentRepository;
    private final DepartmentActivityRepository departmentActivityRepository;
    private final EmployeeTransferRepository employeeTransferRepository;
    private final EmployeeRepository employeeRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TaskRepository taskRepository;
    private final OrganizationAccessService accessService;
    private final ActivityService activityService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final com.brick.workspace.service.WorkspaceScopeService workspaceScopeService;

    @Transactional(readOnly = true)
    public List<DepartmentDto> getDepartments() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);

        return departmentRepository.findByOrganizationIdWithDetails(ctx.organization().getId()).stream()
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .map(d -> toDepartmentDto(d, snapshot))
                .toList();
    }

    @Transactional(readOnly = true)
    public DepartmentListingResponseDto getDepartmentsDirectory(
            String search, String status, String category, String sortBy, String sortDir, int page, int size) {
        return getDepartmentsDirectory(search, status, category, null, null, null, sortBy, sortDir, page, size);
    }

    @Transactional(readOnly = true)
    public DepartmentListingResponseDto getDepartmentsDirectory(
            String search, String status, String category,
            String scopeType, UUID departmentId, UUID teamId,
            String sortBy, String sortDir, int page, int size) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        var scopeFilter = (scopeType != null || departmentId != null || teamId != null)
                ? workspaceScopeService.validateRequestedScope(ctx, scopeType, departmentId, teamId)
                : null;
        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);

        List<Department> allDepartments = departmentRepository.findByOrganizationIdWithDetails(ctx.organization().getId());
        List<DepartmentDto> visibleDtos = allDepartments.stream()
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .filter(d -> {
                    if (scopeFilter == null) return true;
                    if (scopeFilter.isSelfOnly()) return false;
                    if (scopeFilter.selectedDepartmentId() != null) {
                        return Objects.equals(d.getId(), scopeFilter.selectedDepartmentId());
                    }
                    return true;
                })
                .map(d -> toDepartmentDto(d, snapshot))
                .toList();

        List<DepartmentDto> filtered = visibleDtos.stream()
                .filter(d -> matchesSearch(d, search))
                .filter(d -> matchesStatus(d, status))
                .filter(d -> matchesCategory(d, category))
                .sorted(buildComparator(sortBy, sortDir))
                .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        List<DepartmentDto> pageItems = filtered.subList(fromIdx, toIdx);
        int totalPages = filtered.isEmpty() ? 1 : (int) Math.ceil((double) filtered.size() / safeSize);

        long activeDepts = visibleDtos.stream().filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus())).count();
        SummaryStats summary = SummaryStats.builder()
                .totalDepartments(visibleDtos.size())
                .activeDepartments(activeDepts)
                .totalTeams(snapshot.totalTeamsCount)
                .totalEmployees(snapshot.distinctActiveEmployees.size())
                .activeProjects(snapshot.activeOrgProjectIds.size())
                .build();

        return DepartmentListingResponseDto.builder()
                .summary(summary)
                .items(pageItems)
                .totalElements(filtered.size())
                .totalPages(totalPages)
                .page(safePage)
                .size(safeSize)
                .canCreateDepartment(accessService.canCreateDepartment(ctx))
                .build();
    }

    @Transactional(readOnly = true)
    public DepartmentOptionsDto getDepartmentOptions(UUID excludeDepartmentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        List<ParentDepartmentOption> parents = departmentRepository
                .findByOrganizationIdWithDetails(ctx.organization().getId())
                .stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .filter(d -> excludeDepartmentId == null || !Objects.equals(d.getId(), excludeDepartmentId))
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .map(d -> ParentDepartmentOption.builder()
                        .id(d.getId())
                        .code(d.getDepartmentCode())
                        .name(d.getName())
                        .status(d.getStatus())
                        .build())
                .toList();

        return DepartmentOptionsDto.builder()
                .categories(CATEGORIES)
                .icons(ICONS)
                .visibilityOptions(VISIBILITY_OPTIONS)
                .parentDepartments(parents)
                .employees(accessService.listSelectableCandidates(ctx))
                .build();
    }

    @Transactional
    public DepartmentDto createDepartment(CreateDepartmentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Creating departments");
        accessService.requireCanCreateDepartment(ctx);

        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Department name is required");
        }
        String trimmedName = req.getName().trim();
        Organization org = ctx.organization();

        if (departmentRepository.findByOrganizationIdAndNameIgnoreCase(org.getId(), trimmedName).isPresent()) {
            throw new BadRequestException("A department with name '" + trimmedName + "' already exists");
        }

        String description = resolveDescription(req.getDescription(), req.getSubtitle(), true);
        String code = resolveUniqueDepartmentCode(org, trimmedName, req.getCode());
        String visibility = normalizeVisibility(req.getVisibility());

        Department parentDept = resolveParentDepartment(org, null, req.getParentDepartmentId());

        Employee headEmp = req.getDepartmentHeadId() != null
                ? accessService.resolveOrProvisionEmployee(org, req.getDepartmentHeadId(), "Department Head")
                : null;
        if (headEmp != null) requireActiveEmployee(headEmp, "Department Head");
        Employee assistantEmp = req.getAssistantDepartmentHeadId() != null
                ? accessService.resolveOrProvisionEmployee(org, req.getAssistantDepartmentHeadId(), "Assistant Department Head")
                : null;
        if (assistantEmp != null) requireActiveEmployee(assistantEmp, "Assistant Department Head");
        Employee reportingEmp = req.getReportingManagerId() != null
                ? accessService.resolveOrProvisionEmployee(org, req.getReportingManagerId(), "Reporting Manager")
                : null;
        if (reportingEmp != null) requireActiveEmployee(reportingEmp, "Reporting Manager");

        long count = departmentRepository.countByOrganizationId(org.getId());
        Department dept = Department.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .departmentCode(code)
                .name(trimmedName)
                .subtitle(trimOrNull(req.getSubtitle()))
                .description(description)
                .category(trimOrNull(req.getCategory()))
                .icon(trimOrNull(req.getIcon()))
                .coverImageUrl(trimOrNull(req.getCoverImageUrl()))
                .parentDepartment(parentDept)
                .headEmployee(headEmp)
                .departmentHead(headEmp != null ? headEmp.getUser() : null)
                .assistantDepartmentHead(assistantEmp)
                .reportingManager(reportingEmp)
                .visibility(visibility)
                .status(STATUS_ACTIVE)
                .allowTeamCreation(req.getAllowTeamCreation() != null ? req.getAllowTeamCreation() : Boolean.TRUE)
                .sortOrder((int) count)
                .createdBy(ctx.user())
                .build();

        dept = departmentRepository.save(dept);

        if (headEmp != null) {
            createHeadAssignmentRow(org, dept, headEmp, ROLE_TYPE_HEAD, ctx.user(), "Initial department head assignment");
            enrollMemberInternal(org, dept, headEmp, "Department Head", null, ctx.user(), true, List.of());
        }
        if (assistantEmp != null && !Objects.equals(assistantEmp.getId(), headEmp != null ? headEmp.getId() : null)) {
            createHeadAssignmentRow(org, dept, assistantEmp, ROLE_TYPE_ASSISTANT, ctx.user(), "Initial assistant head assignment");
            enrollMemberInternal(org, dept, assistantEmp, "Assistant Department Head", null, ctx.user(), true, List.of());
        }

        if (req.getMemberIds() != null && !req.getMemberIds().isEmpty()) {
            UUID headId = headEmp != null ? headEmp.getId() : null;
            UUID assistId = assistantEmp != null ? assistantEmp.getId() : null;
            for (UUID memberOrUserId : req.getMemberIds()) {
                Employee emp = accessService.resolveOrProvisionEmployee(org, memberOrUserId, "Department member");
                requireActiveEmployee(emp, "Department member");
                if (Objects.equals(emp.getId(), headId) || Objects.equals(emp.getId(), assistId)) {
                    continue;
                }
                enrollMemberInternal(org, dept, emp, "Member", null, ctx.user(), true, List.of());
            }
        }

        String summary = "Department \"" + dept.getName() + "\" (" + dept.getDepartmentCode() + ") was created";
        recordDepartmentActivity(org, dept, ctx.user(), "DEPARTMENT_CREATED", summary, null);
        activityService.recordEvent(org, ctx.user(), ActivityEventType.DEPARTMENT_CREATED,
                "DEPARTMENT", dept.getId(), "Created department " + dept.getName(), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), "DEPARTMENT_CREATED", "DEPARTMENT", dept.getId(),
                null, Map.of("name", dept.getName(), "code", dept.getDepartmentCode(), "visibility", dept.getVisibility()),
                null);

        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);
        return toDepartmentDto(dept, snapshot);
    }

    @Transactional(readOnly = true)
    public DepartmentDetailResponseDto getDepartmentDetail(UUID deptId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(deptId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanViewDepartment(ctx, dept);

        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);
        List<DepartmentDto> subDepts = departmentRepository
                .findByOrganizationIdAndParentDepartmentId(ctx.organization().getId(), deptId)
                .stream()
                .filter(sub -> accessService.canViewDepartment(ctx, sub))
                .map(sub -> toDepartmentDto(sub, snapshot))
                .toList();

        List<DepartmentHeadHistoryDto> headHistory = headAssignmentRepository.findByDepartmentIdWithEmployee(deptId)
                .stream()
                .map(h -> DepartmentHeadHistoryDto.builder()
                        .id(h.getId())
                        .employeeId(h.getEmployee().getId())
                        .employeeName(h.getEmployee().getFullName())
                        .employeeInitials(h.getEmployee().getInitials())
                        .roleType(h.getRoleType())
                        .active(h.isActive())
                        .assignedByName(h.getAssignedBy() != null ? h.getAssignedBy().getFullName() : "System")
                        .assignedAt(h.getAssignedAt())
                        .endedAt(h.getEndedAt())
                        .changeReason(h.getChangeReason())
                        .build())
                .toList();

        Page<DepartmentActivity> activityPage = departmentActivityRepository
                .findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(
                        deptId, ctx.organization().getId(), PageRequest.of(0, 15));

        List<DepartmentActivityDto> recentActivity = activityPage.getContent().stream()
                .map(this::toActivityDto)
                .toList();

        boolean canEdit = accessService.canEditDepartment(ctx, dept);
        Capabilities caps = Capabilities.builder()
                .canEdit(canEdit)
                .canArchive(accessService.canArchiveDepartment(ctx, dept))
                .canCreateTeam(accessService.canCreateTeam(ctx, dept) && STATUS_ACTIVE.equalsIgnoreCase(dept.getStatus()))
                .canManageMembers(canEdit && STATUS_ACTIVE.equalsIgnoreCase(dept.getStatus()))
                .canChangeHead(accessService.canArchiveDepartment(ctx, dept) || accessService.isDepartmentLeader(ctx, dept))
                .build();

        return DepartmentDetailResponseDto.builder()
                .department(toDepartmentDto(dept, snapshot))
                .subDepartments(subDepts)
                .headHistory(headHistory)
                .recentActivity(recentActivity)
                .capabilities(caps)
                .build();
    }

    @Transactional
    public DepartmentDto updateDepartment(UUID deptId, UpdateDepartmentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating departments");
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));

        accessService.requireCanEditDepartment(ctx, dept);
        if (!STATUS_ACTIVE.equalsIgnoreCase(dept.getStatus())) {
            throw new ConflictException("Archived departments cannot be edited until reactivated");
        }

        Map<String, Object> beforeState = Map.of(
                "name", dept.getName(),
                "code", dept.getDepartmentCode(),
                "visibility", dept.getVisibility(),
                "headName", resolveHeadDisplayName(dept) != null ? resolveHeadDisplayName(dept) : ""
        );

        if (req.getName() != null && !req.getName().isBlank()) {
            String newName = req.getName().trim();
            if (!newName.equalsIgnoreCase(dept.getName())
                    && departmentRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(org.getId(), newName, deptId)) {
                throw new BadRequestException("A department with name '" + newName + "' already exists");
            }
            dept.setName(newName);
        }

        if (req.getCode() != null && !req.getCode().isBlank()) {
            String newCode = req.getCode().trim().toUpperCase();
            if (!newCode.equalsIgnoreCase(dept.getDepartmentCode())
                    && departmentRepository.existsByOrganizationIdAndDepartmentCodeIgnoreCase(org.getId(), newCode)) {
                throw new BadRequestException("Department code '" + newCode + "' is already in use");
            }
            dept.setDepartmentCode(newCode);
        }

        if (req.getDescription() != null || req.getSubtitle() != null) {
            String desc = resolveDescription(req.getDescription(), req.getSubtitle(), false);
            if (desc != null) {
                dept.setDescription(desc);
            }
            if (req.getSubtitle() != null) {
                dept.setSubtitle(trimOrNull(req.getSubtitle()));
            }
        }
        if (req.getCategory() != null) dept.setCategory(trimOrNull(req.getCategory()));
        if (req.getIcon() != null) dept.setIcon(trimOrNull(req.getIcon()));
        if (req.getCoverImageUrl() != null) dept.setCoverImageUrl(trimOrNull(req.getCoverImageUrl()));
        if (req.getVisibility() != null && !req.getVisibility().isBlank()) {
            dept.setVisibility(normalizeVisibility(req.getVisibility()));
        }
        if (req.getAllowTeamCreation() != null && accessService.canManageOrganizationAdmin(ctx)) {
            dept.setAllowTeamCreation(req.getAllowTeamCreation());
        }

        if (Boolean.TRUE.equals(req.getClearParentDepartment())) {
            dept.setParentDepartment(null);
        } else if (req.getParentDepartmentId() != null) {
            dept.setParentDepartment(resolveParentDepartment(org, deptId, req.getParentDepartmentId()));
        }

        boolean headChanged = false;
        String oldHeadName = resolveHeadDisplayName(dept);
        if (Boolean.TRUE.equals(req.getClearDepartmentHead())) {
            demoteDepartmentRole(deptId, dept.getHeadEmployee(), "Department Head");
            deactivateHeadAssignment(deptId, ROLE_TYPE_HEAD, ctx.user(), req.getChangeReason());
            dept.setHeadEmployee(null);
            dept.setDepartmentHead(null);
            headChanged = oldHeadName != null;
        } else if (req.getDepartmentHeadId() != null) {
            Employee newHead = accessService.resolveOrProvisionEmployee(org, req.getDepartmentHeadId(), "Department Head");
            requireActiveEmployee(newHead, "Department Head");
            if (dept.getHeadEmployee() == null || !Objects.equals(dept.getHeadEmployee().getId(), newHead.getId())) {
                demoteDepartmentRole(deptId, dept.getHeadEmployee(), "Department Head");
                deactivateHeadAssignment(deptId, ROLE_TYPE_HEAD, ctx.user(), req.getChangeReason());
                createHeadAssignmentRow(org, dept, newHead, ROLE_TYPE_HEAD, ctx.user(),
                        req.getChangeReason() != null ? req.getChangeReason() : "Department head updated");
                dept.setHeadEmployee(newHead);
                dept.setDepartmentHead(newHead.getUser());
                enrollMemberInternal(org, dept, newHead, "Department Head", null, ctx.user(), true, List.of());
                if (dept.getAssistantDepartmentHead() != null
                        && Objects.equals(dept.getAssistantDepartmentHead().getId(), newHead.getId())) {
                    deactivateHeadAssignment(deptId, ROLE_TYPE_ASSISTANT, ctx.user(), "Promoted to Department Head");
                    dept.setAssistantDepartmentHead(null);
                }
                headChanged = true;
            }
        }

        if (Boolean.TRUE.equals(req.getClearAssistantDepartmentHead())) {
            demoteDepartmentRole(deptId, dept.getAssistantDepartmentHead(), "Assistant Department Head");
            deactivateHeadAssignment(deptId, ROLE_TYPE_ASSISTANT, ctx.user(), req.getChangeReason());
            dept.setAssistantDepartmentHead(null);
        } else if (req.getAssistantDepartmentHeadId() != null) {
            Employee newAssistant = accessService.resolveOrProvisionEmployee(
                    org, req.getAssistantDepartmentHeadId(), "Assistant Department Head");
            requireActiveEmployee(newAssistant, "Assistant Department Head");
            if (dept.getHeadEmployee() != null && Objects.equals(dept.getHeadEmployee().getId(), newAssistant.getId())) {
                throw new BadRequestException("Current Department Head cannot also be Assistant Department Head");
            }
            if (dept.getAssistantDepartmentHead() == null
                    || !Objects.equals(dept.getAssistantDepartmentHead().getId(), newAssistant.getId())) {
                demoteDepartmentRole(deptId, dept.getAssistantDepartmentHead(), "Assistant Department Head");
                deactivateHeadAssignment(deptId, ROLE_TYPE_ASSISTANT, ctx.user(), req.getChangeReason());
                createHeadAssignmentRow(org, dept, newAssistant, ROLE_TYPE_ASSISTANT, ctx.user(),
                        req.getChangeReason() != null ? req.getChangeReason() : "Assistant head updated");
                dept.setAssistantDepartmentHead(newAssistant);
                enrollMemberInternal(org, dept, newAssistant, "Assistant Department Head", null, ctx.user(), true, List.of());
            }
        }

        if (Boolean.TRUE.equals(req.getClearReportingManager())) {
            dept.setReportingManager(null);
        } else if (req.getReportingManagerId() != null) {
            Employee reportingEmp = accessService.resolveOrProvisionEmployee(org, req.getReportingManagerId(), "Reporting Manager");
            requireActiveEmployee(reportingEmp, "Reporting Manager");
            dept.setReportingManager(reportingEmp);
        }

        dept = departmentRepository.save(dept);

        // Keep denormalized employee.departmentName synchronized on rename
        syncDepartmentNameOnEmployees(org.getId(), dept);

        if (headChanged) {
            String newHeadName = resolveHeadDisplayName(dept);
            String headMsg = "Department Head changed from "
                    + (oldHeadName != null ? oldHeadName : "Unassigned") + " to "
                    + (newHeadName != null ? newHeadName : "Unassigned");
            recordDepartmentActivity(org, dept, ctx.user(), "DEPARTMENT_HEAD_CHANGED", headMsg, req.getChangeReason());
            activityService.recordEvent(org, ctx.user(), ActivityEventType.DEPARTMENT_HEAD_CHANGED,
                    "DEPARTMENT", dept.getId(), dept.getName() + " head updated", headMsg);
            if (dept.getHeadEmployee() != null && dept.getHeadEmployee().getUser() != null) {
                notificationService.recordUserNotifications(
                        org,
                        List.of(dept.getHeadEmployee().getUser()),
                        ctx.user(),
                        "UPDATES",
                        "ASSIGNMENT",
                        "DEPARTMENTS",
                        "Assigned as Department Head: " + dept.getName(),
                        "Department Head Change",
                        headMsg,
                        dept.getName(),
                        "DEPARTMENT",
                        dept.getId(),
                        "/workspace/departments/" + dept.getId());
            }
        }

        String updateSummary = "Department \"" + dept.getName() + "\" configuration updated";
        recordDepartmentActivity(org, dept, ctx.user(), "DEPARTMENT_UPDATED", updateSummary, req.getChangeReason());
        activityService.recordEvent(org, ctx.user(), ActivityEventType.DEPARTMENT_UPDATED,
                "DEPARTMENT", dept.getId(), "Updated department " + dept.getName(), updateSummary);

        Map<String, Object> afterState = Map.of(
                "name", dept.getName(),
                "code", dept.getDepartmentCode(),
                "visibility", dept.getVisibility(),
                "headName", resolveHeadDisplayName(dept) != null ? resolveHeadDisplayName(dept) : ""
        );
        auditLogService.record(org, ctx.user(), ctx.role(), "DEPARTMENT_UPDATED", "DEPARTMENT", dept.getId(),
                beforeState, afterState, req.getChangeReason());

        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);
        return toDepartmentDto(dept, snapshot);
    }

    @Transactional
    public DepartmentDto changeDepartmentStatus(UUID deptId, UpdateStatusRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating department status");
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));

        accessService.requireCanArchiveDepartment(ctx, dept);
        String nextStatus = normalizeStatus(req.getStatus());
        String prevStatus = dept.getStatus();

        if (STATUS_ARCHIVED.equals(nextStatus) || STATUS_INACTIVE.equals(nextStatus)) {
            long activeTeams = teamRepository.countByDepartmentIdAndStatus(deptId, STATUS_ACTIVE);
            if (activeTeams > 0) {
                throw new ConflictException(
                        "Cannot archive department while " + activeTeams + " active team(s) depend on it. Archive or reassign active teams first.");
            }
            List<Department> activeChildren = departmentRepository
                    .findByOrganizationIdAndParentDepartmentId(org.getId(), deptId)
                    .stream()
                    .filter(c -> STATUS_ACTIVE.equalsIgnoreCase(c.getStatus()))
                    .toList();
            if (!activeChildren.isEmpty()) {
                throw new ConflictException(
                        "Cannot archive department while active sub-departments report to it.");
            }
            dept.setArchivedAt(Instant.now());
            dept.setArchivedBy(ctx.user());
        } else {
            dept.setArchivedAt(null);
            dept.setArchivedBy(null);
        }

        dept.setStatus(nextStatus);
        dept = departmentRepository.save(dept);

        String actionType = STATUS_ARCHIVED.equals(nextStatus) ? "DEPARTMENT_ARCHIVED" : "DEPARTMENT_UPDATED";
        String summary = "Department status changed from " + prevStatus + " to " + nextStatus;
        recordDepartmentActivity(org, dept, ctx.user(), actionType, summary, req.getReason());
        activityService.recordEvent(org, ctx.user(),
                STATUS_ARCHIVED.equals(nextStatus) ? ActivityEventType.DEPARTMENT_ARCHIVED : ActivityEventType.DEPARTMENT_UPDATED,
                "DEPARTMENT", dept.getId(), dept.getName() + " " + nextStatus.toLowerCase(), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), actionType, "DEPARTMENT", dept.getId(),
                Map.of("status", prevStatus), Map.of("status", nextStatus), req.getReason());

        OrgMetricsSnapshot snapshot = buildOrgMetricsSnapshot(ctx);
        return toDepartmentDto(dept, snapshot);
    }

    @Transactional(readOnly = true)
    public List<TeamDto> getDepartmentTeams(UUID deptId, String search, String status) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationId(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanViewDepartment(ctx, dept);

        Map<UUID, List<TeamMemberDto>> membersByTeam = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(org.getId())) {
            if (tm.getTeam().getDepartment() == null || !deptId.equals(tm.getTeam().getDepartment().getId())) {
                continue;
            }
            Employee emp = tm.getEmployee();
            membersByTeam.computeIfAbsent(tm.getTeam().getId(), k -> new ArrayList<>())
                    .add(TeamMemberDto.builder()
                            .id(tm.getId())
                            .employeeId(emp.getId())
                            .userId(emp.getUser() != null ? emp.getUser().getId() : null)
                            .fullName(emp.getFullName())
                            .initials(emp.getInitials())
                            .jobTitle(emp.getJobTitle())
                            .departmentId(dept.getId())
                            .departmentName(dept.getName())
                            .email(emp.getEmail())
                            .cardTheme(emp.getCardTheme())
                            .memberRole(tm.getMemberRole())
                            .status(tm.getStatus())
                            .joinedDate(tm.getJoinedDate())
                            .build());
        }

        return teamRepository.findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(deptId, org.getId()).stream()
                .filter(t -> accessService.canViewTeam(ctx, t))
                .filter(t -> status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                        || status.equalsIgnoreCase(t.getStatus()))
                .filter(t -> search == null || search.isBlank()
                        || t.getName().toLowerCase().contains(search.trim().toLowerCase())
                        || t.getCode().toLowerCase().contains(search.trim().toLowerCase()))
                .map(t -> {
                    List<TeamMemberDto> teamMembers = membersByTeam.getOrDefault(t.getId(), List.of());
                    return TeamDto.builder()
                            .id(t.getId())
                            .name(t.getName())
                            .code(t.getCode())
                            .description(t.getDescription())
                            .departmentId(dept.getId())
                            .departmentName(dept.getName())
                            .category(t.getCategory())
                            .status(t.getStatus())
                            .icon(t.getIcon())
                            .logoUrl(t.getLogoUrl())
                            .visibility(t.getVisibility())
                            .teamLeadId(t.getTeamLead() != null ? t.getTeamLead().getId() : null)
                            .teamLeadName(t.getTeamLead() != null ? t.getTeamLead().getFullName() : null)
                            .teamLeadInitials(t.getTeamLead() != null ? t.getTeamLead().getInitials() : null)
                            .teamLeadJobTitle(t.getTeamLead() != null ? t.getTeamLead().getJobTitle() : null)
                            .memberCount(teamMembers.size())
                            .members(teamMembers)
                            .projectCount(countAuthorizedTeamProjects(ctx, t))
                            .createdAt(t.getCreatedAt())
                            .build();
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DepartmentMemberDto> getDepartmentMembers(UUID deptId, String search, String status) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationId(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanViewDepartment(ctx, dept);

        String targetStatus = (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status))
                ? STATUS_ACTIVE : status.trim().toUpperCase();

        Map<UUID, List<TeamBadge>> teamBadgesByEmp = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(org.getId())) {
            if (tm.getTeam() == null || !accessService.canViewTeam(ctx, tm.getTeam())) {
                continue;
            }
            teamBadgesByEmp.computeIfAbsent(tm.getEmployee().getId(), k -> new ArrayList<>())
                    .add(TeamBadge.builder()
                            .id(tm.getTeam().getId())
                            .name(tm.getTeam().getName())
                            .code(tm.getTeam().getCode())
                            .memberRole(tm.getMemberRole())
                            .build());
        }

        List<DepartmentMember> rows = departmentMemberRepository.findByDepartmentIdAndStatusWithEmployee(deptId, targetStatus);
        String q = search != null ? search.trim().toLowerCase() : "";

        return rows.stream()
                .filter(dm -> dm.getEmployee() != null && accessService.canViewEmployee(ctx, dm.getEmployee()))
                .filter(dm -> q.isEmpty()
                        || dm.getEmployee().getFullName().toLowerCase().contains(q)
                        || dm.getEmployee().getEmail().toLowerCase().contains(q)
                        || dm.getEmployee().getJobTitle().toLowerCase().contains(q))
                .map(dm -> {
                    Employee e = dm.getEmployee();
                    return DepartmentMemberDto.builder()
                            .id(dm.getId())
                            .employeeId(e.getId())
                            .userId(e.getUser() != null ? e.getUser().getId() : null)
                            .fullName(e.getFullName())
                            .initials(e.getInitials())
                            .email(e.getEmail())
                            .jobTitle(e.getJobTitle())
                            .cardTheme(e.getCardTheme())
                            .departmentRole(dm.getDepartmentRole())
                            .responsibility(dm.getResponsibility())
                            .membershipStatus(dm.getMembershipStatus())
                            .joinedAt(dm.getJoinedAt())
                            .teams(teamBadgesByEmp.getOrDefault(e.getId(), List.of()))
                            .build();
                })
                .toList();
    }

    @Transactional
    public List<DepartmentMemberDto> assignMembers(UUID deptId, AssignDepartmentMembersRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Assigning department members");
        Department dept = departmentRepository.findByIdAndOrganizationId(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));

        accessService.requireCanEditDepartment(ctx, dept);
        if (!STATUS_ACTIVE.equalsIgnoreCase(dept.getStatus())) {
            throw new BadRequestException("Archived departments cannot accept new members");
        }

        String role = trimOrNull(req.getDepartmentRole()) != null ? req.getDepartmentRole().trim() : "Member";
        String responsibility = trimOrNull(req.getResponsibility());

        for (UUID empOrUserId : req.getMemberIds()) {
            Employee emp = accessService.resolveOrProvisionEmployee(org, empOrUserId, "Employee");
            enrollMemberInternal(org, dept, emp, role, responsibility, ctx.user(),
                    Boolean.TRUE.equals(req.getConfirmReassign()), List.of());
            auditLogService.record(org, ctx.user(), ctx.role(), "DEPARTMENT_MEMBER_ADDED", "DEPARTMENT", dept.getId(),
                    null, Map.of("employeeId", emp.getId(), "employeeName", emp.getFullName(), "role", role),
                    req.getReason());
            if (emp.getUser() != null) {
                notificationService.recordUserNotifications(
                        org,
                        List.of(emp.getUser()),
                        ctx.user(),
                        "UPDATES",
                        "ASSIGNMENT",
                        "DEPARTMENTS",
                        "Assigned to department: " + dept.getName(),
                        "Role: " + role,
                        emp.getFullName() + " joined " + dept.getName() + " as " + role,
                        dept.getName(),
                        "DEPARTMENT",
                        dept.getId(),
                        "/workspace/departments/" + dept.getId());
            }
        }

        return getDepartmentMembers(deptId, null, STATUS_ACTIVE);
    }

    @Transactional(readOnly = true)
    public DepartmentMemberRemovalPreviewDto previewDepartmentMemberRemoval(UUID deptId, UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanEditDepartment(ctx, dept);

        Employee emp = employeeRepository.findByIdAndOrganizationId(employeeId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));

        boolean isDeptHead = dept.getHeadEmployee() != null && Objects.equals(dept.getHeadEmployee().getId(), employeeId);
        List<String> ledTeams = teamLeadAssignmentRepository
                .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), employeeId)
                .stream()
                .filter(tla -> tla.getTeam().getDepartment() != null
                        && Objects.equals(tla.getTeam().getDepartment().getId(), deptId)
                        && STATUS_ACTIVE.equalsIgnoreCase(tla.getTeam().getStatus()))
                .map(tla -> tla.getTeam().getName())
                .toList();

        List<TeamRef> deptTeams = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), employeeId)
                .stream()
                .filter(tm -> tm.getTeam().getDepartment() != null
                        && Objects.equals(tm.getTeam().getDepartment().getId(), deptId)
                        && STATUS_ACTIVE.equalsIgnoreCase(tm.getTeam().getStatus()))
                .map(tm -> TeamRef.builder()
                        .id(tm.getTeam().getId())
                        .code(tm.getTeam().getCode())
                        .name(tm.getTeam().getName())
                        .memberRole(tm.getMemberRole())
                        .build())
                .toList();

        long activeTaskCount = emp.getUser() != null
                ? taskRepository.countByOrganizationIdAndAssigneeIdAndStatusIn(
                        org.getId(), emp.getUser().getId(),
                        List.of(TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.IN_REVIEW))
                : 0L;

        long activeProjectCount = deptTeams.isEmpty() ? 0L : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdInWithDetails(org.getId(), deptTeams.stream().map(TeamRef::getId).toList())
                .stream()
                .map(pta -> pta.getProject().getId())
                .distinct()
                .count();

        String blockingReason = null;
        if (isDeptHead) {
            blockingReason = "Reassign Department Head before removing the current head from this department.";
        } else if (!ledTeams.isEmpty()) {
            blockingReason = emp.getFullName() + " leads active team \"" + ledTeams.get(0)
                    + "\". Reassign Team Lead first.";
        }

        return DepartmentMemberRemovalPreviewDto.builder()
                .employeeId(emp.getId())
                .employeeName(emp.getFullName())
                .departmentId(dept.getId())
                .departmentName(dept.getName())
                .departmentHead(isDeptHead)
                .ledTeams(ledTeams)
                .departmentTeams(deptTeams)
                .activeProjectCount(activeProjectCount)
                .activeTaskCount(activeTaskCount)
                .canRemoveDirectly(!isDeptHead && ledTeams.isEmpty())
                .blockingReason(blockingReason)
                .build();
    }

    @Transactional
    public void removeDepartmentMember(UUID deptId, UUID employeeId) {
        removeDepartmentMember(deptId, employeeId, true);
    }

    @Transactional
    public void removeDepartmentMember(UUID deptId, UUID employeeId, boolean removeDependentTeams) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));

        accessService.requireCanEditDepartment(ctx, dept);

        DepartmentMember dm = departmentMemberRepository
                .findByDepartmentIdAndEmployeeIdAndMembershipStatus(deptId, employeeId, STATUS_ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Active department membership not found"));

        if (dept.getHeadEmployee() != null && Objects.equals(dept.getHeadEmployee().getId(), employeeId)) {
            throw new ConflictException("Reassign Department Head before removing the current Department Head");
        }
        if (dept.getAssistantDepartmentHead() != null && Objects.equals(dept.getAssistantDepartmentHead().getId(), employeeId)) {
            deactivateHeadAssignment(deptId, ROLE_TYPE_ASSISTANT, ctx.user(), "Removed from department");
            dept.setAssistantDepartmentHead(null);
            departmentRepository.save(dept);
        }

        boolean leadsTeamInDept = teamLeadAssignmentRepository
                .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), employeeId)
                .stream()
                .anyMatch(tla -> tla.getTeam().getDepartment() != null
                        && Objects.equals(tla.getTeam().getDepartment().getId(), deptId)
                        && STATUS_ACTIVE.equalsIgnoreCase(tla.getTeam().getStatus()));
        if (leadsTeamInDept) {
            throw new ConflictException("Employee leads an active team in this department. Change Team Lead before removing them.");
        }

        dm.setMembershipStatus(STATUS_REMOVED);
        dm.setPrimary(false);
        dm.setLeftAt(Instant.now());
        departmentMemberRepository.save(dm);

        Employee emp = dm.getEmployee();
        if (removeDependentTeams) {
            for (TeamMember tm : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), employeeId)) {
                if (tm.getTeam().getDepartment() != null && Objects.equals(tm.getTeam().getDepartment().getId(), deptId)) {
                    tm.setStatus(STATUS_REMOVED);
                    tm.setLeftAt(Instant.now());
                    tm.setRemovedBy(ctx.user());
                    teamMemberRepository.save(tm);
                }
            }
        }

        if (emp.getDepartment() != null && Objects.equals(emp.getDepartment().getId(), deptId)) {
            emp.setDepartment(null);
            emp.setDepartmentName("Unassigned");
            employeeRepository.save(emp);
        }

        String summary = emp.getFullName() + " was removed from " + dept.getName();
        recordDepartmentActivity(org, dept, ctx.user(), "DEPARTMENT_MEMBER_REMOVED", summary, null);
        activityService.recordEvent(org, ctx.user(), ActivityEventType.DEPARTMENT_MEMBER_REMOVED,
                "DEPARTMENT", dept.getId(), "Removed member from " + dept.getName(), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), "DEPARTMENT_MEMBER_REMOVED", "DEPARTMENT", dept.getId(),
                Map.of("employeeId", emp.getId(), "employeeName", emp.getFullName(), "removedDependentTeams", removeDependentTeams), null, null);
    }

    @Transactional(readOnly = true)
    public DepartmentTransferPreviewDto previewEmployeeDepartmentTransfer(UUID employeeId, UUID targetDepartmentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();

        Employee emp = employeeRepository.findByIdAndOrganizationId(employeeId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));
        Department targetDept = departmentRepository.findByIdAndOrganizationId(targetDepartmentId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target department not found: " + targetDepartmentId));

        List<TeamLeadAssignment> ledAssignments = teamLeadAssignmentRepository
                .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), emp.getId());
        List<TeamRef> ledTeams = ledAssignments.stream()
                .filter(tla -> "TEAM_LEAD".equals(tla.getRoleType())
                        && STATUS_ACTIVE.equalsIgnoreCase(tla.getTeam().getStatus())
                        && emp.getDepartment() != null
                        && Objects.equals(tla.getTeam().getDepartment().getId(), emp.getDepartment().getId()))
                .map(tla -> TeamRef.builder()
                        .id(tla.getTeam().getId())
                        .code(tla.getTeam().getCode())
                        .name(tla.getTeam().getName())
                        .memberRole("Team Lead")
                        .build())
                .toList();

        List<TeamMember> activeMemberships = teamMemberRepository
                .findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        List<TeamRef> activeTeamRefs = activeMemberships.stream()
                .map(tm -> TeamRef.builder()
                        .id(tm.getTeam().getId())
                        .code(tm.getTeam().getCode())
                        .name(tm.getTeam().getName() + " (" + tm.getTeam().getDepartment().getName() + ")")
                        .memberRole(tm.getMemberRole())
                        .build())
                .toList();

        Set<String> projectNames = new LinkedHashSet<>();
        List<String> ownedProjectNames = new ArrayList<>();
        List<UUID> teamIds = activeMemberships.stream().map(tm -> tm.getTeam().getId()).toList();
        if (!teamIds.isEmpty()) {
            for (ProjectTeamAssignment pta : projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdInWithDetails(org.getId(), teamIds)) {
                projectNames.add(pta.getProject().getName());
            }
        }

        List<String> pendingTaskTitles = Collections.emptyList();
        long pendingTasksCount = 0L;
        if (emp.getUser() != null) {
            List<Task> tasks = taskRepository.findByOrganizationIdAndAssigneeId(
                    org.getId(), emp.getUser().getId(), PageRequest.of(0, 20));
            List<Task> openTasks = tasks.stream()
                    .filter(t -> t.getStatus() != TaskStatus.COMPLETED)
                    .toList();
            pendingTasksCount = openTasks.size();
            pendingTaskTitles = openTasks.stream().map(Task::getTitle).limit(5).toList();

            for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
                if (p.getOwner() != null && Objects.equals(p.getOwner().getId(), emp.getUser().getId())) {
                    ownedProjectNames.add(p.getName());
                }
            }
        }

        List<TeamRef> targetDeptTeams = teamRepository
                .findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(targetDept.getId(), org.getId())
                .stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .map(t -> TeamRef.builder().id(t.getId()).code(t.getCode()).name(t.getName()).memberRole("Member").build())
                .toList();

        boolean blocked = !ledTeams.isEmpty();
        String blockingReason = blocked
                ? emp.getFullName() + " is the active Team Lead of " + ledTeams.get(0).getName()
                + ". Reassign the Team Lead before moving primary department."
                : (!STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus())
                ? "Target department is archived and cannot accept transfers."
                : null);

        return DepartmentTransferPreviewDto.builder()
                .employeeId(emp.getId())
                .employeeName(emp.getFullName())
                .currentDepartmentId(emp.getDepartment() != null ? emp.getDepartment().getId() : null)
                .currentDepartmentName(emp.getDepartment() != null ? emp.getDepartment().getName() : emp.getDepartmentName())
                .targetDepartmentId(targetDept.getId())
                .targetDepartmentName(targetDept.getName())
                .canTransfer(!blocked && STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus()))
                .blockingReason(blockingReason)
                .ledTeams(ledTeams)
                .activeTeamMemberships(activeTeamRefs)
                .activeProjects(new ArrayList<>(projectNames))
                .pendingTasksCount(pendingTasksCount)
                .pendingTaskTitles(pendingTaskTitles)
                .ownedProjectNames(ownedProjectNames)
                .targetDepartmentTeams(targetDeptTeams)
                .build();
    }

    @Transactional
    public DepartmentTransferPreviewDto executeEmployeeDepartmentTransfer(
            UUID employeeId, ChangeEmployeeDepartmentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Transferring employees");
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();

        Employee emp = employeeRepository.findByIdAndOrganizationId(employeeId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));
        requireActiveEmployee(emp, "Transferred");
        Department targetDept = departmentRepository.findByIdAndOrganizationId(req.getTargetDepartmentId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target department not found: " + req.getTargetDepartmentId()));

        if (!STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus())) {
            throw new BadRequestException("Cannot transfer employee into an archived department");
        }

        Department oldDept = emp.getDepartment();
        String oldDeptName = oldDept != null ? oldDept.getName() : emp.getDepartmentName();
        UUID oldDeptId = oldDept != null ? oldDept.getId() : null;
        String previousJobTitle = emp.getJobTitle();
        if (oldDept != null && !Objects.equals(oldDept.getId(), targetDept.getId())
                && oldDept.getHeadEmployee() != null
                && Objects.equals(oldDept.getHeadEmployee().getId(), emp.getId())) {
            throw new ConflictException(emp.getFullName() + " is the active Department Head of "
                    + oldDept.getName() + ". Reassign Department Head before transferring.");
        }

        String teamAction = req.getTeamAction() != null && !req.getTeamAction().isBlank()
                ? req.getTeamAction().trim().toUpperCase(Locale.ROOT)
                : "REMOVE_OLD_TEAMS";

        List<TeamMember> activeMemberships = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        List<UUID> teamIdsToRemove = new ArrayList<>();
        if (req.getRemoveTeamIds() != null && !req.getRemoveTeamIds().isEmpty()) {
            teamIdsToRemove.addAll(req.getRemoveTeamIds());
        } else if (!"KEEP_CROSS_DEPT".equals(teamAction) && !"KEEP_MEMBERSHIPS".equals(teamAction) && oldDeptId != null) {
            for (TeamMember tm : activeMemberships) {
                if (tm.getTeam().getDepartment() != null && Objects.equals(tm.getTeam().getDepartment().getId(), oldDeptId)) {
                    teamIdsToRemove.add(tm.getTeam().getId());
                }
            }
        }

        String role = trimOrNull(req.getDepartmentRole()) != null ? req.getDepartmentRole().trim() : "Member";
        enrollMemberInternal(org, targetDept, emp, role, trimOrNull(req.getResponsibility()),
                ctx.user(), true, teamIdsToRemove);

        String newJobTitle = trimOrNull(req.getNewJobTitle());
        if (newJobTitle != null) {
            emp.setJobTitle(newJobTitle);
            employeeRepository.save(emp);
        }

        if ("MOVE_TO_TARGET_TEAM".equals(teamAction) && req.getTargetTeamId() != null) {
            Team targetTeam = teamRepository.findByIdAndOrganizationIdWithDetails(req.getTargetTeamId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Target team not found in organization"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(targetTeam.getStatus())) {
                throw new BadRequestException("Cannot assign transferred employee to an archived team");
            }
            if (targetTeam.getDepartment() == null || !Objects.equals(targetTeam.getDepartment().getId(), targetDept.getId())) {
                throw new BadRequestException("Target team must belong to the target department");
            }
            if (!teamMemberRepository.existsByTeamIdAndEmployeeIdAndStatus(targetTeam.getId(), emp.getId(), STATUS_ACTIVE)) {
                teamMemberRepository.save(TeamMember.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .team(targetTeam)
                        .employee(emp)
                        .memberRole("Member")
                        .status(STATUS_ACTIVE)
                        .joinedDate(LocalDate.now())
                        .addedBy(ctx.user())
                        .build());
            }
        }

        LocalDate effectiveDate = req.getEffectiveDate() != null ? req.getEffectiveDate() : LocalDate.now();
        String transferReason = trimOrNull(req.getReason()) != null ? req.getReason().trim() : "Internal transfer";

        EmployeeTransfer transferRecord = EmployeeTransfer.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .employee(emp)
                .fromDepartment(oldDept)
                .toDepartment(targetDept)
                .effectiveDate(effectiveDate)
                .reason(transferReason)
                .additionalNotes(trimOrNull(req.getAdditionalNotes()))
                .previousJobTitle(previousJobTitle)
                .newJobTitle(newJobTitle != null ? newJobTitle : previousJobTitle)
                .departmentRole(role)
                .teamAction(teamAction)
                .transferredBy(ctx.user())
                .build();
        employeeTransferRepository.save(transferRecord);

        auditLogService.record(org, ctx.user(), ctx.role(), "EMPLOYEE_DEPARTMENT_CHANGED", "EMPLOYEE", emp.getId(),
                Map.of("departmentId", oldDeptId != null ? oldDeptId.toString() : "", "departmentName", oldDeptName),
                Map.of("departmentId", targetDept.getId().toString(), "departmentName", targetDept.getName(),
                        "effectiveDate", effectiveDate.toString(), "teamAction", teamAction),
                transferReason);
        String msg = emp.getFullName() + " transferred from " + oldDeptName + " to " + targetDept.getName();
        activityService.recordEvent(org, ctx.user(), ActivityEventType.EMPLOYEE_DEPARTMENT_CHANGED,
                "EMPLOYEE", emp.getId(), emp.getFullName() + " moved to " + targetDept.getName(), msg);
        List<User> transferTargets = new ArrayList<>();
        if (emp.getUser() != null) transferTargets.add(emp.getUser());
        if (targetDept.getHeadEmployee() != null && targetDept.getHeadEmployee().getUser() != null) {
            transferTargets.add(targetDept.getHeadEmployee().getUser());
        }
        notificationService.recordUserNotifications(
                org,
                transferTargets,
                ctx.user(),
                "UPDATES",
                "ASSIGNMENT",
                "DEPARTMENTS",
                "Department transfer to " + targetDept.getName(),
                "Effective " + effectiveDate + " · " + transferReason,
                msg,
                targetDept.getName(),
                "EMPLOYEE",
                emp.getId(),
                "/workspace/employees/" + emp.getId());

        return previewEmployeeDepartmentTransfer(employeeId, targetDept.getId());
    }

    @Transactional(readOnly = true)
    public List<DepartmentProjectDto> getDepartmentProjects(UUID deptId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationId(deptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanViewDepartment(ctx, dept);

        List<Team> deptTeams = teamRepository.findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(deptId, org.getId());
        Map<UUID, Team> teamsById = new HashMap<>();
        deptTeams.forEach(t -> teamsById.put(t.getId(), t));

        Map<UUID, DepartmentProjectDto> seenProjects = new LinkedHashMap<>();

        if (!teamsById.isEmpty()) {
            for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                    .findByOrganizationIdAndTeamIdInWithDetails(org.getId(), teamsById.keySet())) {
                Project p = pta.getProject();
                if (accessService.canViewProject(ctx, p)) {
                    seenProjects.putIfAbsent(p.getId(), toDepartmentProjectDto(p, pta.getTeam().getId(), pta.getTeam().getName()));
                }
            }
        }

        for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
            if (seenProjects.containsKey(p.getId())) {
                continue;
            }
            boolean belongsToDept = Objects.equals(p.getDepartmentId(), deptId)
                    || (p.getTeamId() != null && teamsById.containsKey(p.getTeamId()));
            if (belongsToDept && accessService.canViewProject(ctx, p)) {
                Team matchedTeam = p.getTeamId() != null ? teamsById.get(p.getTeamId()) : null;
                seenProjects.put(p.getId(), toDepartmentProjectDto(
                        p, p.getTeamId(), matchedTeam != null ? matchedTeam.getName() : p.getTeamName()));
            }
        }

        return new ArrayList<>(seenProjects.values());
    }

    @Transactional(readOnly = true)
    public Page<DepartmentActivityDto> getDepartmentActivity(UUID deptId, int page, int size) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Department dept = departmentRepository.findByIdAndOrganizationId(deptId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + deptId));
        accessService.requireCanViewDepartment(ctx, dept);

        return departmentActivityRepository
                .findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(
                        deptId, ctx.organization().getId(), PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(this::toActivityDto);
    }

    /**
     * Enrolls or moves an employee into a target department, guarding Team Lead invariants.
     */
    @Transactional
    public void enrollMemberInternal(
            Organization org,
            Department targetDept,
            Employee emp,
            String role,
            String responsibility,
            User actorUser,
            boolean allowTransfer,
            List<UUID> removeTeamIds) {
        requireActiveEmployee(emp, "Department member");
        Optional<DepartmentMember> alreadyInTarget = departmentMemberRepository
                .findByDepartmentIdAndEmployeeIdAndMembershipStatus(targetDept.getId(), emp.getId(), STATUS_ACTIVE);

        if (alreadyInTarget.isPresent()) {
            DepartmentMember dm = alreadyInTarget.get();
            if (role != null && !role.isBlank()) {
                dm.setDepartmentRole(role);
            }
            if (responsibility != null) {
                dm.setResponsibility(responsibility);
            }
            departmentMemberRepository.save(dm);
        } else {
            Optional<DepartmentMember> previousPrimaryOpt = departmentMemberRepository
                    .findFirstByOrganizationIdAndEmployeeIdAndMembershipStatusAndPrimaryTrue(
                            org.getId(), emp.getId(), STATUS_ACTIVE);
            Department oldDept = previousPrimaryOpt.map(DepartmentMember::getDepartment)
                    .orElse(emp.getDepartment());

            boolean isHeadAssignment = "Department Head".equalsIgnoreCase(role)
                    || "Assistant Department Head".equalsIgnoreCase(role);
            if (isHeadAssignment && previousPrimaryOpt.isPresent()
                    && oldDept != null && !Objects.equals(oldDept.getId(), targetDept.getId())) {
                DepartmentMember secondary = DepartmentMember.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .department(targetDept)
                        .employee(emp)
                        .departmentRole(role)
                        .responsibility(responsibility)
                        .membershipStatus(STATUS_ACTIVE)
                        .primary(false)
                        .joinedAt(Instant.now())
                        .addedBy(actorUser)
                        .build();
                departmentMemberRepository.save(secondary);
                recordDepartmentActivity(org, targetDept, actorUser, "DEPARTMENT_MEMBER_ADDED",
                        emp.getFullName() + " joined " + targetDept.getName() + " as " + secondary.getDepartmentRole(), null);
                return;
            }

            if (oldDept != null && !Objects.equals(oldDept.getId(), targetDept.getId())) {
                if (oldDept.getHeadEmployee() != null && Objects.equals(oldDept.getHeadEmployee().getId(), emp.getId())) {
                    throw new ConflictException(emp.getFullName() + " is the active Department Head of "
                            + oldDept.getName() + ". Reassign Department Head before moving primary department.");
                }
                List<TeamLeadAssignment> activeLedTeams = teamLeadAssignmentRepository
                        .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), emp.getId());
                for (TeamLeadAssignment tla : activeLedTeams) {
                    if ("TEAM_LEAD".equals(tla.getRoleType())
                            && STATUS_ACTIVE.equalsIgnoreCase(tla.getTeam().getStatus())
                            && Objects.equals(tla.getTeam().getDepartment().getId(), oldDept.getId())) {
                        throw new ConflictException(emp.getFullName() + " leads active team \""
                                + tla.getTeam().getName() + "\" in " + oldDept.getName()
                                + ". Reassign Team Lead before moving primary department.");
                    }
                }
                if (!allowTransfer) {
                    throw new ConflictException(emp.getFullName() + " currently belongs to "
                            + oldDept.getName() + ". Confirm department transfer to reassign.");
                }
                if (oldDept.getAssistantDepartmentHead() != null
                        && Objects.equals(oldDept.getAssistantDepartmentHead().getId(), emp.getId())) {
                    deactivateHeadAssignment(oldDept.getId(), ROLE_TYPE_ASSISTANT, actorUser,
                            "Transferred to " + targetDept.getName());
                    oldDept.setAssistantDepartmentHead(null);
                    departmentRepository.save(oldDept);
                }

                if (previousPrimaryOpt.isPresent()) {
                    DepartmentMember oldDm = previousPrimaryOpt.get();
                    oldDm.setMembershipStatus(STATUS_REMOVED);
                    oldDm.setPrimary(false);
                    oldDm.setLeftAt(Instant.now());
                    departmentMemberRepository.save(oldDm);
                    recordDepartmentActivity(org, oldDept, actorUser, "DEPARTMENT_MEMBER_REMOVED",
                            emp.getFullName() + " transferred to " + targetDept.getName(), null);
                }

                if (removeTeamIds != null && !removeTeamIds.isEmpty()) {
                    for (UUID teamId : removeTeamIds) {
                        teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId()).ifPresent(teamToLeave -> {
                            if (teamToLeave.getTeamLead() != null && Objects.equals(teamToLeave.getTeamLead().getId(), emp.getId())
                                    && STATUS_ACTIVE.equalsIgnoreCase(teamToLeave.getStatus())) {
                                throw new ConflictException(emp.getFullName() + " leads active team \""
                                        + teamToLeave.getName() + "\". Reassign Team Lead before removing team membership.");
                            }
                            if (teamToLeave.getAssistantTeamLead() != null
                                    && Objects.equals(teamToLeave.getAssistantTeamLead().getId(), emp.getId())) {
                                teamLeadAssignmentRepository.findByTeamIdAndRoleTypeAndActiveTrue(teamId, "ASSISTANT_LEAD")
                                        .ifPresent(tla -> {
                                            tla.setActive(false);
                                            tla.setEndedAt(Instant.now());
                                            tla.setEndedBy(actorUser);
                                            tla.setChangeReason("Department transfer");
                                            teamLeadAssignmentRepository.save(tla);
                                        });
                                teamToLeave.setAssistantTeamLead(null);
                                teamRepository.save(teamToLeave);
                            }
                        });
                        teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, emp.getId(), STATUS_ACTIVE)
                                .ifPresent(tm -> {
                                    tm.setStatus(STATUS_REMOVED);
                                    tm.setLeftAt(Instant.now());
                                    tm.setRemovedBy(actorUser);
                                    teamMemberRepository.save(tm);
                                });
                    }
                }
            }

            DepartmentMember created = DepartmentMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .department(targetDept)
                    .employee(emp)
                    .departmentRole(role != null ? role : "Member")
                    .responsibility(responsibility)
                    .membershipStatus(STATUS_ACTIVE)
                    .primary(true)
                    .joinedAt(Instant.now())
                    .addedBy(actorUser)
                    .build();
            departmentMemberRepository.save(created);
            recordDepartmentActivity(org, targetDept, actorUser, "DEPARTMENT_MEMBER_ADDED",
                    emp.getFullName() + " joined " + targetDept.getName() + " as " + created.getDepartmentRole(), null);
        }

        emp.setDepartment(targetDept);
        emp.setDepartmentName(targetDept.getName());
        employeeRepository.save(emp);
    }

    public void recordDepartmentActivity(
            Organization org, Department dept, User actorUser, String actionType, String summary, String metadata) {
        DepartmentActivity act = DepartmentActivity.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(dept)
                .actorUser(actorUser)
                .actorName(actorUser != null ? actorUser.getFullName() : "System")
                .actionType(actionType)
                .summary(summary)
                .metadataJson(metadata)
                .build();
        departmentActivityRepository.save(act);
    }

    private void createHeadAssignmentRow(
            Organization org, Department dept, Employee emp, String roleType, User actor, String reason) {
        DepartmentHeadAssignment row = DepartmentHeadAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(dept)
                .employee(emp)
                .roleType(roleType)
                .active(true)
                .assignedBy(actor)
                .changeReason(reason)
                .build();
        headAssignmentRepository.save(row);
    }

    private void requireActiveEmployee(Employee emp, String roleLabel) {
        if (emp != null && emp.getStatus() != null && !STATUS_ACTIVE.equalsIgnoreCase(emp.getStatus())) {
            throw new BadRequestException(roleLabel + " employee \"" + emp.getFullName() + "\" is not active");
        }
    }

    private void demoteDepartmentRole(UUID deptId, Employee oldEmployee, String expectedRole) {
        if (oldEmployee == null) return;
        departmentMemberRepository.findByDepartmentIdAndEmployeeIdAndMembershipStatus(deptId, oldEmployee.getId(), STATUS_ACTIVE)
                .ifPresent(dm -> {
                    if (expectedRole.equalsIgnoreCase(dm.getDepartmentRole())) {
                        dm.setDepartmentRole("Member");
                        departmentMemberRepository.save(dm);
                    }
                });
    }

    private void deactivateHeadAssignment(UUID deptId, String roleType, User actor, String reason) {
        headAssignmentRepository.findByDepartmentIdAndRoleTypeAndActiveTrue(deptId, roleType)
                .ifPresent(existing -> {
                    existing.setActive(false);
                    existing.setEndedAt(Instant.now());
                    existing.setEndedBy(actor);
                    if (reason != null && !reason.isBlank()) {
                        existing.setChangeReason(reason);
                    }
                    headAssignmentRepository.save(existing);
                });
    }

    private void syncDepartmentNameOnEmployees(UUID orgId, Department dept) {
        List<Employee> deptEmployees = employeeRepository.findByOrganizationIdAndDepartmentIdOrderBySortOrderAsc(orgId, dept.getId());
        for (Employee e : deptEmployees) {
            if (!dept.getName().equals(e.getDepartmentName())) {
                e.setDepartmentName(dept.getName());
                employeeRepository.save(e);
            }
        }
    }

    private Department resolveParentDepartment(Organization org, UUID selfDeptId, UUID parentId) {
        if (parentId == null) {
            return null;
        }
        if (selfDeptId != null && Objects.equals(selfDeptId, parentId)) {
            throw new BadRequestException("A department cannot be its own parent");
        }
        Department parent = departmentRepository.findByIdAndOrganizationId(parentId, org.getId())
                .orElseThrow(() -> new BadRequestException("Parent department not found in organization"));
        if (!STATUS_ACTIVE.equalsIgnoreCase(parent.getStatus())) {
            throw new BadRequestException("Parent department must be active");
        }
        // Prevent cycles up the parent chain
        Department cursor = parent;
        Set<UUID> visited = new HashSet<>();
        while (cursor != null) {
            if (selfDeptId != null && Objects.equals(cursor.getId(), selfDeptId)) {
                throw new BadRequestException("Circular department hierarchy is not allowed");
            }
            if (!visited.add(cursor.getId())) {
                break;
            }
            cursor = cursor.getParentDepartment();
        }
        return parent;
    }

    private String resolveDescription(String description, String subtitle, boolean required) {
        String candidate = description != null && !description.isBlank() ? description.trim()
                : (subtitle != null && !subtitle.isBlank() ? subtitle.trim() : null);
        if (required && (candidate == null || candidate.isBlank())) {
            throw new BadRequestException("Department description is required");
        }
        return candidate;
    }

    private String resolveUniqueDepartmentCode(Organization org, String name, String requestedCode) {
        if (requestedCode != null && !requestedCode.isBlank()) {
            String candidate = requestedCode.trim().toUpperCase();
            if (departmentRepository.existsByOrganizationIdAndDepartmentCodeIgnoreCase(org.getId(), candidate)) {
                throw new BadRequestException("Department code '" + candidate + "' already exists");
            }
            return candidate;
        }
        String clean = name.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
        String prefix = clean.length() >= 4 ? clean.substring(0, 4) : (clean + "DEPT").substring(0, 4);
        int seq = (int) departmentRepository.countByOrganizationId(org.getId()) + 1;
        String candidate = String.format("DEPT-%s-%02d", prefix, seq);
        while (departmentRepository.existsByOrganizationIdAndDepartmentCodeIgnoreCase(org.getId(), candidate)) {
            seq++;
            candidate = String.format("DEPT-%s-%02d", prefix, seq);
        }
        return candidate;
    }

    private String normalizeVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return VIS_ORG_WIDE;
        }
        String normalized = raw.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        if (!VIS_ORG_WIDE.equals(normalized) && !VIS_RESTRICTED.equals(normalized)) {
            throw new BadRequestException("Invalid visibility option: " + raw);
        }
        return normalized;
    }

    private String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Status is required");
        }
        String normalized = raw.trim().toUpperCase();
        if (!STATUS_ACTIVE.equals(normalized) && !STATUS_ARCHIVED.equals(normalized) && !STATUS_INACTIVE.equals(normalized)) {
            throw new BadRequestException("Invalid status: " + raw);
        }
        return normalized;
    }

    private String trimOrNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private String resolveHeadDisplayName(Department d) {
        if (d.getHeadEmployee() != null) {
            return d.getHeadEmployee().getFullName();
        }
        if (d.getDepartmentHead() != null) {
            return d.getDepartmentHead().getFullName();
        }
        return null;
    }

    private OrgMetricsSnapshot buildOrgMetricsSnapshot(AccessContext ctx) {
        UUID orgId = ctx.organization().getId();
        Map<UUID, Set<UUID>> membersByDept = new HashMap<>();
        Set<UUID> distinctEmployees = new HashSet<>();

        for (DepartmentMember dm : departmentMemberRepository.findAllActiveByOrganizationId(orgId)) {
            if (dm.getEmployee() == null || !STATUS_ACTIVE.equalsIgnoreCase(dm.getEmployee().getStatus())) {
                continue;
            }
            UUID deptId = dm.getDepartment().getId();
            UUID empId = dm.getEmployee().getId();
            membersByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(empId);
            distinctEmployees.add(empId);
        }
        // Include any legacy active employees referencing department without department_members row
        for (Employee e : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (STATUS_ACTIVE.equalsIgnoreCase(e.getStatus()) && e.getDepartment() != null) {
                membersByDept.computeIfAbsent(e.getDepartment().getId(), k -> new HashSet<>()).add(e.getId());
                distinctEmployees.add(e.getId());
            }
        }

        List<Team> orgTeams = teamRepository.findByOrganizationIdWithDetails(orgId);
        Map<UUID, Integer> teamCountByDept = new HashMap<>();
        Map<UUID, UUID> teamToDept = new HashMap<>();
        for (Team t : orgTeams) {
            if (t.getDepartment() != null) {
                teamCountByDept.merge(t.getDepartment().getId(), 1, Integer::sum);
                teamToDept.put(t.getId(), t.getDepartment().getId());
            }
        }

        Map<UUID, Set<UUID>> projectIdsByDept = new HashMap<>();
        Set<UUID> activeOrgProjectIds = new HashSet<>();
        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(orgId);
        Map<UUID, Project> projectsById = new HashMap<>();
        allProjects.forEach(p -> projectsById.put(p.getId(), p));

        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdInWithDetails(orgId, teamToDept.keySet().isEmpty()
                        ? List.of(UUID.randomUUID()) : teamToDept.keySet())) {
            if (pta.getProject() == null || !accessService.canViewProject(ctx, pta.getProject())) {
                continue;
            }
            UUID deptId = teamToDept.get(pta.getTeam().getId());
            if (deptId != null) {
                projectIdsByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(pta.getProject().getId());
                if (isProjectActive(pta.getProject())) {
                    activeOrgProjectIds.add(pta.getProject().getId());
                }
            }
        }

        for (Project p : allProjects) {
            if (!accessService.canViewProject(ctx, p)) {
                continue;
            }
            UUID deptId = p.getDepartmentId();
            if (deptId == null && p.getTeamId() != null) {
                deptId = teamToDept.get(p.getTeamId());
            }
            if (deptId != null) {
                projectIdsByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(p.getId());
                if (isProjectActive(p)) {
                    activeOrgProjectIds.add(p.getId());
                }
            }
        }

        return new OrgMetricsSnapshot(membersByDept, distinctEmployees, teamCountByDept, orgTeams.size(), projectIdsByDept, activeOrgProjectIds);
    }

    private boolean isProjectActive(Project p) {
        return p.getStatus() == ProjectStatus.ACTIVE || p.getStatus() == ProjectStatus.ON_HOLD;
    }

    private int countAuthorizedTeamProjects(AccessContext ctx, Team t) {
        Set<UUID> ids = new HashSet<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdWithDetails(ctx.organization().getId(), t.getId())) {
            if (accessService.canViewProject(ctx, pta.getProject())) {
                ids.add(pta.getProject().getId());
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(ctx.organization().getId())) {
            if (Objects.equals(p.getTeamId(), t.getId()) && accessService.canViewProject(ctx, p)) {
                ids.add(p.getId());
            }
        }
        return ids.size();
    }

    private DepartmentDto toDepartmentDto(Department d, OrgMetricsSnapshot snapshot) {
        String headName = resolveHeadDisplayName(d);
        UUID headEmpId = d.getHeadEmployee() != null ? d.getHeadEmployee().getId() : null;
        UUID headUserId = d.getDepartmentHead() != null ? d.getDepartmentHead().getId()
                : (d.getHeadEmployee() != null && d.getHeadEmployee().getUser() != null
                ? d.getHeadEmployee().getUser().getId() : null);

        return DepartmentDto.builder()
                .id(d.getId())
                .code(d.getDepartmentCode())
                .name(d.getName())
                .subtitle(d.getSubtitle())
                .description(d.getDescription() != null ? d.getDescription() : d.getSubtitle())
                .category(d.getCategory())
                .icon(d.getIcon())
                .coverImageUrl(d.getCoverImageUrl())
                .parentDepartmentId(d.getParentDepartment() != null ? d.getParentDepartment().getId() : null)
                .parentDepartmentName(d.getParentDepartment() != null ? d.getParentDepartment().getName() : null)
                .headEmployeeId(headEmpId)
                .headUserId(headUserId)
                .headName(headName)
                .headInitials(headName != null ? OrganizationAccessService.computeInitials(headName) : null)
                .assistantHeadId(d.getAssistantDepartmentHead() != null ? d.getAssistantDepartmentHead().getId() : null)
                .assistantHeadName(d.getAssistantDepartmentHead() != null ? d.getAssistantDepartmentHead().getFullName() : null)
                .reportingManagerId(d.getReportingManager() != null ? d.getReportingManager().getId() : null)
                .reportingManagerName(d.getReportingManager() != null ? d.getReportingManager().getFullName() : null)
                .visibility(d.getVisibility())
                .status(d.getStatus())
                .allowTeamCreation(!Boolean.FALSE.equals(d.getAllowTeamCreation()))
                .teamCount(snapshot.teamCountByDept.getOrDefault(d.getId(), 0))
                .memberCount(snapshot.membersByDept.getOrDefault(d.getId(), Set.of()).size())
                .projectCount(snapshot.projectIdsByDept.getOrDefault(d.getId(), Set.of()).size())
                .createdByName(d.getCreatedBy() != null ? d.getCreatedBy().getFullName() : null)
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    private DepartmentProjectDto toDepartmentProjectDto(Project p, UUID teamId, String teamName) {
        return DepartmentProjectDto.builder()
                .id(p.getId())
                .projectCode(p.getProjectCode())
                .name(p.getName())
                .description(p.getDescription())
                .ownerName(p.getOwner() != null ? p.getOwner().getFullName() : "Unassigned")
                .ownerInitials(p.getOwner() != null ? OrganizationAccessService.computeInitials(p.getOwner().getFullName()) : "--")
                .teamId(teamId)
                .teamName(teamName)
                .priority(p.getPriority())
                .status(p.getStatus() != null ? p.getStatus().name() : null)
                .health(p.getHealth())
                .dueDate(p.getDueDate())
                .progress(p.getProgress() != null ? p.getProgress() : 0)
                .build();
    }

    private DepartmentActivityDto toActivityDto(DepartmentActivity a) {
        return DepartmentActivityDto.builder()
                .id(a.getId())
                .departmentId(a.getDepartment().getId())
                .actorUserId(a.getActorUser() != null ? a.getActorUser().getId() : null)
                .actorName(a.getActorName())
                .actionType(a.getActionType())
                .summary(a.getSummary())
                .metadataJson(a.getMetadataJson())
                .createdAt(a.getCreatedAt())
                .build();
    }

    private boolean matchesSearch(DepartmentDto d, String search) {
        if (search == null || search.isBlank()) return true;
        String q = search.trim().toLowerCase();
        return (d.getName() != null && d.getName().toLowerCase().contains(q))
                || (d.getCode() != null && d.getCode().toLowerCase().contains(q))
                || (d.getHeadName() != null && d.getHeadName().toLowerCase().contains(q));
    }

    private boolean matchesStatus(DepartmentDto d, String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return true;
        return status.equalsIgnoreCase(d.getStatus());
    }

    private boolean matchesCategory(DepartmentDto d, String category) {
        if (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category)) return true;
        return category.equalsIgnoreCase(d.getCategory());
    }

    private Comparator<DepartmentDto> buildComparator(String sortBy, String sortDir) {
        boolean desc = "desc".equalsIgnoreCase(sortDir);
        Comparator<DepartmentDto> cmp;
        if ("createdAt".equalsIgnoreCase(sortBy)) {
            cmp = Comparator.comparing(DepartmentDto::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        } else if ("employeeCount".equalsIgnoreCase(sortBy)) {
            cmp = Comparator.comparingInt(DepartmentDto::getMemberCount);
        } else {
            cmp = Comparator.comparing(d -> d.getName() != null ? d.getName().toLowerCase() : "");
        }
        return desc ? cmp.reversed() : cmp;
    }

    private record OrgMetricsSnapshot(
            Map<UUID, Set<UUID>> membersByDept,
            Set<UUID> distinctActiveEmployees,
            Map<UUID, Integer> teamCountByDept,
            long totalTeamsCount,
            Map<UUID, Set<UUID>> projectIdsByDept,
            Set<UUID> activeOrgProjectIds
    ) {}
}
