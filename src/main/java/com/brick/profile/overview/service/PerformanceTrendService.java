package com.brick.profile.overview.service;

import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingParticipant;
import com.brick.meeting.enums.MeetingStatus;
import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.repository.MeetingParticipantRepository;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.profile.overview.dto.OverviewFilterCriteria;
import com.brick.profile.overview.dto.PerformanceTrendDTO;
import com.brick.profile.overview.dto.PerformanceTrendDTO.MonthlyCountPoint;
import com.brick.profile.overview.dto.PerformanceTrendDTO.MonthlyValuePoint;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PerformanceTrendService {

    private final OverviewFilterResolver filterResolver;
    private final TimeEntryRepository timeEntryRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository meetingParticipantRepository;

    @Transactional(readOnly = true)
    public PerformanceTrendDTO compute(AccessContext ctx, OverviewFilterCriteria c) {
        List<YearMonth> months = buildMonthWindow(c);
        YearMonth startYm = months.get(0);
        YearMonth endYm = months.get(months.size() - 1);

        Instant windowStart = startYm.atDay(1).atStartOfDay(c.getTimezone()).toInstant();
        Instant windowEnd = c.isAllTime()
                ? endYm.atEndOfMonth().plusDays(1).atStartOfDay(c.getTimezone()).toInstant().minusNanos(1)
                : c.getToInstant();

        Map<YearMonth, Long> projectCounts = new HashMap<>();
        Map<YearMonth, Long> taskCounts = new HashMap<>();
        Map<YearMonth, Long> trackedMinutes = new HashMap<>();
        Map<YearMonth, Long> onTimeCounts = new HashMap<>();
        Map<YearMonth, Long> deadlineCounts = new HashMap<>();

        for (YearMonth ym : months) {
            projectCounts.put(ym, 0L);
            taskCounts.put(ym, 0L);
            trackedMinutes.put(ym, 0L);
            onTimeCounts.put(ym, 0L);
            deadlineCounts.put(ym, 0L);
        }

        for (Project p : filterResolver.findDistinctAssignedProjects(ctx, c.getProjectId())) {
            if (p.getStatus() == ProjectStatus.COMPLETED && p.getCompletedAt() != null
                    && !p.getCompletedAt().isBefore(windowStart) && !p.getCompletedAt().isAfter(windowEnd)) {
                LocalDate completedLocal = LocalDate.ofInstant(p.getCompletedAt(), c.getTimezone());
                YearMonth ym = YearMonth.from(completedLocal);
                if (projectCounts.containsKey(ym)) {
                    projectCounts.merge(ym, 1L, Long::sum);
                    if (p.getDueDate() != null) {
                        deadlineCounts.merge(ym, 1L, Long::sum);
                        if (!completedLocal.isAfter(p.getDueDate())) {
                            onTimeCounts.merge(ym, 1L, Long::sum);
                        }
                    }
                }
            }
        }

        for (Task t : filterResolver.findDistinctAssignedTasks(ctx, c)) {
            if (t.getStatus() == TaskStatus.COMPLETED && t.getCompletedAt() != null
                    && !t.getCompletedAt().isBefore(windowStart) && !t.getCompletedAt().isAfter(windowEnd)) {
                LocalDate completedLocal = LocalDate.ofInstant(t.getCompletedAt(), c.getTimezone());
                YearMonth ym = YearMonth.from(completedLocal);
                if (taskCounts.containsKey(ym)) {
                    taskCounts.merge(ym, 1L, Long::sum);
                    if (t.getDueDate() != null) {
                        deadlineCounts.merge(ym, 1L, Long::sum);
                        if (!completedLocal.isAfter(t.getDueDate())) {
                            onTimeCounts.merge(ym, 1L, Long::sum);
                        }
                    }
                }
            }
        }

        LocalDate entriesFrom = startYm.atDay(1);
        LocalDate entriesTo = c.isAllTime() ? endYm.atEndOfMonth() : c.getToDate();
        for (TimeEntry te : timeEntryRepository.findByUserInDateRange(
                c.getOrganizationId(), c.getUserId(), entriesFrom, entriesTo)) {
            if (!"APPROVED".equalsIgnoreCase(te.getApprovalStatus())) continue;
            if (c.getProjectId() != null) {
                UUID teProjectId = te.getProject() != null ? te.getProject().getId()
                        : (te.getTask() != null && te.getTask().getProject() != null ? te.getTask().getProject().getId() : null);
                if (!Objects.equals(c.getProjectId(), teProjectId)) continue;
            }
            if (c.getBillable() != null && !Objects.equals(c.getBillable(), te.getBillable())) continue;

            if (te.getEntryDate() != null && te.getDurationMinutes() != null) {
                YearMonth ym = YearMonth.from(te.getEntryDate());
                if (trackedMinutes.containsKey(ym)) {
                    trackedMinutes.merge(ym, te.getDurationMinutes().longValue(), Long::sum);
                }
            }
        }

        List<MonthlyCountPoint> monthlyCompletedProjects = new ArrayList<>();
        List<MonthlyCountPoint> monthlyCompletedTasks = new ArrayList<>();
        List<MonthlyValuePoint> monthlyTrackedHours = new ArrayList<>();
        List<MonthlyValuePoint> monthlyOnTimeRates = new ArrayList<>();

        for (YearMonth ym : months) {
            String ymStr = ym.toString();
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    + (months.size() > 6 ? " '" + String.format("%02d", ym.getYear() % 100) : "");

            monthlyCompletedProjects.add(MonthlyCountPoint.builder()
                    .yearMonth(ymStr)
                    .label(label)
                    .count(projectCounts.getOrDefault(ym, 0L))
                    .build());

            monthlyCompletedTasks.add(MonthlyCountPoint.builder()
                    .yearMonth(ymStr)
                    .label(label)
                    .count(taskCounts.getOrDefault(ym, 0L))
                    .build());

            double hours = round1(trackedMinutes.getOrDefault(ym, 0L) / 60.0);
            monthlyTrackedHours.add(MonthlyValuePoint.builder()
                    .yearMonth(ymStr)
                    .label(label)
                    .value(hours)
                    .build());

            long dlTotal = deadlineCounts.getOrDefault(ym, 0L);
            Double rate = dlTotal > 0 ? round1((onTimeCounts.getOrDefault(ym, 0L) * 100.0) / dlTotal) : null;
            monthlyOnTimeRates.add(MonthlyValuePoint.builder()
                    .yearMonth(ymStr)
                    .label(label)
                    .value(rate)
                    .build());
        }

        MeetingAttendanceStats attendance = computeMeetingParticipation(c);

        return PerformanceTrendDTO.builder()
                .monthlyCompletedProjects(monthlyCompletedProjects)
                .monthlyCompletedTasks(monthlyCompletedTasks)
                .monthlyTrackedHours(monthlyTrackedHours)
                .monthlyOnTimeRates(monthlyOnTimeRates)
                .eligibleMeetings(attendance.eligible())
                .attendedMeetings(attendance.attended())
                .meetingParticipationRate(attendance.rate())
                .build();
    }

    private MeetingAttendanceStats computeMeetingParticipation(OverviewFilterCriteria c) {
        Instant now = Instant.now();
        long eligible = 0;
        long attended = 0;

        for (Meeting m : meetingRepository.findAccessibleMeetings(c.getOrganizationId(), c.getUserId())) {
            if (m.getStatus() == MeetingStatus.CANCELLED) continue;
            if (!filterResolver.inDateRange(m.getMeetingDate(), c)) continue;
            if (m.getEndAt() == null || m.getEndAt().isAfter(now)) continue;

            boolean isOrganizer = m.getOrganizer() != null && Objects.equals(m.getOrganizer().getId(), c.getUserId());
            if (isOrganizer) {
                eligible++;
                attended++;
                continue;
            }

            Optional<MeetingParticipant> partOpt =
                    meetingParticipantRepository.findActiveByMeetingIdAndUserId(m.getId(), c.getUserId());
            if (partOpt.isPresent()) {
                ParticipantResponseStatus resp = partOpt.get().getResponseStatus();
                if (resp != ParticipantResponseStatus.CANCELLED && resp != ParticipantResponseStatus.REMOVED) {
                    eligible++;
                    if (resp == ParticipantResponseStatus.ACCEPTED) {
                        attended++;
                    }
                }
            }
        }

        Double rate = eligible > 0 ? round1((attended * 100.0) / eligible) : null;
        return new MeetingAttendanceStats(eligible, attended, rate);
    }

    private List<YearMonth> buildMonthWindow(OverviewFilterCriteria c) {
        LocalDate today = LocalDate.now(c.getTimezone());
        YearMonth endYm = c.isAllTime() ? YearMonth.from(today) : YearMonth.from(c.getToDate());
        YearMonth startYm = c.isAllTime() ? endYm.minusMonths(5) : YearMonth.from(c.getFromDate());

        // Ensure trend charts display at least a 6-month trajectory ending at endYm, capped at 12 months
        if (startYm.isAfter(endYm.minusMonths(5))) {
            startYm = endYm.minusMonths(5);
        }
        if (startYm.isBefore(endYm.minusMonths(11))) {
            startYm = endYm.minusMonths(11);
        }

        List<YearMonth> list = new ArrayList<>();
        YearMonth cursor = startYm;
        while (!cursor.isAfter(endYm)) {
            list.add(cursor);
            cursor = cursor.plusMonths(1);
        }
        return list;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private record MeetingAttendanceStats(long eligible, long attended, Double rate) {}
}
