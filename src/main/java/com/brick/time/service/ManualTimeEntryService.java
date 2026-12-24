package com.brick.time.service;

import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.entity.Project;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.time.dto.TimeEntryDtos.*;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Owner-scoped manual time log service.
 * Intentionally does NOT gate on account_type so time entries stay accessible
 * and strictly owner-private after converting a PERSONAL workspace to an ORGANIZATION.
 */
@Service
@RequiredArgsConstructor
public class ManualTimeEntryService {

    public static final int MAX_MINUTES_PER_DAY = 1440;
    public static final int MAX_NOTE_LENGTH = 500;
    public static final String NO_PROJECT_LABEL = "No project";

    private final TimeEntryRepository timeEntryRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final OrganizationAccessService accessService;
    private final UserTimezoneResolver timezoneResolver;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public TimeLogSummaryResponse getSummary(String view, LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        LocalDate today = timezoneResolver.today(userId, orgId);
        LocalDate anchor = date != null ? date : today;
        String resolvedView = "week".equalsIgnoreCase(view) ? "week" : "day";

        LocalDate startDate;
        LocalDate endDate;
        if ("week".equals(resolvedView)) {
            startDate = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            endDate = startDate.plusDays(6);
        } else {
            startDate = anchor;
            endDate = anchor;
        }

        List<TimeEntry> rows = timeEntryRepository.findByUserInDateRange(orgId, userId, startDate, endDate);
        rows.sort(Comparator.comparing(TimeEntry::getEntryDate).reversed()
                .thenComparing(TimeEntry::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TimeEntry::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())));

