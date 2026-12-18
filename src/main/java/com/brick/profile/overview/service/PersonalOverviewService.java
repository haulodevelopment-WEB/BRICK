package com.brick.profile.overview.service;

import com.brick.meeting.entity.Meeting;
import com.brick.meeting.enums.MeetingStatus;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.profile.overview.dto.*;
import com.brick.profile.overview.dto.PersonalOverviewDTO.*;
import com.brick.profile.overview.dto.ProjectStatisticsDTO.CompletedProjectRecordDto;
import com.brick.profile.overview.dto.TaskStatisticsDTO.CompletedTaskRecordDto;
import com.brick.profile.overview.service.OverviewFilterResolver.ResolvedContext;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.team.repository.TeamMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PersonalOverviewService {

    private final OverviewFilterResolver filterResolver;
    private final ProjectStatisticsService projectStatisticsService;
    private final TaskStatisticsService taskStatisticsService;
    private final TimeStatisticsService timeStatisticsService;
    private final PerformanceTrendService performanceTrendService;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final MeetingRepository meetingRepository;
    private final TeamMemberRepository teamMemberRepository;

    @Transactional(readOnly = true)
    public PersonalOverviewDTO getPersonalOverview(String period, LocalDate from, LocalDate to,
                                                   UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        AccessContext ctx = rc.accessContext();
        OverviewFilterCriteria c = rc.criteria();

        ProjectStatisticsDTO projectStats = projectStatisticsService.compute(ctx, c);
        TaskStatisticsDTO taskStats = taskStatisticsService.compute(ctx, c);
        TimeStatisticsDTO timeStats = timeStatisticsService.compute(ctx, c);
        PerformanceTrendDTO trends = performanceTrendService.compute(ctx, c);
        UpcomingWorkloadDto workload = computeUpcomingWorkload(ctx, c);
        FilterOptionsDto filterOptions = buildFilterOptions(ctx, c);

        long deadlineTotal = projectStats.getOnTimeProjects() + projectStats.getDelayedProjects()
                + taskStats.getOnTimeTasks() + taskStats.getDelayedTasks();
        long deadlineOnTime = projectStats.getOnTimeProjects() + taskStats.getOnTimeTasks();
        Double combinedOnTimeRate = deadlineTotal > 0 ? round1((deadlineOnTime * 100.0) / deadlineTotal) : null;

        SummaryCardsDto cards = SummaryCardsDto.builder()
                .projectsCompleted(projectStats.getProjectsCompleted())
                .tasksCompleted(taskStats.getTasksCompleted())
                .totalTrackedMinutes(timeStats.getTotalTrackedMinutes())
                .averageProjectCompletionDays(projectStats.getAverageCompletionDays())
                .averageTaskCompletionHours(taskStats.getAverageTrackedHours())
                .onTimeCompletionRate(combinedOnTimeRate)
                .deadlineItemsTotal(deadlineTotal)
                .deadlineItemsOnTime(deadlineOnTime)
                .build();

        ReportingPeriodDto reportingPeriod = ReportingPeriodDto.builder()
                .periodKey(c.getPeriodKey())
                .label(filterResolver.describePeriod(c))
                .fromDate(c.getFromDate())
                .toDate(c.getToDate())
                .timezone(c.getTimezone().getId())
                .build();

        return PersonalOverviewDTO.builder()
                .reportingPeriod(reportingPeriod)
                .cards(cards)
                .projectStats(projectStats)
                .taskStats(taskStats)
                .timeStats(timeStats)
                .trends(trends)
                .upcomingWorkload(workload)
                .filterOptions(filterOptions)
                .build();
    }

    @Transactional(readOnly = true)
    public ProjectStatisticsDTO getProjectStatistics(String period, LocalDate from, LocalDate to,
                                                     UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return projectStatisticsService.compute(rc.accessContext(), rc.criteria());
    }

    @Transactional(readOnly = true)
    public TaskStatisticsDTO getTaskStatistics(String period, LocalDate from, LocalDate to,
                                               UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return taskStatisticsService.compute(rc.accessContext(), rc.criteria());
    }

    @Transactional(readOnly = true)
    public TimeStatisticsDTO getTimeStatistics(String period, LocalDate from, LocalDate to,
                                               UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return timeStatisticsService.compute(rc.accessContext(), rc.criteria());
    }

    @Transactional(readOnly = true)
    public PerformanceTrendDTO getTrends(String period, LocalDate from, LocalDate to,
                                         UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return performanceTrendService.compute(rc.accessContext(), rc.criteria());
    }

    @Transactional(readOnly = true)
    public List<CompletedProjectRecordDto> getCompletedProjects(String period, LocalDate from, LocalDate to,
                                                                UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return projectStatisticsService.compute(rc.accessContext(), rc.criteria()).getCompletedProjects();
    }

    @Transactional(readOnly = true)
    public List<CompletedTaskRecordDto> getCompletedTasks(String period, LocalDate from, LocalDate to,
                                                          UUID projectId, String priority, String status, Boolean billable) {
        ResolvedContext rc = filterResolver.resolve(period, from, to, projectId, priority, status, billable);
        return taskStatisticsService.compute(rc.accessContext(), rc.criteria()).getCompletedTasks();
    }

    @Transactional(readOnly = true)
    public UpcomingWorkloadDto getUpcomingWorkload(UUID projectId, String priority) {
        ResolvedContext rc = filterResolver.resolve("LAST_30_DAYS", null, null, projectId, priority, null, null);
        return computeUpcomingWorkload(rc.accessContext(), rc.criteria());
    }

    private UpcomingWorkloadDto computeUpcomingWorkload(AccessContext ctx, OverviewFilterCriteria c) {
        LocalDate today = LocalDate.now(c.getTimezone());
        LocalDate next7 = today.plusDays(7);
        LocalDate next30 = today.plusDays(30);
        Instant now = Instant.now();

        long tasksNext7 = 0;
        long tasksNext30 = 0;
        long projectsNext30 = 0;
        long milestonesNext30 = 0;
        long meetingsNext7 = 0;

        List<WorkloadItemDto> items = new ArrayList<>();

        OverviewFilterCriteria openTaskFilter = OverviewFilterCriteria.builder()
                .organizationId(c.getOrganizationId())
                .userId(c.getUserId())
                .employeeId(c.getEmployeeId())
                .timezone(c.getTimezone())
                .projectId(c.getProjectId())
                .priority(c.getPriority())
                .build();

        for (Task t : filterResolver.findDistinctAssignedTasks(ctx, openTaskFilter)) {
            if (!t.getStatus().isOpen() || t.getDueDate() == null) continue;
            if (!t.getDueDate().isBefore(today) && !t.getDueDate().isAfter(next30)) {
                tasksNext30++;
                if (!t.getDueDate().isAfter(next7)) {
                    tasksNext7++;
                }
                items.add(WorkloadItemDto.builder()
                        .id(t.getId())
                        .itemType("TASK")
                        .title(t.getTitle())
                        .subtitle(t.getProject() != null ? t.getProject().getName() : "Task")
                        .dueDate(t.getDueDate())
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .url("/pages/tasks/tasks.html")
                        .build());
            }
        }

        Set<UUID> assignedProjectIds = new HashSet<>();
        for (Project p : filterResolver.findDistinctAssignedProjects(ctx, c.getProjectId())) {
            assignedProjectIds.add(p.getId());
            if (p.getStatus() != ProjectStatus.COMPLETED && p.getStatus() != ProjectStatus.CANCELLED
                    && p.getDueDate() != null && !p.getDueDate().isBefore(today) && !p.getDueDate().isAfter(next30)) {
                projectsNext30++;
                items.add(WorkloadItemDto.builder()
                        .id(p.getId())
                        .itemType("PROJECT")
                        .title(p.getName())
                        .subtitle(p.getTeamName() != null ? p.getTeamName() : "Project")
                        .dueDate(p.getDueDate())
                        .priority("PROJECT")
                        .url("/pages/projects/projects.html")
                        .build());
            }
        }

        for (ProjectMilestone ms : projectMilestoneRepository.findByOrganizationIdOrderByDueDateAsc(c.getOrganizationId())) {
            if (ms.getProject() != null && assignedProjectIds.contains(ms.getProject().getId())
                    && ms.getStatus() != MilestoneStatus.COMPLETED
                    && ms.getDueDate() != null && !ms.getDueDate().isBefore(today) && !ms.getDueDate().isAfter(next30)) {
                milestonesNext30++;
                items.add(WorkloadItemDto.builder()
                        .id(ms.getId())
                        .itemType("MILESTONE")
                        .title(ms.getName())
                        .subtitle(ms.getProject().getName())
                        .dueDate(ms.getDueDate())
                        .priority("MILESTONE")
                        .url("/pages/projects/projects.html")
                        .build());
            }
        }

        for (Meeting m : meetingRepository.findAccessibleMeetings(c.getOrganizationId(), c.getUserId())) {
            if (m.getStatus() == MeetingStatus.CANCELLED || m.getStartAt() == null || m.getMeetingDate() == null) continue;
            if (!m.getStartAt().isBefore(now) && !m.getMeetingDate().isAfter(next7)) {
                meetingsNext7++;
                items.add(WorkloadItemDto.builder()
                        .id(m.getId())
                        .itemType("MEETING")
                        .title(m.getTitle())
                        .subtitle((m.getStartTime() != null ? m.getStartTime() : "")
                                + (m.getEndTime() != null ? " - " + m.getEndTime() : ""))
                        .dueDate(m.getMeetingDate())
                        .priority("MEETING")
                        .url("/pages/calendar/calendar-page/calendar.html")
                        .build());
            }
        }

        items.sort(Comparator.comparing(WorkloadItemDto::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())));
        if (items.size() > 15) {
            items = new ArrayList<>(items.subList(0, 15));
        }

        return UpcomingWorkloadDto.builder()
                .tasksDueNext7Days(tasksNext7)
                .tasksDueNext30Days(tasksNext30)
                .projectsDueNext30Days(projectsNext30)
                .milestonesDueNext30Days(milestonesNext30)
                .upcomingMeetingsNext7Days(meetingsNext7)
                .items(items)
                .build();
    }

    private FilterOptionsDto buildFilterOptions(AccessContext ctx, OverviewFilterCriteria c) {
        List<ProjectFilterOption> projectOpts = filterResolver.findDistinctAssignedProjects(ctx, null).stream()
                .map(p -> ProjectFilterOption.builder()
                        .id(p.getId())
                        .name(p.getName())
                        .projectCode(p.getProjectCode())
                        .build())
                .toList();

        OverviewFilterCriteria allTasksCriteria = OverviewFilterCriteria.builder()
                .organizationId(c.getOrganizationId())
                .userId(c.getUserId())
                .employeeId(c.getEmployeeId())
                .timezone(c.getTimezone())
                .build();

        List<TaskFilterOption> taskOpts = filterResolver.findDistinctAssignedTasks(ctx, allTasksCriteria).stream()
                .map(t -> TaskFilterOption.builder()
                        .id(t.getId())
                        .title(t.getTitle())
                        .projectId(t.getProject() != null ? t.getProject().getId() : null)
                        .projectName(t.getProject() != null ? t.getProject().getName() : null)
                        .build())
                .toList();

        String deptName = ctx.employee() != null ? ctx.employee().getDepartmentName() : null;
        List<String> teamNames = ctx.employee() == null ? List.of()
                : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(c.getOrganizationId(), ctx.employee().getId())
                        .stream()
                        .map(tm -> tm.getTeam() != null ? tm.getTeam().getName() : null)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();

        return FilterOptionsDto.builder()
                .projects(projectOpts)
                .assignableTasks(taskOpts)
                .departmentName(deptName)
                .teamNames(teamNames)
                .build();
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
