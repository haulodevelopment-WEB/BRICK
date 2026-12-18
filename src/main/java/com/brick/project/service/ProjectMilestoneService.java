package com.brick.project.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.organization.entity.Organization;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.dto.CreateMilestoneRequestDto;
import com.brick.project.dto.ProjectMilestoneDto;
import com.brick.project.dto.UpdateMilestoneRequestDto;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectMilestoneService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy");
    private static final String BADGE_DOCUMENT = "DOCUMENT";
    private static final String STATUS_UPCOMING = "UPCOMING";

    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final DeadlineReminderService deadlineReminderService;
    private final OrganizationAccessService accessService;
    private final ProjectActivityRecorder projectActivityRecorder;

    @Transactional(readOnly = true)
    public List<ProjectMilestoneDto> getProjectMilestones(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        Project project = resolveProject(ctx, projectId);

        List<ProjectMilestone> milestones = projectMilestoneRepository
                .findByOrganizationIdAndProjectIdOrderBySeqNumAsc(organization.getId(), project.getId());
        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());

        return milestones.stream()
                .map(m -> toDto(m, tasks))
                .toList();
    }

    @Transactional
    public ProjectMilestoneDto createMilestone(UUID projectId, CreateMilestoneRequestDto req) {
        validateCreateMilestoneRequest(req);

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        Project project = resolveProject(ctx, projectId);
        requireProjectWriteAccess(ctx, project, OrganizationAccessService.ACTION_CREATE);

        int seqNum = determineSeqNum(organization.getId(), project.getId(), req.getSeqNum());
        MilestoneStatus status = parseMilestoneStatus(req.getStatus(), MilestoneStatus.UPCOMING);
        LocalDate due = parseDueDate(req.getDueDate());
        String code = String.format("%02d", seqNum);

        String statusLabel = req.getStatusLabel() != null && !req.getStatusLabel().isBlank()
                ? req.getStatusLabel().trim()
                : resolveDefaultStatusLabel(status);

        ProjectMilestone milestone = ProjectMilestone.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .project(project)
                .seqNum(seqNum)
                .code(code)
                .name(req.getName().trim())
                .description(req.getDescription() != null ? req.getDescription().trim() : "")
                .status(status)
                .statusLabel(statusLabel)
                .dueDate(due)
                .completedAt(status == MilestoneStatus.COMPLETED ? Instant.now() : null)
                .build();

        milestone = projectMilestoneRepository.save(milestone);
        deadlineReminderService.syncMilestoneSchedule(milestone, null);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.MILESTONE, milestone.getId(), false));
        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Milestone created"));

        // Record Activity Event
        recordActivity(organization, currentUser, project, "added milestone", milestone.getName(), BADGE_DOCUMENT, "green");

        if (project.getOwner() != null) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), organization.getId(), List.of(project.getOwner().getId()),
                    currentUser != null ? currentUser.getId() : null,
                    currentUser != null ? currentUser.getFullName() : "Project Member",
                    "MILESTONE_CREATED", "MILESTONES", "UPDATES", "UPDATE", "NORMAL",
                    "New milestone added: " + milestone.getName(),
                    project.getName() + (due != null ? " · Due " + due : ""),
                    null, milestone.getDescription(), project.getName(), project.getId(),
                    "MILESTONE", milestone.getId(), project.getId(), null, null,
                    due != null ? due.toString() : null,
                    "Open Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false, null, null
            ));
        }

        return toDto(milestone, Collections.emptyList());
    }

    private void validateCreateMilestoneRequest(CreateMilestoneRequestDto req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Milestone name is required");
        }
    }

    private int determineSeqNum(UUID orgId, UUID projectId, Integer requestedSeqNum) {
        if (requestedSeqNum != null && requestedSeqNum > 0) {
            return requestedSeqNum;
        }
        List<ProjectMilestone> existing = projectMilestoneRepository
                .findByOrganizationIdAndProjectIdOrderBySeqNumAsc(orgId, projectId);
        if (!existing.isEmpty()) {
            return existing.get(existing.size() - 1).getSeqNum() + 1;
        }
        return 1;
    }

    private MilestoneStatus parseMilestoneStatus(String rawStatus, MilestoneStatus fallback) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return fallback;
        }
        try {
            return MilestoneStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unsupported milestone status: " + rawStatus);
        }
    }

    private LocalDate parseDueDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException("Invalid due date format (expected YYYY-MM-DD): " + rawDate);
        }
    }

    private String resolveDefaultStatusLabel(MilestoneStatus status) {
        if (status == null) {
            return "Upcoming";
        }
        return switch (status) {
            case CURRENT -> "In Progress";
            case COMPLETED -> "Completed";
            case DELAYED -> "Delayed";
            case UPCOMING -> "Upcoming";
        };
    }

    @Transactional
    public ProjectMilestoneDto updateMilestone(UUID projectId, UUID milestoneId, UpdateMilestoneRequestDto req) {
        if (milestoneId == null) {
            throw new BadRequestException("Milestone ID is required");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        Project project = resolveProject(ctx, projectId);
        requireProjectWriteAccess(ctx, project, OrganizationAccessService.ACTION_EDIT);

        ProjectMilestone milestone = projectMilestoneRepository.findById(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));

        if (!milestone.getOrganization().getId().equals(organization.getId())
                || !milestone.getProject().getId().equals(project.getId())) {
            throw new BadRequestException("Milestone does not belong to this project or organization");
        }

        LocalDate previousDue = milestone.getDueDate();
        MilestoneStatus previousStatus = milestone.getStatus();
        applyMilestoneUpdates(milestone, req);

        milestone = projectMilestoneRepository.save(milestone);
        deadlineReminderService.syncMilestoneSchedule(milestone, previousDue);
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.MILESTONE, milestone.getId(), false));
        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Milestone updated"));

        if (milestone.getStatus() == MilestoneStatus.COMPLETED && previousStatus != MilestoneStatus.COMPLETED && project.getOwner() != null) {
            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(), organization.getId(), List.of(project.getOwner().getId()),
                    currentUser != null ? currentUser.getId() : null,
                    currentUser != null ? currentUser.getFullName() : "Project Member",
                    "MILESTONE_COMPLETED", "MILESTONES", "UPDATES", "UPDATE", "NORMAL",
                    "Milestone completed: " + milestone.getName(),
                    project.getName(), null, "Milestone marked completed.", project.getName(), project.getId(),
                    "MILESTONE", milestone.getId(), project.getId(), null, null, null,
                    "View Project", "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId(),
                    false, null, null
            ));
        }

        // Record Activity Event
        if (milestone.getStatus() == MilestoneStatus.COMPLETED && previousStatus != MilestoneStatus.COMPLETED) {
            projectActivityRecorder.record(RecordRequest.builder()
                    .organization(organization)
                    .project(project)
                    .actor(currentUser)
                    .eventType(ActivityEventType.MILESTONE_COMPLETED)
                    .category("MILESTONE")
                    .categoryKey("milestones")
                    .entityType("MILESTONE")
                    .entityId(milestone.getId())
                    .targetCode("MS-" + String.format("%02d", milestone.getSeqNum()))
                    .title("Milestone completed")
                    .description("Completed milestone \"" + milestone.getName() + "\".")
                    .actionText("completed milestone")
                    .targetTitle(milestone.getName())
                    .subMeta(project.getName() + " / Milestones")
                    .badgeType("MILESTONE")
                    .dotColor("lime")
                    .statusFrom(previousStatus != null ? previousStatus.name() : "UPCOMING")
                    .statusTo(MilestoneStatus.COMPLETED.name())
                    .oldValue(Map.of("Milestone Status", previousStatus != null ? previousStatus.name() : "UPCOMING"))
                    .newValue(Map.of("Milestone Status", MilestoneStatus.COMPLETED.name()))
                    .importantOverride(true)
                    .actionType("milestone")
                    .actionTargetId(milestone.getId().toString())
                    .actionLabel("View milestone")
                    .build());
        } else if (milestone.getStatus() == MilestoneStatus.DELAYED && previousStatus != MilestoneStatus.DELAYED) {
            projectActivityRecorder.record(RecordRequest.builder()
                    .organization(organization)
                    .project(project)
                    .actor(currentUser)
                    .eventType(ActivityEventType.MILESTONE_DELAYED)
                    .category("MILESTONE")
                    .categoryKey("milestones")
                    .entityType("MILESTONE")
                    .entityId(milestone.getId())
                    .targetCode("MS-" + String.format("%02d", milestone.getSeqNum()))
                    .title("Milestone delayed")
                    .description("Marked milestone \"" + milestone.getName() + "\" as delayed.")
                    .actionText("marked milestone delayed")
                    .targetTitle(milestone.getName())
                    .subMeta(project.getName() + " / Milestones")
                    .badgeType("MILESTONE")
                    .dotColor("amber")
                    .statusFrom(previousStatus != null ? previousStatus.name() : "UPCOMING")
                    .statusTo(MilestoneStatus.DELAYED.name())
                    .importantOverride(true)
                    .actionType("milestone")
                    .actionTargetId(milestone.getId().toString())
                    .actionLabel("View milestone")
                    .build());
        } else {
            recordActivity(organization, currentUser, project, "updated milestone", milestone.getName(), "MILESTONE", "blue");
        }

        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
        return toDto(milestone, tasks);
    }

    private void applyMilestoneUpdates(ProjectMilestone milestone, UpdateMilestoneRequestDto req) {
        if (req.getName() != null && !req.getName().isBlank()) {
            milestone.setName(req.getName().trim());
        }

        if (req.getSeqNum() != null && req.getSeqNum() > 0) {
            milestone.setSeqNum(req.getSeqNum());
            milestone.setCode(String.format("%02d", req.getSeqNum()));
        }

        MilestoneStatus previousStatus = milestone.getStatus();
        boolean statusChanged = false;
        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            MilestoneStatus newStatus = parseMilestoneStatus(req.getStatus(), null);
            if (newStatus != null) {
                statusChanged = newStatus != previousStatus;
                if (newStatus == MilestoneStatus.COMPLETED && milestone.getStatus() != MilestoneStatus.COMPLETED) {
                    milestone.setCompletedAt(Instant.now());
                } else if (newStatus != MilestoneStatus.COMPLETED) {
                    milestone.setCompletedAt(null);
                }
                milestone.setStatus(newStatus);
            }
        }

        if (req.getStatusLabel() != null && !req.getStatusLabel().isBlank()) {
            milestone.setStatusLabel(req.getStatusLabel().trim());
        } else if (statusChanged && milestone.getStatus() != null) {
            milestone.setStatusLabel(resolveDefaultStatusLabel(milestone.getStatus()));
        }

        if (req.getDueDate() != null) {
            milestone.setDueDate(parseDueDate(req.getDueDate()));
        }

        if (req.getDescription() != null) {
            milestone.setDescription(req.getDescription().trim());
        }
    }

    @Transactional
    public void deleteMilestone(UUID projectId, UUID milestoneId) {
        if (milestoneId == null) {
            throw new BadRequestException("Milestone ID is required");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        Project project = resolveProject(ctx, projectId);
        requireProjectWriteAccess(ctx, project, OrganizationAccessService.ACTION_DELETE);

        ProjectMilestone milestone = projectMilestoneRepository.findById(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));

        if (!milestone.getOrganization().getId().equals(organization.getId())
                || !milestone.getProject().getId().equals(project.getId())) {
            throw new BadRequestException("Milestone does not belong to this project or organization");
        }

        String milestoneName = milestone.getName();

        // Disassociate any tasks linked to this milestone
        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
        for (Task t : tasks) {
            if (t.getMilestone() != null && t.getMilestone().getId().equals(milestoneId)) {
                t.setMilestone(null);
                taskRepository.save(t);
            }
        }

        deadlineReminderService.cancelPendingReminders(organization.getId(), "MILESTONE", milestone.getId());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(organization.getId(), SyncEntityType.MILESTONE, milestone.getId(), true));
        projectMilestoneRepository.delete(milestone);
        eventPublisher.publishEvent(new ProjectHealthRecalcEvent(project.getId(), "Milestone deleted"));

        // Record Activity Event
        recordActivity(organization, currentUser, project, "removed milestone", milestoneName, BADGE_DOCUMENT, "red");
    }

    @Transactional
    public List<ProjectMilestoneDto> initializeLifecycleTemplate(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        User currentUser = ctx.user();
        Project project = resolveProject(ctx, projectId);
        requireProjectWriteAccess(ctx, project, OrganizationAccessService.ACTION_CREATE);

        List<ProjectMilestone> existing = projectMilestoneRepository
                .findByOrganizationIdAndProjectIdOrderBySeqNumAsc(organization.getId(), project.getId());
        if (!existing.isEmpty()) {
            List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
            return existing.stream().map(m -> toDto(m, tasks)).toList();
        }

        // Standard 9-Stage Canonical Editorial Lifecycle (starts at Stage 1: Discovery)
        List<String[]> templateStages = List.of(
                new String[]{"Discovery", "Initial scoping and requirements discovery", "CURRENT"},
                new String[]{"Design", "Design system, wireframes, and high-fidelity mockups", STATUS_UPCOMING},
                new String[]{"Development", "Full-stack feature engineering and implementation", STATUS_UPCOMING},
                new String[]{"Testing", "Quality assurance, unit testing, and cross-browser audits", STATUS_UPCOMING},
                new String[]{"Content", "Copywriting, asset curation, and SEO metadata", STATUS_UPCOMING},
                new String[]{"Review", "Stakeholder review and feedback incorporation", STATUS_UPCOMING},
                new String[]{"Launch Prep", "Staging verification, rollback plans, and checklist", STATUS_UPCOMING},
                new String[]{"Go Live", "Production deployment and public launch", STATUS_UPCOMING},
                new String[]{"Post Launch", "Post-deployment monitoring and metrics validation", STATUS_UPCOMING}
        );

        List<ProjectMilestone> savedMilestones = new ArrayList<>();
        LocalDate baseDue = project.getStartDate() != null ? project.getStartDate() : LocalDate.now(ZoneId.systemDefault());

        int seq = 1;
        for (String[] stage : templateStages) {
            String name = stage[0];
            String desc = stage[1];
            MilestoneStatus st = MilestoneStatus.valueOf(stage[2]);
            String stLabel = resolveDefaultStatusLabel(st);

            ProjectMilestone m = ProjectMilestone.builder()
                    .id(UUID.randomUUID())
                    .organization(organization)
                    .project(project)
                    .seqNum(seq)
                    .code(String.format("%02d", seq))
                    .name(name)
                    .description(desc)
                    .status(st)
                    .statusLabel(stLabel)
                    .dueDate(baseDue.plusDays(seq * 7L))
                    .completedAt(st == MilestoneStatus.COMPLETED ? Instant.now() : null)
                    .build();
            seq++;
            savedMilestones.add(projectMilestoneRepository.save(m));
        }

        recordActivity(organization, currentUser, project, "initialized 9-stage lifecycle for", project.getName(), BADGE_DOCUMENT, "green");

        return savedMilestones.stream()
                .map(m -> toDto(m, Collections.emptyList()))
                .toList();
    }

    private ProjectMilestoneDto toDto(ProjectMilestone m, List<Task> tasks) {
        long count = tasks.stream()
                .filter(t -> t.getMilestone() != null && t.getMilestone().getId().equals(m.getId())
                        && t.getStatus() != TaskStatus.CANCELLED)
                .count();

        String dueFmt = m.getDueDate() != null ? m.getDueDate().format(DATE_FMT) : "No due date";

        return ProjectMilestoneDto.builder()
                .id(m.getId())
                .seqNum(m.getSeqNum())
                .code(m.getCode())
                .name(m.getName())
                .description(m.getDescription() != null ? m.getDescription() : "")
                .status(m.getStatus() != null ? m.getStatus().name() : STATUS_UPCOMING)
                .statusLabel(m.getStatusLabel() != null ? m.getStatusLabel() : "")
                .dueDate(m.getDueDate())
                .dueDateFormatted(dueFmt)
                .completedAt(m.getCompletedAt())
                .tasksCount(count)
                .build();
    }

    private void recordActivity(Organization org, User user, Project proj, String action, String target, String badge, String dot) {
        try {
            ActivityEventType type = action != null && action.contains("added")
                    ? ActivityEventType.MILESTONE_CREATED
                    : ActivityEventType.MILESTONE_UPDATED;
            projectActivityRecorder.record(RecordRequest.builder()
                    .organization(org)
                    .project(proj)
                    .actor(user)
                    .eventType(type)
                    .category("MILESTONE")
                    .categoryKey("milestones")
                    .entityType("MILESTONE")
                    .entityId(proj.getId())
                    .title(action + " " + target)
                    .description(action + " " + target)
                    .actionText(action)
                    .targetTitle(target)
                    .subMeta(proj.getName() + " / Milestones")
                    .badgeType(badge)
                    .dotColor(dot)
                    .importantOverride(false)
                    .actionType("milestone")
                    .actionTargetId(proj.getId().toString())
                    .actionLabel("View milestone")
                    .build());
        } catch (Exception e) {
            log.warn("Could not log activity event for milestone mutation: {}", e.getMessage());
        }
    }

    private Project resolveProject(AccessContext ctx, UUID projectId) {
        if (projectId == null) {
            throw new BadRequestException("Project ID is required");
        }
        Project project = projectRepository.findByOrganizationIdAndId(ctx.organization().getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found in this organization: " + projectId));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }
        return project;
    }

    private void requireProjectWriteAccess(AccessContext ctx, Project project, String action) {
        if (!accessService.canEditProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to modify milestones in this project");
        }
    }
}
