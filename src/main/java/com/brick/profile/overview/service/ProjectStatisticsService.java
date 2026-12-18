package com.brick.profile.overview.service;

import com.brick.profile.overview.dto.OverviewFilterCriteria;
import com.brick.profile.overview.dto.ProjectStatisticsDTO;
import com.brick.profile.overview.dto.ProjectStatisticsDTO.CompletedProjectRecordDto;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProjectStatisticsService {

    private final OverviewFilterResolver filterResolver;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final TimeEntryRepository timeEntryRepository;

    @Transactional(readOnly = true)
    public ProjectStatisticsDTO compute(AccessContext ctx, OverviewFilterCriteria c) {
        List<Project> assignedProjects = filterResolver.findDistinctAssignedProjects(ctx, c.getProjectId());
        LocalDate today = LocalDate.now(c.getTimezone());

        Map<UUID, Long> approvedProjectMinutes = loadApprovedMinutesByProject(c);

        long completedInPeriod = 0;
        long inProgress = 0;
        long overdue = 0;
        long onHold = 0;
        long cancelledInPeriod = 0;
        long onTimeCount = 0;
        long delayedCount = 0;

        double durationDaysSum = 0.0;
        long durationValidCount = 0;
        long delayDaysSum = 0;

        Set<UUID> assignedProjectIds = new HashSet<>();
        List<CompletedProjectRecordDto> completedRecords = new ArrayList<>();

        for (Project p : assignedProjects) {
            assignedProjectIds.add(p.getId());
            ProjectStatus st = p.getStatus();

            if (st == ProjectStatus.ACTIVE) {
                inProgress++;
            } else if (st == ProjectStatus.ON_HOLD) {
                onHold++;
            }

            if (st != ProjectStatus.COMPLETED && st != ProjectStatus.CANCELLED
                    && p.getDueDate() != null && p.getDueDate().isBefore(today)) {
                overdue++;
            }

            if (st == ProjectStatus.CANCELLED && filterResolver.inRange(p.getUpdatedAt(), c)) {
                cancelledInPeriod++;
            }

            // Completion statistics strictly filter by completion timestamp within selected reporting period
            if (st == ProjectStatus.COMPLETED && filterResolver.inRange(p.getCompletedAt(), c)) {
                completedInPeriod++;

                LocalDate completedLocal = LocalDate.ofInstant(p.getCompletedAt(), c.getTimezone());
                Double durationDays = null;
                if (p.getStartDate() != null) {
                    long minutes = Duration.between(
                            p.getStartDate().atStartOfDay(c.getTimezone()).toInstant(),
                            p.getCompletedAt()
                    ).toMinutes();
                    if (minutes >= 0) {
                        durationDays = round1(minutes / 1440.0);
                        durationDaysSum += durationDays;
                        durationValidCount++;
                    }
                }

                String deliveryStatus = "NO_DEADLINE";
                Long delayDays = null;
                if (p.getDueDate() != null) {
                    if (!completedLocal.isAfter(p.getDueDate())) {
                        onTimeCount++;
                        deliveryStatus = "ON_TIME";
                        delayDays = 0L;
                    } else {
                        delayedCount++;
                        deliveryStatus = "DELAYED";
                        delayDays = ChronoUnit.DAYS.between(p.getDueDate(), completedLocal);
                        delayDaysSum += delayDays;
                    }
                }

                completedRecords.add(CompletedProjectRecordDto.builder()
                        .id(p.getId())
                        .projectCode(p.getProjectCode())
                        .name(p.getName())
                        .startedOn(p.getStartDate())
                        .completedAt(p.getCompletedAt())
                        .completedOn(completedLocal)
                        .dueDate(p.getDueDate())
                        .durationDays(durationDays)
                        .trackedMinutes(approvedProjectMinutes.getOrDefault(p.getId(), 0L))
                        .deliveryStatus(deliveryStatus)
                        .delayDays(delayDays)
                        .teamName(p.getTeamName() != null ? p.getTeamName() : "General")
                        .build());
            }
        }

        completedRecords.sort(Comparator.comparing(CompletedProjectRecordDto::getCompletedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));

        long milestonesCompleted = 0;
        for (ProjectMilestone ms : projectMilestoneRepository.findByOrganizationIdOrderByDueDateAsc(c.getOrganizationId())) {
            if (ms.getProject() != null && assignedProjectIds.contains(ms.getProject().getId())
                    && ms.getStatus() == MilestoneStatus.COMPLETED
                    && filterResolver.inRange(ms.getCompletedAt(), c)) {
                milestonesCompleted++;
            }
        }

        long totalAssigned = assignedProjects.size();
        long eligibleDenominator = Math.max(0, totalAssigned - cancelledInPeriod);
        long deadlineCompleted = onTimeCount + delayedCount;

        Double avgCompletionDays = durationValidCount > 0 ? round1(durationDaysSum / durationValidCount) : null;
        Double avgDelayDays = delayedCount > 0 ? round1((double) delayDaysSum / delayedCount) : null;
        Double onTimeRate = deadlineCompleted > 0 ? round1((onTimeCount * 100.0) / deadlineCompleted) : null;
        Double completionRate = eligibleDenominator > 0 ? round1((completedInPeriod * 100.0) / eligibleDenominator) : null;

        long projectsWithTrackedTime = 0;
        long totalProjectMinutes = 0;
        for (UUID pid : assignedProjectIds) {
            long mins = approvedProjectMinutes.getOrDefault(pid, 0L);
            if (mins > 0) {
                projectsWithTrackedTime++;
                totalProjectMinutes += mins;
            }
        }
        Double avgTrackedProjectHours = projectsWithTrackedTime > 0
                ? round1((totalProjectMinutes / 60.0) / projectsWithTrackedTime)
                : null;

        return ProjectStatisticsDTO.builder()
                .totalProjectsAssigned(totalAssigned)
                .projectsCompleted(completedInPeriod)
                .projectsInProgress(inProgress)
                .projectsOverdue(overdue)
                .projectsOnHold(onHold)
                .projectsCancelled(cancelledInPeriod)
                .onTimeProjects(onTimeCount)
                .delayedProjects(delayedCount)
                .milestonesCompleted(milestonesCompleted)
                .averageCompletionDays(avgCompletionDays)
                .averageTrackedProjectHours(avgTrackedProjectHours)
                .averageDelayDays(avgDelayDays)
                .onTimeRate(onTimeRate)
                .completionRate(completionRate)
                .completedProjects(completedRecords)
                .build();
    }

    private Map<UUID, Long> loadApprovedMinutesByProject(OverviewFilterCriteria c) {
        Map<UUID, Long> map = new HashMap<>();
        for (TimeEntry te : timeEntryRepository.findByUserInDateRange(
                c.getOrganizationId(), c.getUserId(), c.getFromDate(), c.getToDate())) {
            if (!"APPROVED".equalsIgnoreCase(te.getApprovalStatus())) continue;
            if (c.getBillable() != null && !Objects.equals(c.getBillable(), te.getBillable())) continue;

            UUID pid = te.getProject() != null ? te.getProject().getId()
                    : (te.getTask() != null && te.getTask().getProject() != null ? te.getTask().getProject().getId() : null);
            if (pid != null) {
                if (c.getProjectId() != null && !Objects.equals(c.getProjectId(), pid)) continue;
                map.merge(pid, te.getDurationMinutes() != null ? te.getDurationMinutes().longValue() : 0L, Long::sum);
            }
        }
        return map;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
