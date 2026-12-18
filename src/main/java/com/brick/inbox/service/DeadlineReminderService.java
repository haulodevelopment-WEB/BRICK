package com.brick.inbox.service;

import com.brick.employee.entity.Department;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.inbox.dto.DeadlinesOverviewDto;
import com.brick.inbox.dto.DeadlinesOverviewDto.Counts;
import com.brick.inbox.dto.DeadlinesOverviewDto.DeadlineEntryDto;
import com.brick.inbox.entity.DeadlineReminder;
import com.brick.inbox.entity.InboxPreference;
import com.brick.inbox.repository.DeadlineReminderRepository;
import com.brick.inbox.repository.InboxPreferenceRepository;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeadlineReminderService {

    private static final DateTimeFormatter DISPLAY_DATE_FMT = DateTimeFormatter.ofPattern("dd MMMM yyyy");

    private final DeadlineReminderRepository reminderRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final InboxPreferenceRepository inboxPreferenceRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final TaskRepository taskRepository;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final OrganizationAccessService accessService;
    private final InboxEventService inboxEventService;
    private final PlatformTransactionManager transactionManager;

    @Transactional
    public void syncProjectSchedule(Project projectRef, LocalDate previousDueDate) {
        if (projectRef == null || projectRef.getId() == null) return;
        Project project = projectRepository.findById(projectRef.getId()).orElse(projectRef);
        if (project.getOrganization() == null) return;
        UUID orgId = project.getOrganization().getId();

        if (project.getStatus() == ProjectStatus.COMPLETED
                || project.getStatus() == ProjectStatus.CANCELLED
                || project.getDueDate() == null) {
            cancelPendingReminders(orgId, "PROJECT", project.getId());
            return;
        }

        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);
        List<Integer> days = parseDaysCsv(ws != null ? ws.getProjectReminderDays() : "14,7,3,1,0", List.of(14, 7, 3, 1, 0));
        boolean overdueEnabled = ws == null || ws.isOverdueRemindersEnabled();
        String policy = ws != null ? ws.getDeadlineRecipientPolicy() : "ASSIGNED_ONLY";
        ZoneId zone = resolveOrgZone(ws);

        Collection<User> recipients = resolveProjectRecipients(project, policy);
        recalculate(
                project.getOrganization(), "PROJECT", project.getId(),
                project.getDueDate(), previousDueDate,
                days, overdueEnabled, zone, recipients
        );
    }

    @Transactional
    public void syncTaskSchedule(Task taskRef, LocalDate previousDueDate) {
        if (taskRef == null || taskRef.getId() == null) return;
        Task task = taskRepository.findById(taskRef.getId()).orElse(taskRef);
        if (task.getOrganization() == null) return;
        UUID orgId = task.getOrganization().getId();

        if (task.getStatus() == TaskStatus.COMPLETED
                || task.getStatus() == TaskStatus.CANCELLED
                || task.getDueDate() == null) {
            cancelPendingReminders(orgId, "TASK", task.getId());
            return;
        }

        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);
        List<Integer> days = parseDaysCsv(ws != null ? ws.getTaskReminderDays() : "3,1,0", List.of(3, 1, 0));
        boolean overdueEnabled = ws == null || ws.isOverdueRemindersEnabled();
        String policy = ws != null ? ws.getDeadlineRecipientPolicy() : "ASSIGNED_ONLY";
        ZoneId zone = resolveOrgZone(ws);

        Collection<User> recipients = resolveTaskRecipients(task, policy);
        recalculate(
                task.getOrganization(), "TASK", task.getId(),
                task.getDueDate(), previousDueDate,
                days, overdueEnabled, zone, recipients
        );
    }

    @Transactional
    public void syncMilestoneSchedule(ProjectMilestone milestoneRef, LocalDate previousDueDate) {
        if (milestoneRef == null || milestoneRef.getId() == null) return;
        ProjectMilestone milestone = milestoneRepository.findById(milestoneRef.getId()).orElse(milestoneRef);
        if (milestone.getOrganization() == null) return;
        UUID orgId = milestone.getOrganization().getId();

        if (milestone.getStatus() == MilestoneStatus.COMPLETED || milestone.getDueDate() == null) {
            cancelPendingReminders(orgId, "MILESTONE", milestone.getId());
            return;
        }

        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);
        List<Integer> days = parseDaysCsv(ws != null ? ws.getTaskReminderDays() : "3,1,0", List.of(3, 1, 0));
        boolean overdueEnabled = ws == null || ws.isOverdueRemindersEnabled();
        String policy = ws != null ? ws.getDeadlineRecipientPolicy() : "ASSIGNED_ONLY";
        ZoneId zone = resolveOrgZone(ws);

        Collection<User> recipients = milestone.getProject() != null
                ? resolveProjectRecipients(milestone.getProject(), policy)
                : Collections.emptyList();
        recalculate(
                milestone.getOrganization(), "MILESTONE", milestone.getId(),
                milestone.getDueDate(), previousDueDate,
                days, overdueEnabled, zone, recipients
        );
    }

    @Transactional
    public void cancelPendingReminders(UUID orgId, String entityType, UUID entityId) {
        if (orgId == null || entityType == null || entityId == null) return;
        List<DeadlineReminder> pending = reminderRepository
                .findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(orgId, entityType.toUpperCase(Locale.ROOT), entityId, "PENDING");
        if (pending.isEmpty()) return;
        for (DeadlineReminder r : pending) {
            r.setStatus("CANCELLED");
        }
        reminderRepository.saveAll(pending);
    }

    public int processDueReminders() {
        return processDueReminders(null);
    }

    public int processDueReminders(UUID orgId) {
        Instant now = Instant.now();
        List<DeadlineReminder> due = orgId != null
                ? reminderRepository.findDuePendingRemindersForOrg(orgId, now)
                : reminderRepository.findDuePendingReminders(now);
        if (due.isEmpty()) {
            return 0;
        }
        int dispatched = 0;
        for (DeadlineReminder candidate : due) {
            try {
                if (processSingleReminderIsolated(candidate.getId(), now)) {
                    dispatched++;
                }
            } catch (Exception ex) {
                log.warn("Skipped deadline reminder {} due to error: {}", candidate.getId(), ex.getMessage());
            }
        }
        return dispatched;
    }

    private boolean processSingleReminderIsolated(UUID reminderId, Instant now) {
        TransactionTemplate tpl = new TransactionTemplate(transactionManager);
        tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        InboxNotificationEvent eventToSend = tpl.execute(status -> {
            if (reminderRepository.claimPendingReminder(reminderId, now) == 0) {
                return null;
            }
            DeadlineReminder r = reminderRepository.findByIdWithOrgAndUser(reminderId).orElse(null);
            if (r == null) {
                return null;
            }
            Organization org = r.getOrganization();
            User recipient = r.getRecipientUser();
            if (org == null || recipient == null) {
                r.setStatus("CANCELLED");
                reminderRepository.save(r);
                return null;
            }
            Optional<OrganizationAccessService.AccessContext> ctxOpt = accessService.findContextForUser(org, recipient);
            if (ctxOpt.isEmpty()) {
                r.setStatus("CANCELLED");
                reminderRepository.save(r);
                return null;
            }
            InboxNotificationEvent evt = buildReminderEventIfActiveAndPermitted(r, org, recipient, ctxOpt.get(), now);
            if (evt == null) {
                r.setStatus("CANCELLED");
                reminderRepository.save(r);
                return null;
            }
            r.setStatus("SENT");
            r.setSentAt(now);
            reminderRepository.save(r);
            return evt;
        });

        if (eventToSend != null) {
            inboxEventService.onInboxNotificationEvent(eventToSend);
            return true;
        }
        return false;
    }

    @Transactional(readOnly = true)
    public DeadlinesOverviewDto getDeadlinesOverview(
            String entityTypeFilter,
            UUID departmentId,
            UUID teamId,
            UUID assigneeId,
            String priorityFilter,
            LocalDate startDate,
            LocalDate endDate,
            String statusGroupFilter) {

        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);
        ZoneId zone = resolveOrgZone(ws);
        LocalDate today = LocalDate.now(zone);

        Map<UUID, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findByOrganizationIdOrderBySortOrderAsc(orgId)) {
            deptNames.put(d.getId(), d.getName());
        }
        Map<UUID, String> teamNames = new HashMap<>();
        for (Team t : teamRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId)) {
            teamNames.put(t.getId(), t.getName());
        }

        Map<String, LocalDate> rescheduledFromMap = new HashMap<>();
        for (DeadlineReminder dr : reminderRepository.findRescheduledHistoryLatestFirst(orgId)) {
            if (dr.getRescheduledFromDate() != null) {
                String k = dr.getEntityType() + ":" + dr.getEntityId();
                rescheduledFromMap.putIfAbsent(k, dr.getRescheduledFromDate());
            }
        }

        List<DeadlineEntryDto> overdue = new ArrayList<>();
        List<DeadlineEntryDto> dueToday = new ArrayList<>();
        List<DeadlineEntryDto> upcoming7 = new ArrayList<>();
        List<DeadlineEntryDto> next30 = new ArrayList<>();
        List<DeadlineEntryDto> completed = new ArrayList<>();
        List<DeadlineEntryDto> rescheduled = new ArrayList<>();

        String normType = entityTypeFilter != null && !entityTypeFilter.isBlank()
                ? entityTypeFilter.trim().toUpperCase(Locale.ROOT) : "ALL";
        String normPrio = priorityFilter != null && !priorityFilter.isBlank()
                ? priorityFilter.trim().toUpperCase(Locale.ROOT) : "ALL";
        String normGroup = statusGroupFilter != null && !statusGroupFilter.isBlank()
                ? statusGroupFilter.trim().toUpperCase(Locale.ROOT) : "ALL";

        // 1. Projects
        if ("ALL".equals(normType) || "PROJECT".equals(normType) || "PROJECTS".equals(normType)) {
            for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
                if (!accessService.canViewProject(ctx, p)) continue;
                if (p.getStatus() == ProjectStatus.CANCELLED || p.getDueDate() == null) continue;
                if (departmentId != null && !Objects.equals(departmentId, p.getDepartmentId())) continue;
                if (teamId != null && !Objects.equals(teamId, p.getTeamId())) continue;
                if (assigneeId != null && (p.getOwner() == null || !Objects.equals(assigneeId, p.getOwner().getId()))) continue;
                if (!"ALL".equals(normPrio) && !normPrio.equalsIgnoreCase(p.getPriority())) continue;
                if (!inDateRange(p.getDueDate(), startDate, endDate)) continue;

                boolean isCompleted = p.getStatus() == ProjectStatus.COMPLETED;
                LocalDate prev = rescheduledFromMap.get("PROJECT:" + p.getId());
                long diff = ChronoUnit.DAYS.between(today, p.getDueDate());
                DeadlineEntryDto entry = DeadlineEntryDto.builder()
                        .entityType("PROJECT")
                        .entityId(p.getId())
                        .projectId(p.getId())
                        .projectName(p.getName())
                        .departmentId(p.getDepartmentId())
                        .departmentName(p.getDepartmentId() != null ? deptNames.get(p.getDepartmentId()) : null)
                        .teamId(p.getTeamId())
                        .teamName(p.getTeamId() != null ? teamNames.get(p.getTeamId()) : p.getTeamName())
                        .assigneeUserId(p.getOwner() != null ? p.getOwner().getId() : null)
                        .assigneeName(p.getOwner() != null ? p.getOwner().getFullName() : "Unassigned")
                        .title(p.getName())
                        .subtitle((p.getProjectCode() != null ? p.getProjectCode() + " · " : "") + "Project deadline")
                        .priority(p.getPriority() != null ? p.getPriority() : "MEDIUM")
                        .status(p.getStatus().name())
                        .startDate(p.getStartDate())
                        .dueDate(p.getDueDate())
                        .rescheduledFromDate(prev)
                        .completedAt(p.getCompletedAt())
                        .daysRemaining(diff)
                        .timeRemainingLabel(formatRemaining(diff, isCompleted))
                        .actionUrl("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId())
                        .secondaryUrl("/pages/tasks/tasks.html")
                        .build();
                routeToBuckets(entry, isCompleted, diff, prev, normGroup, overdue, dueToday, upcoming7, next30, completed, rescheduled);
            }
        }

        // 2. Tasks
        if ("ALL".equals(normType) || "TASK".equals(normType) || "TASKS".equals(normType)) {
            for (Task t : taskRepository.findByOrganizationId(orgId)) {
                Project proj = t.getProject();
                if (!accessService.canViewTask(ctx, t)) continue;
                if (t.getStatus() == TaskStatus.CANCELLED || t.getDueDate() == null) continue;
                if (departmentId != null && (proj == null || !Objects.equals(departmentId, proj.getDepartmentId()))) continue;
                if (teamId != null && (proj == null || !Objects.equals(teamId, proj.getTeamId()))) continue;
                if (assigneeId != null && (t.getAssignee() == null || !Objects.equals(assigneeId, t.getAssignee().getId()))) continue;
                if (!"ALL".equals(normPrio) && (t.getPriority() == null || !normPrio.equalsIgnoreCase(t.getPriority().name()))) continue;
                if (!inDateRange(t.getDueDate(), startDate, endDate)) continue;

                boolean isCompleted = t.getStatus() == TaskStatus.COMPLETED;
                LocalDate prev = rescheduledFromMap.get("TASK:" + t.getId());
                long diff = ChronoUnit.DAYS.between(today, t.getDueDate());
                DeadlineEntryDto entry = DeadlineEntryDto.builder()
                        .entityType("TASK")
                        .entityId(t.getId())
                        .projectId(proj != null ? proj.getId() : null)
                        .projectName(proj != null ? proj.getName() : "Workspace")
                        .departmentId(proj != null ? proj.getDepartmentId() : null)
                        .departmentName(proj != null && proj.getDepartmentId() != null ? deptNames.get(proj.getDepartmentId()) : null)
                        .teamId(proj != null ? proj.getTeamId() : null)
                        .teamName(proj != null && proj.getTeamId() != null ? teamNames.get(proj.getTeamId()) : null)
                        .assigneeUserId(t.getAssignee() != null ? t.getAssignee().getId() : null)
                        .assigneeName(t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned")
                        .title(t.getTitle())
                        .subtitle((proj != null ? proj.getName() + " · " : "") + "Task deadline")
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .status(t.getStatus().name())
                        .startDate(t.getStartDate())
                        .dueDate(t.getDueDate())
                        .rescheduledFromDate(prev)
                        .completedAt(t.getCompletedAt())
                        .daysRemaining(diff)
                        .timeRemainingLabel(formatRemaining(diff, isCompleted))
                        .actionUrl(proj != null ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + proj.getId() + "&tab=tasks" : "/pages/tasks/tasks.html")
                        .secondaryUrl("/pages/tasks/tasks.html")
                        .build();
                routeToBuckets(entry, isCompleted, diff, prev, normGroup, overdue, dueToday, upcoming7, next30, completed, rescheduled);
            }
        }

        // 3. Milestones
        if ("ALL".equals(normType) || "MILESTONE".equals(normType) || "MILESTONES".equals(normType)) {
            for (ProjectMilestone m : milestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId)) {
                Project proj = m.getProject();
                if (proj != null && !accessService.canViewProject(ctx, proj)) continue;
                if (m.getDueDate() == null) continue;
                if (departmentId != null && (proj == null || !Objects.equals(departmentId, proj.getDepartmentId()))) continue;
                if (teamId != null && (proj == null || !Objects.equals(teamId, proj.getTeamId()))) continue;
                if (assigneeId != null && (proj == null || proj.getOwner() == null || !Objects.equals(assigneeId, proj.getOwner().getId()))) continue;
                if (!"ALL".equals(normPrio) && (proj == null || !normPrio.equalsIgnoreCase(proj.getPriority()))) continue;
                if (!inDateRange(m.getDueDate(), startDate, endDate)) continue;

                boolean isCompleted = m.getStatus() == MilestoneStatus.COMPLETED;
                LocalDate prev = rescheduledFromMap.get("MILESTONE:" + m.getId());
                long diff = ChronoUnit.DAYS.between(today, m.getDueDate());
                DeadlineEntryDto entry = DeadlineEntryDto.builder()
                        .entityType("MILESTONE")
                        .entityId(m.getId())
                        .projectId(proj != null ? proj.getId() : null)
                        .projectName(proj != null ? proj.getName() : "Project")
                        .departmentId(proj != null ? proj.getDepartmentId() : null)
                        .departmentName(proj != null && proj.getDepartmentId() != null ? deptNames.get(proj.getDepartmentId()) : null)
                        .teamId(proj != null ? proj.getTeamId() : null)
                        .teamName(proj != null && proj.getTeamId() != null ? teamNames.get(proj.getTeamId()) : null)
                        .assigneeUserId(proj != null && proj.getOwner() != null ? proj.getOwner().getId() : null)
                        .assigneeName(proj != null && proj.getOwner() != null ? proj.getOwner().getFullName() : "Project Owner")
                        .title(m.getName())
                        .subtitle((proj != null ? proj.getName() + " · " : "") + "Milestone")
                        .priority(proj != null && proj.getPriority() != null ? proj.getPriority() : "HIGH")
                        .status(m.getStatus().name())
                        .dueDate(m.getDueDate())
                        .rescheduledFromDate(prev)
                        .completedAt(m.getCompletedAt())
                        .daysRemaining(diff)
                        .timeRemainingLabel(formatRemaining(diff, isCompleted))
                        .actionUrl(proj != null ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + proj.getId() : "/pages/projects/projects.html")
                        .secondaryUrl("/pages/inbox/inbox.html")
                        .build();
                routeToBuckets(entry, isCompleted, diff, prev, normGroup, overdue, dueToday, upcoming7, next30, completed, rescheduled);
            }
        }

        return DeadlinesOverviewDto.builder()
                .timezone(zone.getId())
                .currentDate(today)
                .counts(Counts.builder()
                        .overdue(overdue.size())
                        .dueToday(dueToday.size())
                        .upcoming7Days(upcoming7.size())
                        .next30Days(next30.size())
                        .completed(completed.size())
                        .rescheduled(rescheduled.size())
                        .build())
                .overdue(overdue)
                .dueToday(dueToday)
                .upcoming7Days(upcoming7)
                .next30Days(next30)
                .completed(completed)
                .rescheduled(rescheduled)
                .build();
    }

    private void recalculate(
            Organization org,
            String entityType,
            UUID entityId,
            LocalDate dueDate,
            LocalDate previousDueDate,
            List<Integer> intervals,
            boolean overdueEnabled,
            ZoneId zone,
            Collection<User> recipients) {

        UUID orgId = org.getId();
        List<DeadlineReminder> existingPending = reminderRepository
                .findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(orgId, entityType, entityId, "PENDING");
        for (DeadlineReminder old : existingPending) {
            old.setStatus("CANCELLED");
        }
        if (!existingPending.isEmpty()) {
            reminderRepository.saveAll(existingPending);
        }

        if (recipients.isEmpty() || dueDate == null) {
            return;
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(zone);
        LocalDate rescheduledFrom = (previousDueDate != null && !previousDueDate.equals(dueDate)) ? previousDueDate : null;

        List<DeadlineReminder> toSave = new ArrayList<>();
        for (User recipient : recipients) {
            if (recipient == null) continue;

            if (dueDate.isBefore(today)) {
                if (overdueEnabled) {
                    scheduleIfNew(toSave, org, entityType, entityId, recipient, "OVERDUE", dueDate, rescheduledFrom, now);
                }
                continue;
            }

            for (Integer daysBefore : intervals) {
                if (daysBefore == null || daysBefore < 0) continue;
                LocalDate triggerDate = dueDate.minusDays(daysBefore);
                if (triggerDate.isBefore(today)) {
                    continue;
                }
                String type = mapOffsetToReminderType(daysBefore);
                Instant morningTrigger = triggerDate.atTime(9, 0).atZone(zone).toInstant();
                Instant scheduledAt = (triggerDate.equals(today) && morningTrigger.isBefore(now)) ? now : morningTrigger;
                scheduleIfNew(toSave, org, entityType, entityId, recipient, type, dueDate, rescheduledFrom, scheduledAt);
            }

            if (overdueEnabled) {
                Instant overdueAt = dueDate.plusDays(1).atTime(9, 0).atZone(zone).toInstant();
                scheduleIfNew(toSave, org, entityType, entityId, recipient, "OVERDUE", dueDate, rescheduledFrom, overdueAt);
            }
        }
        if (!toSave.isEmpty()) {
            reminderRepository.saveAll(toSave);
        }
    }

    private void scheduleIfNew(
            List<DeadlineReminder> accumulator,
            Organization org,
            String entityType,
            UUID entityId,
            User recipient,
            String reminderType,
            LocalDate dueDateSnapshot,
            LocalDate rescheduledFrom,
            Instant scheduledAt) {
        Optional<DeadlineReminder> existingOpt = reminderRepository
                .findByOrganizationIdAndEntityTypeAndEntityIdAndRecipientUserIdAndReminderTypeAndDueDateSnapshot(
                        org.getId(), entityType, entityId, recipient.getId(), reminderType, dueDateSnapshot);
        if (existingOpt.isPresent()) {
            DeadlineReminder existing = existingOpt.get();
            if ("CANCELLED".equalsIgnoreCase(existing.getStatus())) {
                existing.setStatus("PENDING");
                existing.setScheduledAt(scheduledAt);
                existing.setRescheduledFromDate(rescheduledFrom);
                accumulator.add(existing);
            }
            return;
        }
        accumulator.add(DeadlineReminder.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .entityType(entityType)
                .entityId(entityId)
                .recipientUser(recipient)
                .reminderType(reminderType)
                .dueDateSnapshot(dueDateSnapshot)
                .rescheduledFromDate(rescheduledFrom)
                .scheduledAt(scheduledAt)
                .status("PENDING")
                .build());
    }

    private InboxNotificationEvent buildReminderEventIfActiveAndPermitted(
            DeadlineReminder r,
            Organization org,
            User recipient,
            OrganizationAccessService.AccessContext userCtx,
            Instant now) {

        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(org.getId()).orElse(null);
        ZoneId zone = resolveOrgZone(ws);
        LocalDate today = LocalDate.now(zone);
        Optional<InboxPreference> prefOpt = inboxPreferenceRepository.findByUserIdAndOrganizationId(recipient.getId(), org.getId());

        String type = r.getEntityType().toUpperCase(Locale.ROOT);
        if ("PROJECT".equals(type)) {
            Optional<Project> projOpt = projectRepository.findByOrganizationIdAndId(org.getId(), r.getEntityId());
            if (projOpt.isEmpty()) return null;
            Project p = projOpt.get();
            if (p.getStatus() == ProjectStatus.COMPLETED || p.getStatus() == ProjectStatus.CANCELLED || p.getDueDate() == null) {
                return null;
            }
            if (!accessService.canViewProject(userCtx, p)) {
                return null;
            }
            boolean isOwnerOnly = p.getOwner() != null && p.getOwner().getId().equals(recipient.getId());
            boolean isLeadOnly = p.getTeamLead() != null && p.getTeamLead().getId().equals(recipient.getId());
            if (prefOpt.isPresent()) {
                if (isOwnerOnly && !prefOpt.get().isNotifyOwnerDeadlines()) return null;
                if (isLeadOnly && !prefOpt.get().isNotifyLeadDeadlines()) return null;
            }
            return buildReminderPayload(
                    org, recipient, r, "DEADLINES",
                    "Project", p.getName(), p.getId(), p.getName(),
                    p.getDueDate(), today,
                    "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId(),
                    "View project"
            );
        }

        if ("TASK".equals(type)) {
            Optional<Task> taskOpt = taskRepository.findById(r.getEntityId())
                    .filter(t -> t.getOrganization().getId().equals(org.getId()));
            if (taskOpt.isEmpty()) return null;
            Task t = taskOpt.get();
            if (t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.CANCELLED || t.getDueDate() == null) {
                return null;
            }
            if (!accessService.canViewTask(userCtx, t)) {
                return null;
            }
            Project p = t.getProject();
            if (prefOpt.isPresent() && p != null) {
                boolean isOwner = p.getOwner() != null && p.getOwner().getId().equals(recipient.getId());
                boolean isLead = p.getTeamLead() != null && p.getTeamLead().getId().equals(recipient.getId());
                if (isOwner && !prefOpt.get().isNotifyOwnerDeadlines()) return null;
                if (isLead && !prefOpt.get().isNotifyLeadDeadlines()) return null;
            }
            return buildReminderPayload(
                    org, recipient, r, "DEADLINES",
                    "Task", t.getTitle(),
                    p != null ? p.getId() : null,
                    p != null ? p.getName() : "Workspace Tasks",
                    t.getDueDate(), today,
                    p != null ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId() + "&tab=tasks" : "/pages/tasks/tasks.html",
                    "Review task"
            );
        }

        if ("MILESTONE".equals(type)) {
            Optional<ProjectMilestone> mOpt = milestoneRepository.findById(r.getEntityId())
                    .filter(m -> m.getOrganization().getId().equals(org.getId()));
            if (mOpt.isEmpty()) return null;
            ProjectMilestone m = mOpt.get();
            if (m.getStatus() == MilestoneStatus.COMPLETED || m.getDueDate() == null) {
                return null;
            }
            Project p = m.getProject();
            if (p != null && (p.getStatus() == ProjectStatus.COMPLETED || p.getStatus() == ProjectStatus.CANCELLED || !accessService.canViewProject(userCtx, p))) {
                return null;
            }
            if (prefOpt.isPresent() && p != null) {
                boolean isOwner = p.getOwner() != null && p.getOwner().getId().equals(recipient.getId());
                boolean isLead = p.getTeamLead() != null && p.getTeamLead().getId().equals(recipient.getId());
                if (isOwner && !prefOpt.get().isNotifyOwnerDeadlines()) return null;
                if (isLead && !prefOpt.get().isNotifyLeadDeadlines()) return null;
            }
            return buildReminderPayload(
                    org, recipient, r, "MILESTONES",
                    "Milestone", m.getName(),
                    p != null ? p.getId() : null,
                    p != null ? p.getName() : "Project Milestone",
                    m.getDueDate(), today,
                    p != null ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + p.getId() : "/pages/inbox/deadlines/deadlines.html",
                    "View milestone"
            );
        }
        return null;
    }

    private InboxNotificationEvent buildReminderPayload(
            Organization org,
            User recipient,
            DeadlineReminder r,
            String structuredCategory,
            String kindLabel,
            String itemName,
            UUID projectId,
            String projectTitle,
            LocalDate dueDate,
            LocalDate today,
            String actionUrl,
            String actionLabel) {

        long remainingDays = ChronoUnit.DAYS.between(today, dueDate);
        String remType = r.getReminderType();
        String priority = switch (remType) {
            case "OVERDUE", "DUE_TODAY" -> "URGENT";
            case "1_DAY", "3_DAY" -> "HIGH";
            default -> "NORMAL";
        };
        String title = switch (remType) {
            case "OVERDUE" -> kindLabel + " is overdue: " + itemName;
            case "DUE_TODAY" -> kindLabel + " deadline is today: " + itemName;
            case "1_DAY" -> kindLabel + " deadline tomorrow: " + itemName;
            case "7_DAY" -> kindLabel + " deadline in 7 days: " + itemName;
            default -> kindLabel + " deadline approaching: " + itemName;
        };
        String remainingStr = formatRemaining(remainingDays, false);
        String dueFormatted = dueDate.format(DISPLAY_DATE_FMT);
        String subtitle = projectTitle + " · " + dueFormatted + " (" + remainingStr + ")";
        String desc = "The deadline for " + itemName + " is " + dueFormatted + " (" + remainingStr + "). Please review remaining work and progress.";

        return new InboxNotificationEvent(
                r.getId(),
                org.getId(),
                List.of(recipient.getId()),
                null,
                "Brick Reminder",
                r.getEntityType() + "_" + remType,
                structuredCategory,
                "UPDATES",
                "CALENDAR",
                priority,
                title,
                subtitle,
                null,
                desc,
                projectTitle,
                projectId,
                r.getEntityType(),
                r.getEntityId(),
                projectId != null ? projectId : r.getEntityId(),
                dueFormatted,
                null,
                dueFormatted,
                actionLabel,
                actionUrl,
                false,
                null,
                null
        );
    }

    private Collection<User> resolveProjectRecipients(Project p, String policy) {
        Map<UUID, User> users = new LinkedHashMap<>();
        addRecipient(users, p.getOwner());
        for (ProjectMember pm : projectMemberRepository.findByProjectIdWithUser(p.getId())) {
            addRecipient(users, pm.getUser());
        }
        if (!"ASSIGNED_ONLY".equalsIgnoreCase(policy)) {
            addRecipient(users, p.getTeamLead());
            addRecipient(users, p.getCreatedBy());
        }
        return users.values();
    }

    private Collection<User> resolveTaskRecipients(Task t, String policy) {
        Map<UUID, User> users = new LinkedHashMap<>();
        addRecipient(users, t.getAssignee());
        if (!"ASSIGNED_ONLY".equalsIgnoreCase(policy)) {
            addRecipient(users, t.getCreator());
            if (t.getProject() != null) {
                addRecipient(users, t.getProject().getOwner());
                addRecipient(users, t.getProject().getTeamLead());
            }
        }
        return users.values();
    }

    private void addRecipient(Map<UUID, User> users, User candidate) {
        if (candidate != null && candidate.getId() != null) {
            users.putIfAbsent(candidate.getId(), candidate);
        }
    }

    private void routeToBuckets(
            DeadlineEntryDto entry,
            boolean isCompleted,
            long diff,
            LocalDate rescheduledFrom,
            String statusGroupFilter,
            List<DeadlineEntryDto> overdue,
            List<DeadlineEntryDto> dueToday,
            List<DeadlineEntryDto> upcoming7,
            List<DeadlineEntryDto> next30,
            List<DeadlineEntryDto> completed,
            List<DeadlineEntryDto> rescheduled) {

        if (rescheduledFrom != null && !isCompleted) {
            DeadlineEntryDto copy = copyWithBucket(entry, "RESCHEDULED");
            rescheduled.add(copy);
        }

        if (isCompleted) {
            if ("ALL".equals(statusGroupFilter) || "COMPLETED".equals(statusGroupFilter)) {
                entry.setBucket("COMPLETED");
                completed.add(entry);
            }
            return;
        }
        if ("COMPLETED".equals(statusGroupFilter)) {
            return;
        }
        if (diff < 0) {
            if ("ALL".equals(statusGroupFilter) || "OVERDUE".equals(statusGroupFilter)) {
                entry.setBucket("OVERDUE");
                overdue.add(entry);
            }
        } else if (diff == 0) {
            if ("ALL".equals(statusGroupFilter) || "DUE_TODAY".equals(statusGroupFilter) || "UPCOMING".equals(statusGroupFilter)) {
                entry.setBucket("DUE_TODAY");
                dueToday.add(entry);
            }
        } else if (diff <= 7) {
            if ("ALL".equals(statusGroupFilter) || "UPCOMING".equals(statusGroupFilter)) {
                entry.setBucket("UPCOMING");
                upcoming7.add(entry);
            }
        } else if (diff <= 30) {
            if ("ALL".equals(statusGroupFilter) || "UPCOMING".equals(statusGroupFilter)) {
                entry.setBucket("NEXT_30_DAYS");
                next30.add(entry);
            }
        }
    }

    private DeadlineEntryDto copyWithBucket(DeadlineEntryDto e, String bucket) {
        return DeadlineEntryDto.builder()
                .entityType(e.getEntityType())
                .entityId(e.getEntityId())
                .projectId(e.getProjectId())
                .projectName(e.getProjectName())
                .departmentId(e.getDepartmentId())
                .departmentName(e.getDepartmentName())
                .teamId(e.getTeamId())
                .teamName(e.getTeamName())
                .assigneeUserId(e.getAssigneeUserId())
                .assigneeName(e.getAssigneeName())
                .title(e.getTitle())
                .subtitle(e.getSubtitle())
                .priority(e.getPriority())
                .status(e.getStatus())
                .startDate(e.getStartDate())
                .dueDate(e.getDueDate())
                .rescheduledFromDate(e.getRescheduledFromDate())
                .completedAt(e.getCompletedAt())
                .daysRemaining(e.getDaysRemaining())
                .timeRemainingLabel(e.getTimeRemainingLabel())
                .bucket(bucket)
                .actionUrl(e.getActionUrl())
                .secondaryUrl(e.getSecondaryUrl())
                .build();
    }

    private boolean inDateRange(LocalDate date, LocalDate start, LocalDate end) {
        if (start != null && date.isBefore(start)) return false;
        return end == null || !date.isAfter(end);
    }

    private String formatRemaining(long diff, boolean isCompleted) {
        if (isCompleted) return "Completed";
        if (diff < -1) return Math.abs(diff) + " days overdue";
        if (diff == -1) return "1 day overdue";
        if (diff == 0) return "Due today";
        if (diff == 1) return "1 day remaining";
        return diff + " days remaining";
    }

    private ZoneId resolveOrgZone(WorkspaceSetting ws) {
        if (ws != null && ws.getTimezone() != null && !ws.getTimezone().isBlank()) {
            String token = ws.getTimezone().trim().split("\\s+")[0];
            try {
                return ZoneId.of(token);
            } catch (Exception ignored) {}
        }
        return ZoneOffset.UTC;
    }

    private List<Integer> parseDaysCsv(String csv, List<Integer> fallback) {
        if (csv == null || csv.isBlank()) return fallback;
        List<Integer> list = new ArrayList<>();
        for (String p : csv.split(",")) {
            try {
                int v = Integer.parseInt(p.trim());
                if (v >= 0 && v <= 90) list.add(v);
            } catch (NumberFormatException ignored) {}
        }
        return list.isEmpty() ? fallback : list;
    }

    private String mapOffsetToReminderType(int days) {
        return switch (days) {
            case 14 -> "14_DAY";
            case 7 -> "7_DAY";
            case 3 -> "3_DAY";
            case 1 -> "1_DAY";
            case 0 -> "DUE_TODAY";
            default -> days + "_DAY";
        };
    }
}
