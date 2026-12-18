package com.brick.profile.overview.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.profile.overview.dto.OverviewFilterCriteria;
import com.brick.profile.overview.dto.TimeStatisticsDTO;
import com.brick.profile.overview.dto.TimeStatisticsDTO.*;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.entity.Timesheet;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.overview.repository.TimesheetRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TimeStatisticsService {

    private static final Set<String> VALID_CATEGORIES = Set.of("PROJECT", "TASK", "MEETING", "OTHER");

    private final OrganizationAccessService accessService;
    private final TimeEntryRepository timeEntryRepository;
    private final TimesheetRepository timesheetRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final MeetingRepository meetingRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public TimeStatisticsDTO compute(AccessContext ctx, OverviewFilterCriteria c) {
        List<TimeEntry> entries = timeEntryRepository.findByUserInDateRange(
                c.getOrganizationId(), c.getUserId(), c.getFromDate(), c.getToDate());

        long approvedTotal = 0;
        long billable = 0;
        long nonBillable = 0;
        long projectMins = 0;
        long taskMins = 0;
        long meetingMins = 0;
        long otherMins = 0;
        long pendingMins = 0;

        List<TimeEntryItemDto> entryDtos = new ArrayList<>();

        for (TimeEntry te : entries) {
            if (c.getProjectId() != null) {
                UUID teProjectId = te.getProject() != null ? te.getProject().getId()
                        : (te.getTask() != null && te.getTask().getProject() != null ? te.getTask().getProject().getId() : null);
                if (!Objects.equals(c.getProjectId(), teProjectId)) continue;
            }
            if (c.getBillable() != null && !Objects.equals(c.getBillable(), te.getBillable())) {
                continue;
            }

            long mins = te.getDurationMinutes() != null ? te.getDurationMinutes().longValue() : 0L;
            String st = te.getApprovalStatus() != null ? te.getApprovalStatus().toUpperCase(Locale.ROOT) : "PENDING";

            if ("APPROVED".equals(st)) {
                approvedTotal += mins;
                if (Boolean.TRUE.equals(te.getBillable())) billable += mins;
                else nonBillable += mins;

                String cat = te.getActivityCategory() != null ? te.getActivityCategory().toUpperCase(Locale.ROOT) : "OTHER";
                switch (cat) {
                    case "PROJECT" -> projectMins += mins;
                    case "TASK" -> taskMins += mins;
                    case "MEETING" -> meetingMins += mins;
                    default -> otherMins += mins;
                }
            } else if ("PENDING".equals(st) || "DRAFT".equals(st)) {
                pendingMins += mins;
            }

            entryDtos.add(TimeEntryItemDto.builder()
                    .id(te.getId())
                    .projectId(te.getProject() != null ? te.getProject().getId() : null)
                    .projectName(te.getProject() != null ? te.getProject().getName() : null)
                    .taskId(te.getTask() != null ? te.getTask().getId() : null)
                    .taskTitle(te.getTask() != null ? te.getTask().getTitle() : null)
                    .meetingId(te.getMeeting() != null ? te.getMeeting().getId() : null)
                    .meetingTitle(te.getMeeting() != null ? te.getMeeting().getTitle() : null)
                    .timesheetId(te.getTimesheet() != null ? te.getTimesheet().getId() : null)
                    .activityCategory(te.getActivityCategory())
                    .entryDate(te.getEntryDate())
                    .durationMinutes(te.getDurationMinutes())
                    .billable(Boolean.TRUE.equals(te.getBillable()))
                    .approvalStatus(te.getApprovalStatus())
                    .description(te.getDescription())
                    .createdAt(te.getCreatedAt())
                    .build());
        }

        List<Timesheet> allTimesheets = timesheetRepository.findByOrganizationIdAndUserIdOrderByPeriodStartDesc(
                c.getOrganizationId(), c.getUserId());
        long approvedTimesheets = 0;
        long pendingTimesheets = 0;
        List<TimesheetItemDto> tsDtos = new ArrayList<>();

        for (Timesheet ts : allTimesheets) {
            if (!c.isAllTime() && (ts.getPeriodEnd().isBefore(c.getFromDate()) || ts.getPeriodStart().isAfter(c.getToDate()))) {
                continue;
            }
            if ("APPROVED".equalsIgnoreCase(ts.getStatus())) approvedTimesheets++;
            else if ("PENDING".equalsIgnoreCase(ts.getStatus()) || "DRAFT".equalsIgnoreCase(ts.getStatus())) pendingTimesheets++;

            tsDtos.add(TimesheetItemDto.builder()
                    .id(ts.getId())
                    .periodStart(ts.getPeriodStart())
                    .periodEnd(ts.getPeriodEnd())
                    .status(ts.getStatus())
                    .totalMinutes(ts.getTotalMinutes())
                    .billableMinutes(ts.getBillableMinutes())
                    .submittedAt(ts.getSubmittedAt())
                    .reviewedAt(ts.getReviewedAt())
                    .notes(ts.getNotes())
                    .build());
        }

        long periodDays = computeActiveDenominatorDays(c);
        long dailyAvg = periodDays > 0 && approvedTotal > 0 ? Math.round((double) approvedTotal / periodDays) : 0L;
        double weeks = Math.max(1.0, periodDays / 7.0);
        long weeklyAvg = approvedTotal > 0 ? Math.round(approvedTotal / weeks) : 0L;

        return TimeStatisticsDTO.builder()
                .totalTrackedMinutes(approvedTotal)
                .dailyAverageMinutes(dailyAvg)
                .weeklyAverageMinutes(weeklyAvg)
                .billableMinutes(billable)
                .nonBillableMinutes(nonBillable)
                .projectMinutes(projectMins)
                .taskMinutes(taskMins)
                .meetingMinutes(meetingMins)
                .otherMinutes(otherMins)
                .pendingMinutes(pendingMins)
                .approvedTimesheetsCount(approvedTimesheets)
                .pendingTimesheetsCount(pendingTimesheets)
                .entries(entryDtos)
                .timesheets(tsDtos)
                .build();
    }

    @Transactional
    public TimeEntryItemDto logTimeEntry(CreateTimeEntryRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();

        String category = req.getActivityCategory() != null
                ? req.getActivityCategory().trim().toUpperCase(Locale.ROOT)
                : (req.getTaskId() != null ? "TASK" : req.getMeetingId() != null ? "MEETING" : req.getProjectId() != null ? "PROJECT" : "OTHER");
        if (!VALID_CATEGORIES.contains(category)) {
            throw new BadRequestException("Unsupported activity category: " + category);
        }

        Project project = null;
        if (req.getProjectId() != null) {
            project = projectRepository.findByIdAndOrganizationId(req.getProjectId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
            if (!accessService.canViewProject(ctx, project)) {
                throw new ForbiddenException("You do not have access to this project");
            }
        }

        Task task = null;
        if (req.getTaskId() != null) {
            task = taskRepository.findById(req.getTaskId())
                    .filter(t -> t.getOrganization().getId().equals(orgId))
                    .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
            if (project == null && task.getProject() != null) {
                project = task.getProject();
            }
        }

        Meeting meeting = null;
        if (req.getMeetingId() != null) {
            meeting = meetingRepository.findByIdAndOrganizationId(req.getMeetingId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
        }

        // Only Owner/Admin can self-approve time entries directly; standard employees log PENDING entries
        boolean canSelfApprove = accessService.canManageOrganizationAdmin(ctx);
        String approvalStatus = (canSelfApprove && "APPROVED".equalsIgnoreCase(req.getApprovalStatus()))
                ? "APPROVED"
                : "PENDING";

        Timesheet timesheet = findOrCreateWeeklyTimesheet(ctx, req.getEntryDate(), approvalStatus);

        boolean billable = req.getBillable() == null || Boolean.TRUE.equals(req.getBillable());
        TimeEntry entry = timeEntryRepository.save(TimeEntry.builder()
                .organization(ctx.organization())
                .user(ctx.user())
                .timesheet(timesheet)
                .project(project)
                .task(task)
                .meeting(meeting)
                .activityCategory(category)
                .entryDate(req.getEntryDate())
                .durationMinutes(req.getDurationMinutes())
                .billable(billable)
                .approvalStatus(approvalStatus)
                .description(req.getDescription() != null && !req.getDescription().isBlank() ? req.getDescription().trim() : null)
                .build());

        recalculateTimesheetTotals(timesheet);

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "LOG_TIME_ENTRY",
                "TIME_ENTRY", entry.getId(), null,
                Map.of("durationMinutes", entry.getDurationMinutes(), "status", entry.getApprovalStatus(), "category", entry.getActivityCategory()),
                "Logged work time entry");

        return TimeEntryItemDto.builder()
                .id(entry.getId())
                .projectId(project != null ? project.getId() : null)
                .projectName(project != null ? project.getName() : null)
                .taskId(task != null ? task.getId() : null)
                .taskTitle(task != null ? task.getTitle() : null)
                .meetingId(meeting != null ? meeting.getId() : null)
                .meetingTitle(meeting != null ? meeting.getTitle() : null)
                .timesheetId(timesheet.getId())
                .activityCategory(entry.getActivityCategory())
                .entryDate(entry.getEntryDate())
                .durationMinutes(entry.getDurationMinutes())
                .billable(Boolean.TRUE.equals(entry.getBillable()))
                .approvalStatus(entry.getApprovalStatus())
                .description(entry.getDescription())
                .createdAt(entry.getCreatedAt())
                .build();
    }

    @Transactional
    public TimesheetItemDto approveTimesheet(UUID timesheetId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.canManageOrganizationAdmin(ctx)) {
            throw new ForbiddenException("Only organization Owners or Admins can approve timesheets");
        }
        Timesheet ts = timesheetRepository.findByIdAndOrganizationId(timesheetId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet not found"));

        ts.setStatus("APPROVED");
        ts.setReviewedAt(Instant.now());
        ts.setReviewedByUser(ctx.user());
        timesheetRepository.save(ts);

        for (TimeEntry entry : timeEntryRepository.findByTimesheetIdOrderByEntryDateAscCreatedAtAsc(ts.getId())) {
            entry.setApprovalStatus("APPROVED");
            timeEntryRepository.save(entry);
        }
        recalculateTimesheetTotals(ts);

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "APPROVE_TIMESHEET",
                "TIMESHEET", ts.getId(), null, Map.of("status", "APPROVED", "totalMinutes", ts.getTotalMinutes()),
                "Approved employee timesheet");

        return TimesheetItemDto.builder()
                .id(ts.getId())
                .periodStart(ts.getPeriodStart())
                .periodEnd(ts.getPeriodEnd())
                .status(ts.getStatus())
                .totalMinutes(ts.getTotalMinutes())
                .billableMinutes(ts.getBillableMinutes())
                .submittedAt(ts.getSubmittedAt())
                .reviewedAt(ts.getReviewedAt())
                .notes(ts.getNotes())
                .build();
    }

    private Timesheet findOrCreateWeeklyTimesheet(AccessContext ctx, LocalDate entryDate, String initialStatus) {
        return timesheetRepository
                .findFirstByOrganizationIdAndUserIdAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqualOrderByCreatedAtDesc(
                        ctx.organization().getId(), ctx.user().getId(), entryDate, entryDate)
                .orElseGet(() -> {
                    LocalDate monday = entryDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    LocalDate sunday = entryDate.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                    return timesheetRepository.save(Timesheet.builder()
                            .organization(ctx.organization())
                            .user(ctx.user())
                            .periodStart(monday)
                            .periodEnd(sunday)
                            .status(initialStatus)
                            .submittedAt(Instant.now())
                            .reviewedAt("APPROVED".equals(initialStatus) ? Instant.now() : null)
                            .reviewedByUser("APPROVED".equals(initialStatus) ? ctx.user() : null)
                            .build());
                });
    }

    private void recalculateTimesheetTotals(Timesheet ts) {
        List<TimeEntry> entries = timeEntryRepository.findByTimesheetIdOrderByEntryDateAscCreatedAtAsc(ts.getId());
        int total = 0;
        int billable = 0;
        for (TimeEntry e : entries) {
            int mins = e.getDurationMinutes() != null ? e.getDurationMinutes() : 0;
            total += mins;
            if (Boolean.TRUE.equals(e.getBillable())) billable += mins;
        }
        ts.setTotalMinutes(total);
        ts.setBillableMinutes(billable);
        timesheetRepository.save(ts);
    }

    private long computeActiveDenominatorDays(OverviewFilterCriteria c) {
        LocalDate endCap = LocalDate.now(c.getTimezone());
        LocalDate effectiveEnd = c.getToDate().isAfter(endCap) ? endCap : c.getToDate();
        if (effectiveEnd.isBefore(c.getFromDate())) return 1L;
        return Math.max(1L, ChronoUnit.DAYS.between(c.getFromDate(), effectiveEnd) + 1);
    }
}
