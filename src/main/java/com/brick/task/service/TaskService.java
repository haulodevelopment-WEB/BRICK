package com.brick.task.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.dto.CreateTaskRequestDto;
import com.brick.task.dto.TaskOptionsDto;
import com.brick.task.dto.TaskSubtaskDto;
import com.brick.task.dto.TaskSubtaskRequestDto;
import com.brick.task.dto.UpdateTaskRequestDto;
import com.brick.task.entity.KanbanColumn;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskSubtask;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.task.repository.TaskSubtaskRepository;
import com.brick.profile.overview.service.TaskHistoryService;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskService {

    private static final DateTimeFormatter DATE_FMT_EEE_DD_MMM = DateTimeFormatter.ofPattern("EEE, dd MMM");

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final OrganizationAccessService accessService;
    private final ApplicationEventPublisher eventPublisher;
    private final DeadlineReminderService deadlineReminderService;
    private final TaskHistoryService taskHistoryService;
    private final ProjectActivityRecorder projectActivityRecorder;
    private final TaskSubtaskRepository taskSubtaskRepository;
    private final UserTimezoneResolver userTimezoneResolver;

    private static boolean isPersonal(Organization org) {
        return org != null && "PERSONAL".equalsIgnoreCase(org.getAccountType());
    }

    private static boolean isValidPersonalTransition(TaskStatus from, TaskStatus to) {
        if (from == to) return true;
        return switch (from) {
            case TODO -> to == TaskStatus.IN_PROGRESS || to == TaskStatus.BLOCKED
                    || to == TaskStatus.COMPLETED || to == TaskStatus.CANCELLED;
            case IN_PROGRESS -> to == TaskStatus.IN_REVIEW || to == TaskStatus.BLOCKED
                    || to == TaskStatus.COMPLETED || to == TaskStatus.TODO || to == TaskStatus.CANCELLED;
            case IN_REVIEW -> to == TaskStatus.COMPLETED || to == TaskStatus.IN_PROGRESS
                    || to == TaskStatus.BLOCKED;
            case BLOCKED -> to == TaskStatus.IN_PROGRESS || to == TaskStatus.TODO
                    || to == TaskStatus.CANCELLED;
            case COMPLETED -> to == TaskStatus.IN_PROGRESS || to == TaskStatus.TODO;
            case CANCELLED -> to == TaskStatus.TODO;
        };
    }

    @Transactional
    public PriorityTaskDto createTask(CreateTaskRequestDto request) {
        if (request == null || request.getTitle() == null || request.getTitle().trim().isBlank()) {
            throw new BadRequestException("Task title is required");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        com.brick.security.PermissionScopeType checkScope = com.brick.security.PermissionScopeType.BUSINESS_UNIT;
        UUID checkScopeId = null;
        if (request.getTeamId() != null) {
            checkScope = com.brick.security.PermissionScopeType.TEAM;
            checkScopeId = request.getTeamId();
        } else if (request.getProjectId() != null) {
            checkScope = com.brick.security.PermissionScopeType.PROJECT;
            checkScopeId = request.getProjectId();
        }
        if (!accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_TASKS, OrganizationAccessService.ACTION_CREATE, checkScope, checkScopeId)) {
            throw new ForbiddenException("You do not have permission to create tasks");
        }

        // 1. Resolve Kanban Column
        KanbanColumn column = KanbanColumn.NOW;
        if (request.getColumn() != null && !request.getColumn().isBlank()) {
            try {
                column = KanbanColumn.fromString(request.getColumn().trim());
            } catch (Exception e) {
                column = KanbanColumn.NOW;
            }
        }

        // 2. Resolve Priority
        TaskPriority priority;
        if (request.getPriority() != null && !request.getPriority().isBlank()) {
            try {
                priority = TaskPriority.valueOf(request.getPriority().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                priority = (column == KanbanColumn.NOW) ? TaskPriority.HIGH : TaskPriority.MEDIUM;
            }
        } else {
            priority = switch (column) {
                case NOW -> TaskPriority.HIGH;
                case LATER -> TaskPriority.LOW;
                default -> TaskPriority.MEDIUM;
            };
        }

        // 3. Resolve Due Date (uses UserTimezoneResolver fallback chain)
        LocalDate today = userTimezoneResolver.today(currentUser.getId(), organization.getId());
        LocalDate dueDate = request.getDueDate();
        List<String> warnings = new ArrayList<>();
        if (dueDate == null) {
            final KanbanColumn dueDateCol = (column != null) ? column : KanbanColumn.NOW;
            dueDate = switch (dueDateCol) {
                case NOW -> today;
                case NEXT -> today.plusDays(1);
                default -> today.plusDays(7);
            };
        } else if (isPersonal(organization) && dueDate.isBefore(today)) {
            warnings.add("Due date is in the past");
        }

        // 4. Resolve Project (validating multi-tenant isolation & visibility)
        Project project = null;
        if (request.getProjectId() != null) {
            Optional<Project> projOpt = projectRepository.findById(request.getProjectId());
            if (projOpt.isEmpty() || !projOpt.get().getOrganization().getId().equals(organization.getId())) {
                throw new BadRequestException("Project not found in this organization");
            }
            project = projOpt.get();
            if (!accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
        } else if (request.getProjectTag() != null && !request.getProjectTag().trim().isBlank()
                && !"General".equalsIgnoreCase(request.getProjectTag().trim())) {
            String tagName = request.getProjectTag().trim();
            List<Project> existingProjects = projectRepository.findByOrganizationIdWithDetails(organization.getId());
            project = existingProjects.stream()
                    .filter(p -> p.getName().equalsIgnoreCase(tagName))
                    .findFirst()
                    .orElse(null);
            if (project != null && !accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
            if (project == null) {
                throw new BadRequestException("Project '" + tagName + "' not found. Create a project with a department and assigned team first.");
            }
        }

        // 5. Resolve Assignee (must be ACTIVE member of the organization; PERSONAL forces caller)
        requireProjectAllowsTaskExecution(project);
        User assignee = currentUser;
        if (!isPersonal(organization) && request.getAssigneeId() != null) {
            OrganizationMembership mem = membershipRepository
                    .findByOrganizationIdAndUserId(organization.getId(), request.getAssigneeId())
                    .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                    .orElseThrow(() -> new BadRequestException("Assignee is not an active member of this organization"));
            assignee = userRepository.findById(mem.getUser().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Assignee user not found"));
            if (!accessService.canAssignTask(ctx, project, assignee)) {
                throw new ForbiddenException("You do not have permission to assign tasks to this user");
            }
        }

        // 5b. Resolve initial TaskStatus if supplied
        TaskStatus initialStatus = TaskStatus.TODO;
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            String normStatus = request.getStatus().trim().toUpperCase(Locale.ROOT);
            initialStatus = switch (normStatus) {
                case "BACKLOG", "TODO", "TO_DO", "PENDING" -> TaskStatus.TODO;
                case "IN_PROGRESS", "ACTIVE", "INPROGRESS" -> TaskStatus.IN_PROGRESS;
                case "IN_REVIEW", "REVIEW" -> TaskStatus.IN_REVIEW;
                case "BLOCKED", "ON_HOLD", "HOLD" -> TaskStatus.BLOCKED;
                case "COMPLETED", "DONE" -> TaskStatus.COMPLETED;
                case "CANCELLED" -> TaskStatus.CANCELLED;
                default -> throw new BadRequestException("Unsupported initial task status: " + request.getStatus());
            };
        }
        String blockerReason = request.getBlockerReason() != null ? request.getBlockerReason().trim() : null;
        if (isPersonal(organization) && initialStatus == TaskStatus.BLOCKED && (blockerReason == null || blockerReason.isEmpty())) {
            throw new FieldValidationException("blockerReason", "A short reason is required when marking a task as Blocked");
        }

        // 6. Compute column order
        int nextOrder = taskRepository.findMaxColumnOrderByOrganizationIdAndKanbanColumn(organization.getId(), column)
                + 1;

        // 7. Persist Task
        Task task = Task.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .creator(currentUser)
                .assignee(assignee)
                .title(request.getTitle().trim())
                .description(request.getDescription() != null ? request.getDescription().trim() : null)
                .priority(priority)
                .status(initialStatus)
                .isBlocked(initialStatus == TaskStatus.BLOCKED)
                .blockerReason(initialStatus == TaskStatus.BLOCKED ? blockerReason : null)
                .progressPercent(initialStatus == TaskStatus.COMPLETED ? 100 : null)
                .completedAt(initialStatus == TaskStatus.COMPLETED ? Instant.now() : null)
                .sourceType(request.getSourceType() != null && !request.getSourceType().isBlank()
                        ? request.getSourceType().trim().toUpperCase(Locale.ROOT)
                        : "MANUAL")
                .sourceId(request.getSourceId())
                .kanbanColumn(column)
                .columnOrder(nextOrder)
                .dueDate(dueDate)
                .build();

        task = taskRepository.save(task);
        taskHistoryService.recordTaskCreated(task, currentUser);
        deadlineReminderService.syncTaskSchedule(task, null);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.TASK, task.getId(), false));
        if (task.getProject() != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(task.getProject().getId(), "Task created"));
        }

        // 8. Record Activity Event in PostgreSQL (associated with Project + mentions)
        String dot = (priority == TaskPriority.HIGH || priority == TaskPriority.URGENT) ? "amber"
                : (priority == TaskPriority.MEDIUM ? "orange" : "blue");
        String taskCode = "TASK-" + task.getId().toString().substring(0, 4).toUpperCase(Locale.ROOT);
        projectActivityRecorder.record(RecordRequest.builder()
                .organization(organization)
                .project(project)
                .actor(currentUser)
                .eventType(ActivityEventType.TASK_CREATED)
                .category("TASK")
                .categoryKey("tasks")
                .entityType("TASK")
                .entityId(task.getId())
                .targetCode(taskCode)
                .title("Created task")
                .description(task.getTitle())
                .actionText("created task")
                .targetTitle(task.getTitle())
                .subMeta(project != null ? project.getName() : "Workspace / General")
                .badgeType("TASK")
                .dotColor(dot)
                .actionType("task")
                .actionTargetId(task.getId().toString())
                .actionLabel("View task")
                .importantOverride(priority == TaskPriority.URGENT)
                .mentionedUserIds(assignee != null ? List.of(assignee.getId()) : List.of())
                .mentionScanText(task.getDescription())
                .build());

        List<UUID> recipientIds = assignee != null ? List.of(assignee.getId()) : Collections.emptyList();
        eventPublisher.publishEvent(new InboxNotificationEvent(
                UUID.randomUUID(),
                organization.getId(),
                recipientIds,
                currentUser != null ? currentUser.getId() : null,
                currentUser != null ? currentUser.getFullName() : "Workspace Member",
                "TASK_ASSIGNED",
                "TASKS",
                "UPDATES",
                "ASSIGNMENT",
                priority != null ? priority.name() : "NORMAL",
                "Task assigned: " + task.getTitle(),
                (project != null ? project.getName() + " · " : "") + "Assigned by " + (currentUser != null ? currentUser.getFullName() : "Team"),
                null,
                task.getDescription(),
                project != null ? project.getName() : "General Workspace",
                project != null ? project.getId() : null,
                "TASK",
                task.getId(),
                project != null ? project.getId() : task.getId(),
                null,
                null,
                task.getDueDate() != null ? task.getDueDate().toString() : null,
                "Open Task",
                "/pages/projects/projects.html",
                false,
                null,
                task.getDueDate() != null ? task.getDueDate().atTime(17, 0).atZone(java.time.ZoneOffset.UTC).toInstant() : null
        ));

        log.info("Successfully created task '{}' ({}) in org {}", task.getTitle(), task.getId(), organization.getId());
        PriorityTaskDto dto = toPriorityTaskDto(task, "01");
        if (!warnings.isEmpty()) {
            dto.setWarnings(warnings);
        }
        return dto;
    }

    @Transactional(readOnly = true)
    public TaskOptionsDto getTaskOptions() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();

        // 1. Projects filtered by project visibility
        List<Project> projects = projectRepository.findByOrganizationIdWithDetails(organization.getId()).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .toList();
        List<TaskOptionsDto.ProjectOptionDto> projectDtos = projects.stream()
                .map(p -> TaskOptionsDto.ProjectOptionDto.builder()
                        .id(p.getId())
                        .name(p.getName())
                        .description(p.getDescription())
                        .build())
                .toList();

        // 2. Active Organization Members within caller's hierarchy scope
        List<OrganizationMembership> memberships = membershipRepository
                .findByOrganizationIdAndStatusWithUser(organization.getId(), MembershipStatus.ACTIVE);
        List<TaskOptionsDto.AssigneeOptionDto> assigneeDtos = memberships.stream()
                .filter(m -> {
                    User u = m.getUser();
                    if (u == null) return false;
                    if (Objects.equals(u.getId(), ctx.user().getId())) return true;
                    return accessService.canViewUserInHierarchy(ctx, u);
                })
                .map(m -> {
                    User u = m.getUser();
                    String fullName = (u != null && u.getFullName() != null) ? u.getFullName() : "Member";
                    String[] parts = fullName.trim().split("\\s+");
                    String initials = parts.length > 1
                            ? ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase()
                            : (!fullName.isEmpty()
                                    ? fullName.substring(0, Math.min(2, fullName.length())).toUpperCase()
                                    : "TM");
                    return TaskOptionsDto.AssigneeOptionDto.builder()
                            .id(u != null ? u.getId() : m.getId())
                            .name(fullName)
                            .email(u != null ? u.getEmail() : "")
                            .role(m.getRole() != null ? m.getRole().name() : "MEMBER")
                            .initials(initials)
                            .build();
                })
                .toList();

        return TaskOptionsDto.builder()
                .projects(projectDtos)
                .assignees(assigneeDtos)
                .columns(List.of("NOW", "NEXT", "LATER"))
                .priorities(List.of("HIGH", "MEDIUM", "LOW", "URGENT"))
                .build();
    }

    @Transactional(readOnly = true)
    public List<PriorityTaskDto> getTasks(String column) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        List<Task> all = taskRepository.findByOrganizationId(ctx.organization().getId());
        int seq = 1;
        List<PriorityTaskDto> dtos = new ArrayList<>();
        for (Task t : all) {
            if (!accessService.canViewTask(ctx, t)) {
                continue;
            }
            if (column == null || column.isBlank()
                    || (t.getKanbanColumn() != null && t.getKanbanColumn().name().equalsIgnoreCase(column))) {
                dtos.add(toPriorityTaskDto(t, String.format("%02d", seq++)));
            }
        }
        return dtos;
    }

    @Transactional(readOnly = true)
    public PriorityTaskDto getTaskById(UUID taskId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        if (!task.getOrganization().getId().equals(ctx.organization().getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        if (!accessService.canViewTask(ctx, task)) {
            throw new ForbiddenException("You do not have access to this task");
        }
        return toPriorityTaskDto(task, "01");
    }

    public PriorityTaskDto toPriorityTaskDto(Task task, String indexNum) {
        String dot = "gray";
        String dueLabel = "Upcoming";
        LocalDate today = LocalDate.now(java.time.ZoneId.systemDefault());

        if (task.getDueDate() != null) {
            if (task.getDueDate().isBefore(today) && task.getStatus() != TaskStatus.COMPLETED) {
                dot = "red";
                dueLabel = "Overdue · " + task.getDueDate().format(DATE_FMT_EEE_DD_MMM);
            } else if (task.getDueDate().isEqual(today)) {
                dot = "red";
                dueLabel = "Today";
            } else if (task.getDueDate().isEqual(today.plusDays(1))) {
                dot = "orange";
                dueLabel = "Tomorrow";
            } else {
                dot = "blue";
                dueLabel = task.getDueDate().format(DATE_FMT_EEE_DD_MMM);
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
                .taskStatus(task.getStatus() != null ? task.getStatus().name() : null)
                .dueDateLabel(dueLabel)
                .dotColor(dot)
                .completed(task.getStatus() == TaskStatus.COMPLETED)
                .blockerReason(task.getBlockerReason())
                .build();
    }

    @Transactional
    private void requireProjectAllowsTaskExecution(Project project) {
        if (project == null || project.getStatus() == null || project.getStatus() == ProjectStatus.ACTIVE) {
            return;
        }
        String label = switch (project.getStatus()) {
            case ON_HOLD -> "On Hold";
            case COMPLETED -> "Complete";
            case CANCELLED -> "Cancelled";
            default -> project.getStatus().name();
        };
        throw new BadRequestException("Cannot create or modify tasks while project is " + label);
    }

    @Transactional
    public PriorityTaskDto updateTask(UUID taskId, UpdateTaskRequestDto req) {
        if (req == null) {
            throw new BadRequestException("Task update payload is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = requireAuthorizedTaskForEdit(ctx, taskId);
        requireProjectAllowsTaskExecution(task.getProject());

        boolean personal = isPersonal(task.getOrganization());
        List<String> warnings = new ArrayList<>();
        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            task.setTitle(req.getTitle().trim());
        }
        if (req.getDescription() != null) {
            task.setDescription(req.getDescription().trim());
        }
        if (req.getDueDate() != null) {
            task.setDueDate(req.getDueDate());
            if (personal && req.getDueDate().isBefore(userTimezoneResolver.today(ctx.user().getId(), ctx.organization().getId()))) {
                warnings.add("Due date is in the past");
            }
        }
        if (req.getColumnOrder() != null) {
            task.setColumnOrder(req.getColumnOrder());
        }
        if (req.getPriority() != null && !req.getPriority().isBlank()) {
            try {
                task.setPriority(TaskPriority.valueOf(req.getPriority().trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid task priority: " + req.getPriority());
            }
        }
        if (req.getColumn() != null && !req.getColumn().isBlank()) {
            try {
                task.setKanbanColumn(KanbanColumn.fromString(req.getColumn().trim()));
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid kanban column: " + req.getColumn());
            }
        }
        if (personal) {
            task.setAssignee(ctx.user());
        } else if (req.getAssigneeId() != null) {
            User assignee = userRepository.findById(req.getAssigneeId())
                    .orElseThrow(() -> new BadRequestException("Assignee user not found"));
            task.setAssignee(assignee);
        }
        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            String normStatus = req.getStatus().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
            TaskStatus nextStatus;
            try {
                nextStatus = TaskStatus.valueOf(normStatus);
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid task status: " + req.getStatus());
            }
            TaskStatus prevStatus = task.getStatus();
            String historyNote = null;
            if (personal) {
                if (!isValidPersonalTransition(prevStatus, nextStatus)) {
                    throw new BadRequestException("Invalid task status transition from " + prevStatus.name() + " to " + nextStatus.name());
                }
                if (nextStatus == TaskStatus.BLOCKED) {
                    String br = req.getBlockerReason() != null ? req.getBlockerReason().trim() : "";
                    if (br.isEmpty()) {
                        throw new FieldValidationException("blockerReason", "A short reason is required when entering Blocked status");
                    }
                    task.setBlockerReason(br);
                    task.setBlocked(true);
                    historyNote = br;
                } else {
                    task.setBlocked(false);
                    if (prevStatus == TaskStatus.BLOCKED) {
                        task.setBlockerReason(null);
                    }
                    if (prevStatus == TaskStatus.IN_REVIEW && nextStatus == TaskStatus.IN_PROGRESS
                            && req.getReason() != null && !req.getReason().isBlank()) {
                        historyNote = req.getReason().trim();
                    }
                }
                if (nextStatus == TaskStatus.COMPLETED) {
                    task.setProgressPercent(100);
                }
            }
            task.setStatus(nextStatus);
            if (nextStatus == TaskStatus.COMPLETED && prevStatus != TaskStatus.COMPLETED) {
                task.setCompletedAt(Instant.now());
            } else if (nextStatus != TaskStatus.COMPLETED) {
                task.setCompletedAt(null);
            }
            if (personal && prevStatus != nextStatus) {
                taskHistoryService.recordStatusTransition(task, prevStatus, nextStatus, ctx.user(), historyNote);
            }
        }

        task = taskRepository.save(task);
        if (task.getProject() != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(task.getProject().getId(), "Task updated"));
        }
        PriorityTaskDto dto = toPriorityTaskDto(task, "01");
        if (!warnings.isEmpty()) {
            dto.setWarnings(warnings);
        }
        return dto;
    }

    @Transactional
    public void deleteTask(UUID taskId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        if (!task.getOrganization().getId().equals(ctx.organization().getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        if (!accessService.canViewTask(ctx, task)) {
            throw new ForbiddenException("You do not have access to this task");
        }
        com.brick.security.PermissionScopeType scope = task.getProject() != null
                ? com.brick.security.PermissionScopeType.PROJECT : com.brick.security.PermissionScopeType.BUSINESS_UNIT;
        UUID scopeId = task.getProject() != null ? task.getProject().getId() : null;
        boolean isCreator = task.getCreator() != null && task.getCreator().getId().equals(ctx.user().getId());
        if (!isCreator && !accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_TASKS, OrganizationAccessService.ACTION_DELETE, scope, scopeId)) {
            throw new ForbiddenException("You do not have permission to delete this task");
        }
        List<TaskSubtask> subtasks = taskSubtaskRepository.findByTaskIdOrderBySeqNumAsc(task.getId());
        if (!subtasks.isEmpty()) {
            taskSubtaskRepository.deleteAll(subtasks);
        }
        UUID deletedTaskProjectId = task.getProject() != null ? task.getProject().getId() : null;
        taskRepository.delete(task);
        if (deletedTaskProjectId != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(deletedTaskProjectId, "Task deleted"));
        }
    }

    @Transactional(readOnly = true)
    public List<TaskSubtaskDto> listSubtasks(UUID taskId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = requireAuthorizedTaskForView(ctx, taskId);
        return taskSubtaskRepository.findByTaskIdOrderBySeqNumAsc(task.getId()).stream()
                .map(this::toSubtaskDto)
                .toList();
    }

    @Transactional
    public TaskSubtaskDto createSubtask(UUID taskId, TaskSubtaskRequestDto req) {
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Subtask title is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = requireAuthorizedTaskForEdit(ctx, taskId);
        requireProjectAllowsTaskExecution(task.getProject());
        int nextSeq = (int) taskSubtaskRepository.countByTaskId(task.getId()) + 1;
        TaskSubtask subtask = TaskSubtask.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .task(task)
                .title(req.getTitle().trim())
                .isCompleted(Boolean.TRUE.equals(req.getCompleted()))
                .seqNum(req.getSeqNum() != null ? req.getSeqNum() : nextSeq)
                .build();
        subtask = taskSubtaskRepository.save(subtask);
        TaskSubtaskDto dto = toSubtaskDto(subtask);
        if (isPersonal(task.getOrganization())
                && subtask.isCompleted()
                && task.getStatus() != TaskStatus.COMPLETED) {
            List<TaskSubtask> allSubs = taskSubtaskRepository.findByTaskIdOrderBySeqNumAsc(task.getId());
            if (!allSubs.isEmpty() && allSubs.stream().allMatch(TaskSubtask::isCompleted)) {
                dto.setPromptCompleteTask(true);
            }
        }
        return dto;
    }

    @Transactional
    public TaskSubtaskDto updateSubtask(UUID taskId, UUID subtaskId, TaskSubtaskRequestDto req) {
        if (req == null) {
            throw new BadRequestException("Subtask update payload is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = requireAuthorizedTaskForEdit(ctx, taskId);
        requireProjectAllowsTaskExecution(task.getProject());
        TaskSubtask subtask = taskSubtaskRepository.findById(subtaskId)
                .filter(s -> s.getTask().getId().equals(task.getId())
                        && s.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Subtask not found: " + subtaskId));
        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            subtask.setTitle(req.getTitle().trim());
        }
        if (req.getCompleted() != null) {
            subtask.setCompleted(req.getCompleted());
        }
        if (req.getSeqNum() != null) {
            subtask.setSeqNum(req.getSeqNum());
        }
        subtask = taskSubtaskRepository.save(subtask);
        TaskSubtaskDto dto = toSubtaskDto(subtask);
        if (isPersonal(task.getOrganization())
                && subtask.isCompleted()
                && task.getStatus() != TaskStatus.COMPLETED) {
            List<TaskSubtask> allSubs = taskSubtaskRepository.findByTaskIdOrderBySeqNumAsc(task.getId());
            if (!allSubs.isEmpty() && allSubs.stream().allMatch(TaskSubtask::isCompleted)) {
                dto.setPromptCompleteTask(true);
            }
        }
        return dto;
    }

    @Transactional
    public void deleteSubtask(UUID taskId, UUID subtaskId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Task task = requireAuthorizedTaskForEdit(ctx, taskId);
        requireProjectAllowsTaskExecution(task.getProject());
        TaskSubtask subtask = taskSubtaskRepository.findById(subtaskId)
                .filter(s -> s.getTask().getId().equals(task.getId())
                        && s.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Subtask not found: " + subtaskId));
        taskSubtaskRepository.delete(subtask);
    }

    private Task requireAuthorizedTaskForView(AccessContext ctx, UUID taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        if (!task.getOrganization().getId().equals(ctx.organization().getId())) {
            throw new BadRequestException("Task does not belong to the active organization");
        }
        if (!accessService.canViewTask(ctx, task)) {
            throw new ForbiddenException("You do not have access to this task");
        }
        return task;
    }

    private Task requireAuthorizedTaskForEdit(AccessContext ctx, UUID taskId) {
        Task task = requireAuthorizedTaskForView(ctx, taskId);
        boolean isAssignee = task.getAssignee() != null && task.getAssignee().getId().equals(ctx.user().getId());
        boolean isCreator = task.getCreator() != null && task.getCreator().getId().equals(ctx.user().getId());
        com.brick.security.PermissionScopeType scope = task.getProject() != null
                ? com.brick.security.PermissionScopeType.PROJECT : com.brick.security.PermissionScopeType.BUSINESS_UNIT;
        UUID scopeId = task.getProject() != null ? task.getProject().getId() : null;
        if (!isAssignee && !isCreator && !accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_TASKS, OrganizationAccessService.ACTION_EDIT, scope, scopeId)) {
            throw new ForbiddenException("You do not have permission to edit this task");
        }
        return task;
    }

    private TaskSubtaskDto toSubtaskDto(TaskSubtask s) {
        return TaskSubtaskDto.builder()
                .id(s.getId())
                .taskId(s.getTask().getId())
                .title(s.getTitle())
                .completed(s.isCompleted())
                .seqNum(s.getSeqNum())
                .build();
    }
}