        Map<LocalDate, Integer> totalsByDay = new LinkedHashMap<>();
        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            totalsByDay.put(d, 0);
        }

        int grandTotal = 0;
        Map<String, ProjectTimeGroupBuilder> groupBuilders = new LinkedHashMap<>();
        List<TimeEntryResponse> flatEntries = new ArrayList<>(rows.size());

        for (TimeEntry te : rows) {
            int mins = te.getDurationMinutes() != null ? te.getDurationMinutes() : 0;
            grandTotal += mins;
            totalsByDay.merge(te.getEntryDate(), mins, Integer::sum);

            TimeEntryResponse dto = toResponse(te);
            flatEntries.add(dto);

            UUID pId = dto.getProjectId();
            String key = pId != null ? pId.toString() : "__NONE__";
            String label = dto.getProjectName() != null ? dto.getProjectName() : NO_PROJECT_LABEL;
            groupBuilders.computeIfAbsent(key, k -> new ProjectTimeGroupBuilder(pId, label)).add(dto);
        }

        List<ProjectTimeGroup> groups = groupBuilders.values().stream()
                .sorted(Comparator.comparing((ProjectTimeGroupBuilder g) -> g.projectId == null)
                        .thenComparing(g -> g.projectName.toLowerCase(Locale.ROOT)))
                .map(ProjectTimeGroupBuilder::build)
                .toList();

        List<DailyTimeTotal> dailyTotals = totalsByDay.entrySet().stream()
                .map(e -> DailyTimeTotal.builder().date(e.getKey()).totalMinutes(e.getValue()).build())
                .toList();

        return TimeLogSummaryResponse.builder()
                .view(resolvedView)
                .startDate(startDate)
                .endDate(endDate)
                .today(today)
                .totalMinutes(grandTotal)
                .dailyTotals(dailyTotals)
                .groups(groups)
                .entries(flatEntries)
                .personal("PERSONAL".equalsIgnoreCase(ctx.organization().getAccountType()))
                .build();
    }

    @Transactional(readOnly = true)
    public int getTotalMinutesForDate(UUID orgId, UUID userId, LocalDate date) {
        return timeEntryRepository.findByOrgAndUserAndDate(orgId, userId, date).stream()
                .mapToInt(te -> te.getDurationMinutes() != null ? te.getDurationMinutes() : 0)
                .sum();
    }

    @Transactional
    public TimeEntryResponse create(SaveTimeEntryRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        // Serialize overlap & 24h daily cap checks per user
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ValidatedEntry validated = validateAndResolve(ctx, req, null);
        boolean isPersonal = "PERSONAL".equalsIgnoreCase(ctx.organization().getAccountType());

        TimeEntry entry = TimeEntry.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .project(validated.project)
                .task(validated.task)
                .activityCategory(validated.task != null ? "TASK" : (validated.project != null ? "PROJECT" : "OTHER"))
                .entryDate(validated.entryDate)
                .durationMinutes(validated.durationMinutes)
                .startTime(validated.startTime)
                .endTime(validated.endTime)
                .billable(!isPersonal)
                .approvalStatus(isPersonal ? "APPROVED" : (accessService.canManageOrganizationAdmin(ctx) ? "APPROVED" : "PENDING"))
                .description(validated.note)
                .build();
        entry = timeEntryRepository.saveAndFlush(entry);

        if (validated.project != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(validated.project.getId(), "Time entry logged"));
        }
        return toResponse(entry);
    }

    @Transactional
    public TimeEntryResponse update(UUID id, SaveTimeEntryRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        // Serialize overlap & 24h daily cap checks per user
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        TimeEntry existing = timeEntryRepository.findByIdAndOrgAndUser(id, orgId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Time entry not found: " + id));
        UUID oldProjectId = existing.getProject() != null ? existing.getProject().getId() : null;

        SaveTimeEntryRequest merged = SaveTimeEntryRequest.builder()
                .entryDate(req != null && req.getEntryDate() != null ? req.getEntryDate() : existing.getEntryDate())
                .durationMinutes(req != null && req.getDurationMinutes() != null ? req.getDurationMinutes() : existing.getDurationMinutes())
                .startTime(req != null ? req.getStartTime() : existing.getStartTime())
                .endTime(req != null ? req.getEndTime() : existing.getEndTime())
                .projectId(req != null && Boolean.TRUE.equals(req.getClearProject()) ? null
                        : (req != null && req.getProjectId() != null ? req.getProjectId() : oldProjectId))
                .clearProject(req != null ? req.getClearProject() : null)
                .taskId(req != null && Boolean.TRUE.equals(req.getClearTask()) ? null
                        : (req != null && req.getTaskId() != null ? req.getTaskId()
                        : (existing.getTask() != null ? existing.getTask().getId() : null)))
                .clearTask(req != null ? req.getClearTask() : null)
                .note(req != null && req.getNote() != null ? req.getNote() : existing.getDescription())
                .build();

        ValidatedEntry validated = validateAndResolve(ctx, merged, existing.getId());
        existing.setEntryDate(validated.entryDate);
        existing.setDurationMinutes(validated.durationMinutes);
        existing.setStartTime(validated.startTime);
        existing.setEndTime(validated.endTime);
        existing.setProject(validated.project);
        existing.setTask(validated.task);
        existing.setActivityCategory(validated.task != null ? "TASK" : (validated.project != null ? "PROJECT" : "OTHER"));
        existing.setDescription(validated.note);
        existing = timeEntryRepository.saveAndFlush(existing);

        UUID newProjectId = validated.project != null ? validated.project.getId() : null;
        if (oldProjectId != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(oldProjectId, "Time entry updated"));
        }
        if (newProjectId != null && !Objects.equals(oldProjectId, newProjectId)) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(newProjectId, "Time entry linked"));
        }
        return toResponse(existing);
    }

    @Transactional
    public void delete(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        TimeEntry existing = timeEntryRepository.findByIdAndOrgAndUser(id, orgId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Time entry not found: " + id));
        UUID projectId = existing.getProject() != null ? existing.getProject().getId() : null;
        timeEntryRepository.delete(existing);

        if (projectId != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(projectId, "Time entry deleted"));
        }
    }

    private ValidatedEntry validateAndResolve(AccessContext ctx, SaveTimeEntryRequest req, UUID excludeId) {
        if (req == null) {
            throw new FieldValidationException("entryDate", "Time entry payload is required");
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        LocalDate today = timezoneResolver.today(userId, orgId);

        LocalDate entryDate = req.getEntryDate();
        if (entryDate == null) {
            throw new FieldValidationException("entryDate", "Entry date is required");
        }
        if (entryDate.isAfter(today)) {
            throw new FieldValidationException("entryDate", "Time entries cannot be logged for future dates");
        }

        LocalTime startTime = req.getStartTime();
        LocalTime endTime = req.getEndTime();
        int durationMinutes;

        if (startTime != null || endTime != null) {
            if (startTime == null) {
                throw new FieldValidationException("startTime", "Start time is required when end time is provided");
            }
            if (endTime == null) {
                throw new FieldValidationException("endTime", "End time is required when start time is provided");
            }
            if (!endTime.isAfter(startTime)) {
                throw new FieldValidationException("endTime", "Time entry must start and end on the same calendar day");
            }
            durationMinutes = (int) Duration.between(startTime, endTime).toMinutes();
        } else {
            if (req.getDurationMinutes() == null) {
                throw new FieldValidationException("durationMinutes", "Duration in minutes (or start/end time) is required");
            }
            durationMinutes = req.getDurationMinutes();
        }

        if (durationMinutes < 1 || durationMinutes > MAX_MINUTES_PER_DAY) {
            throw new FieldValidationException("durationMinutes", "Duration must be between 1 and " + MAX_MINUTES_PER_DAY + " minutes");
        }

        List<TimeEntry> dayEntries = timeEntryRepository.findByOrgAndUserAndDate(orgId, userId, entryDate);
        int otherMinutes = 0;
        for (TimeEntry other : dayEntries) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            otherMinutes += other.getDurationMinutes() != null ? other.getDurationMinutes() : 0;
            if (startTime != null && endTime != null && other.getStartTime() != null && other.getEndTime() != null) {
                boolean overlaps = startTime.isBefore(other.getEndTime()) && endTime.isAfter(other.getStartTime());
                if (overlaps) {
                    throw new FieldValidationException("startTime",
                            "Overlaps with existing entry (" + other.getStartTime() + "–" + other.getEndTime() + ")");
                }
            }
        }

        if (otherMinutes + durationMinutes > MAX_MINUTES_PER_DAY) {
            throw new FieldValidationException("durationMinutes",
                    "Total logged time for " + entryDate + " cannot exceed 24 hours (currently " + otherMinutes + " min)");
        }

        Project project = null;
        if (req.getProjectId() != null && !Boolean.TRUE.equals(req.getClearProject())) {
            project = projectRepository.findByIdAndOrganizationId(req.getProjectId(), orgId)
                    .orElseThrow(() -> new FieldValidationException("projectId", "Linked project not found in this workspace"));
            if (!accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to the linked project");
            }
        }

        Task task = null;
        if (req.getTaskId() != null && !Boolean.TRUE.equals(req.getClearTask())) {
            task = taskRepository.findById(req.getTaskId())
                    .filter(t -> t.getOrganization().getId().equals(orgId))
                    .orElseThrow(() -> new FieldValidationException("taskId", "Linked task not found in this workspace"));
            if (!accessService.canViewTask(ctx, task)) {
                throw new ForbiddenException("You do not have access to the linked task");
            }
            if (project == null && task.getProject() != null && !Boolean.TRUE.equals(req.getClearProject())) {
                project = task.getProject();
            }
        }

        String note = req.getNote() != null ? req.getNote().trim() : null;
        if (note != null && note.isEmpty()) {
            note = null;
        }
        if (note != null && note.length() > MAX_NOTE_LENGTH) {
            throw new FieldValidationException("note", "Note must be at most " + MAX_NOTE_LENGTH + " characters");
        }

        return new ValidatedEntry(entryDate, durationMinutes, startTime, endTime, project, task, note);
    }

    private TimeEntryResponse toResponse(TimeEntry te) {
        return TimeEntryResponse.builder()
                .id(te.getId())
                .entryDate(te.getEntryDate())
                .durationMinutes(te.getDurationMinutes())
                .startTime(te.getStartTime())
                .endTime(te.getEndTime())
                .projectId(te.getProject() != null ? te.getProject().getId() : null)
                .projectName(te.getProject() != null ? te.getProject().getName() : null)
                .taskId(te.getTask() != null ? te.getTask().getId() : null)
                .taskTitle(te.getTask() != null ? te.getTask().getTitle() : null)
                .note(te.getDescription())
                .createdAt(te.getCreatedAt())
                .updatedAt(te.getUpdatedAt())
                .build();
    }

    private record ValidatedEntry(
            LocalDate entryDate,
            int durationMinutes,
            LocalTime startTime,
            LocalTime endTime,
            Project project,
            Task task,
            String note
    ) {}

    private static final class ProjectTimeGroupBuilder {
        final UUID projectId;
        final String projectName;
        int totalMinutes = 0;
        final List<TimeEntryResponse> entries = new ArrayList<>();

        ProjectTimeGroupBuilder(UUID projectId, String projectName) {
            this.projectId = projectId;
            this.projectName = projectName;
        }

        void add(TimeEntryResponse dto) {
            this.totalMinutes += dto.getDurationMinutes() != null ? dto.getDurationMinutes() : 0;
            this.entries.add(dto);
        }

        ProjectTimeGroup build() {
            return ProjectTimeGroup.builder()
                    .projectId(projectId)
                    .projectName(projectName)
                    .totalMinutes(totalMinutes)
                    .entries(entries)
                    .build();
        }
    }
}
