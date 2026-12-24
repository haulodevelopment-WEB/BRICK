package com.brick.project.health;

import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.dailyupdate.entity.BlockerStatus;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.dto.ProjectHealthFactorDto;
import com.brick.project.health.dto.ProjectHealthRiskDto;
import com.brick.project.health.entity.ProjectHealthConfig;
import com.brick.project.health.entity.ProjectHealthSnapshot;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.entity.TaskSubtask;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
@RequiredArgsConstructor
public class ProjectHealthCalculator {

    public static final String CALCULATION_VERSION = "1.0";

    private final ProjectHealthRuleEngine ruleEngine;

    public CalculationResult calculate(
            Project project,
            List<Task> allTasks,
            Map<UUID, List<TaskSubtask>> subtasksByTaskId,
            List<ProjectMilestone> allMilestones,
            List<DailyUpdateBlocker> allBlockers,
            List<DailyUpdate> dailyUpdates,
            List<TimeEntry> timeEntries,
            ProjectHealthConfig config,
            ProjectHealthSnapshot previousSnapshot,
            LocalDate today) {
        return calculate(project, allTasks, subtasksByTaskId, allMilestones, allBlockers,
                dailyUpdates, timeEntries, config, previousSnapshot, today, false, true);
    }

    public CalculationResult calculate(
            Project project,
            List<Task> allTasks,
            Map<UUID, List<TaskSubtask>> subtasksByTaskId,
            List<ProjectMilestone> allMilestones,
            List<DailyUpdateBlocker> allBlockers,
            List<DailyUpdate> dailyUpdates,
            List<TimeEntry> timeEntries,
            ProjectHealthConfig config,
            ProjectHealthSnapshot previousSnapshot,
            LocalDate today,
            boolean isPersonal,
            boolean includeCheckins) {

        LocalDate refDate = today != null ? today : LocalDate.now(ZoneOffset.UTC);
        ProjectHealthConfig cfg = config != null ? config : ProjectHealthConfig.builder().build();

        List<Task> tasks = allTasks != null ? allTasks : List.of();
        List<Task> eligibleTasks = tasks.stream()
                .filter(t -> t != null && t.getStatus() != TaskStatus.CANCELLED)
                .toList();

        int completedTasksCount = (int) eligibleTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        int inProgressTasksCount = (int) eligibleTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS || t.getStatus() == TaskStatus.IN_REVIEW)
                .count();
        int blockedTasksCount = (int) eligibleTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.BLOCKED || t.isBlocked())
                .count();
        int notStartedTasksCount = (int) eligibleTasks.stream().filter(t -> t.getStatus() == TaskStatus.TODO).count();

        // Special operational project statuses: ON_HOLD, COMPLETED, CANCELLED
        ProjectStatus pStatus = project.getStatus() != null ? project.getStatus() : ProjectStatus.ACTIVE;
        if (pStatus == ProjectStatus.ON_HOLD) {
            int preservedScore = previousSnapshot != null ? previousSnapshot.getHealthScore() : 0;
            return buildSpecialStatusResult(project, eligibleTasks.size(), completedTasksCount, inProgressTasksCount,
                    blockedTasksCount, notStartedTasksCount, preservedScore,
                    ProjectHealthRuleEngine.STATUS_PAUSED,
                    "Project is paused",
                    "Project is currently On Hold. Delivery risk scoring is paused until resumed.",
                    List.of("Project operational status is On Hold (Paused)."),
                    List.of("Resume the project when ready to continue delivery."));
        }
        if (pStatus == ProjectStatus.COMPLETED) {
            int preservedScore = previousSnapshot != null && previousSnapshot.getHealthScore() > 0
                    ? previousSnapshot.getHealthScore()
                    : 100;
            return buildSpecialStatusResult(project, eligibleTasks.size(), completedTasksCount, inProgressTasksCount,
                    0, notStartedTasksCount, preservedScore,
                    ProjectHealthRuleEngine.STATUS_COMPLETED,
                    "Project completed",
                    "All project deliverables are marked completed.",
                    List.of("Project is marked Completed."),
                    List.of());
        }
        if (pStatus == ProjectStatus.CANCELLED) {
            int preservedScore = previousSnapshot != null ? previousSnapshot.getHealthScore() : 0;
            return buildSpecialStatusResult(project, eligibleTasks.size(), completedTasksCount, inProgressTasksCount,
                    0, notStartedTasksCount, preservedScore,
                    ProjectHealthRuleEngine.STATUS_CANCELLED,
                    "Project cancelled",
                    "Project has been cancelled and is excluded from active health monitoring.",
                    List.of("Project operational status is Cancelled."),
                    List.of());
        }

        // Essential data check: no eligible tasks -> INSUFFICIENT_DATA
        if (eligibleTasks.isEmpty()) {
            return CalculationResult.builder()
                    .healthScore(0)
                    .healthStatus(ProjectHealthRuleEngine.STATUS_INSUFFICIENT_DATA)
                    .summaryHeading("Insufficient data")
                    .summaryDescription("Add tasks to this project to calculate automatic health.")
                    .missingDataReason("No active tasks found for this project.")
                    .totalTasksCount(0)
                    .completedTasksCount(0)
                    .inProgressTasksCount(0)
                    .blockedTasksCount(0)
                    .notStartedTasksCount(0)
                    .topReasons(List.of("No active tasks exist yet to evaluate project health."))
                    .recommendations(List.of("Create project tasks with due dates and milestones to enable health tracking."))
                    .factors(List.of())
                    .risks(List.of())
                    .build();
        }

        List<ProjectHealthRiskDto> risks = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        // A. Task Completion & Progress (25%)
        double weightedProgressSum = 0.0;
        double totalTaskWeight = 0.0;
        for (Task t : eligibleTasks) {
            double w = (t.getEstimatedHours() != null && t.getEstimatedHours() > 0) ? t.getEstimatedHours() : 1.0;
            double prog = computeTaskProgress(t, subtasksByTaskId.getOrDefault(t.getId(), List.of()));
            weightedProgressSum += w * prog;
            totalTaskWeight += w;
        }
        double taskCompletionPct = totalTaskWeight > 0 ? round1(weightedProgressSum / totalTaskWeight) : 0.0;
        double taskScore = clamp0100(taskCompletionPct);

        // B. Deadline & Schedule Performance (25%)
        boolean scheduleApplicable = project.getDueDate() != null;
        double expectedProgressPct = 0.0;
        double scheduleScore = 0.0;
        boolean deadlinePassedIncomplete = false;
        String scheduleSummary;
        if (!scheduleApplicable) {
            scheduleSummary = "No project deadline configured";
            risks.add(ProjectHealthRiskDto.builder()
                    .riskType("MISSING_DEADLINE")
                    .severity("LOW")
                    .sourceEntityType("PROJECT")
                    .sourceEntityId(project.getId())
                    .title("Project deadline is missing")
                    .description("Schedule performance cannot be evaluated because no project deadline is set.")
                    .recommendation("Set a target deadline on the project to track schedule variance.")
                    .status("OPEN")
                    .build());
            recommendations.add("Set a target project deadline to enable schedule performance tracking.");
        } else {
            LocalDate start = project.getStartDate() != null
                    ? project.getStartDate()
                    : (project.getCreatedAt() != null ? LocalDate.ofInstant(project.getCreatedAt(), ZoneOffset.UTC) : refDate);
            LocalDate due = project.getDueDate();
            if (refDate.isBefore(start)) {
                expectedProgressPct = 0.0;
                scheduleScore = 100.0;
                scheduleSummary = "Project starts on " + start;
            } else if (refDate.isAfter(due) && taskCompletionPct < 100.0) {
                expectedProgressPct = 100.0;
                scheduleScore = 0.0;
                deadlinePassedIncomplete = true;
                scheduleSummary = "Deadline (" + due + ") passed with " + round0(taskCompletionPct) + "% complete";
                risks.add(ProjectHealthRiskDto.builder()
                        .riskType("PROJECT_DEADLINE_PASSED")
                        .severity("CRITICAL")
                        .sourceEntityType("PROJECT")
                        .sourceEntityId(project.getId())
                        .title("Project deadline has passed")
                        .description("Project deadline " + due + " has passed while task completion is " + round0(taskCompletionPct) + "%.")
                        .recommendation("Revise the project deadline or escalate incomplete deliverables immediately.")
                        .status("OPEN")
                        .build());
                recommendations.add("Revise the project deadline or reprioritize remaining deliverables.");
            } else {
                long totalDays = Math.max(1L, ChronoUnit.DAYS.between(start, due));
                long elapsedDays = Math.max(0L, Math.min(totalDays, ChronoUnit.DAYS.between(start, refDate)));
                expectedProgressPct = round1((elapsedDays * 100.0) / totalDays);
                scheduleScore = ruleEngine.scoreScheduleRatio(taskCompletionPct, expectedProgressPct);
                double variance = taskCompletionPct - expectedProgressPct;
                scheduleSummary = variance >= 0
                        ? "On or ahead of schedule (" + round0(taskCompletionPct) + "% vs " + round0(expectedProgressPct) + "% expected)"
                        : Math.abs(round0(variance)) + " pts behind schedule (" + round0(taskCompletionPct) + "% vs " + round0(expectedProgressPct) + "% expected)";
                if (variance < -10.0) {
                    risks.add(ProjectHealthRiskDto.builder()
                            .riskType("SCHEDULE_SLIPPAGE")
                            .severity(variance < -25.0 ? "HIGH" : "MEDIUM")
                            .sourceEntityType("PROJECT")
                            .sourceEntityId(project.getId())
                            .title("Schedule slippage detected")
                            .description("Actual progress (" + round0(taskCompletionPct) + "%) is behind expected progress (" + round0(expectedProgressPct) + "%).")
                            .recommendation("Rebalance workload or adjust scope to recover schedule variance.")
                            .status("OPEN")
                            .build());
                    recommendations.add("Review task assignments to close the " + Math.abs(round0(variance)) + "% schedule gap.");
                }
            }
        }

        // C. Overdue Tasks (20%)
        double totalPriorityWeight = eligibleTasks.stream()
                .mapToDouble(t -> priorityWeight(t.getPriority()))
                .sum();
        List<Task> overdueTasks = eligibleTasks.stream()
                .filter(t -> t.getDueDate() != null
                        && t.getDueDate().isBefore(refDate)
                        && !t.getStatus().isCompleted()
                        && !t.isApprovedDueDateExtension())
                .toList();
        int overdueCount = overdueTasks.size();
        double overduePriorityWeight = 0.0;
        long maxDaysOverdue = 0L;
        boolean hasCriticalOverdueTask = false;
        for (Task ot : overdueTasks) {
            overduePriorityWeight += priorityWeight(ot.getPriority());
            long daysOverdue = Math.max(1L, ChronoUnit.DAYS.between(ot.getDueDate(), refDate));
            if (daysOverdue > maxDaysOverdue) {
                maxDaysOverdue = daysOverdue;
            }
            if (ot.getPriority() == TaskPriority.URGENT) {
                hasCriticalOverdueTask = true;
                risks.add(ProjectHealthRiskDto.builder()
                        .riskType("CRITICAL_TASK_OVERDUE")
                        .severity("CRITICAL")
                        .sourceEntityType("TASK")
                        .sourceEntityId(ot.getId())
                        .title("Critical task overdue: " + safeTitle(ot.getTitle()))
                        .description("Urgent task is " + daysOverdue + " day(s) past due date (" + ot.getDueDate() + ").")
                        .recommendation("Reassign or unblock '" + safeTitle(ot.getTitle()) + "' immediately.")
                        .status("OPEN")
                        .build());
                recommendations.add("Resolve or reassign overdue urgent task '" + safeTitle(ot.getTitle()) + "'.");
            } else if (ot.getPriority() == TaskPriority.HIGH) {
                risks.add(ProjectHealthRiskDto.builder()
                        .riskType("HIGH_TASK_OVERDUE")
                        .severity("HIGH")
                        .sourceEntityType("TASK")
                        .sourceEntityId(ot.getId())
                        .title("High-priority task overdue: " + safeTitle(ot.getTitle()))
                        .description("High-priority task is " + daysOverdue + " day(s) past due date (" + ot.getDueDate() + ").")
                        .recommendation("Follow up with task owner on '" + safeTitle(ot.getTitle()) + "'.")
                        .status("OPEN")
                        .build());
            }
        }
        double daysLatePenalty = overdueCount == 0 ? 0.0 : Math.min(30.0, maxDaysOverdue * 1.5);
        double overdueScore = ruleEngine.scoreOverdueWeighted(overduePriorityWeight, totalPriorityWeight, daysLatePenalty);
        if (overdueCount > 0 && recommendations.stream().noneMatch(r -> r.contains("overdue"))) {
            recommendations.add("Review " + overdueCount + " overdue task(s) and update due dates or owners.");
        }

        // D. Blockers & Dependencies (15%)
        List<DailyUpdateBlocker> openDailyBlockers = (allBlockers != null ? allBlockers : List.<DailyUpdateBlocker>of()).stream()
                .filter(b -> b != null && b.getStatus() != BlockerStatus.RESOLVED && b.getStatus() != BlockerStatus.CLOSED)
                .toList();
        Set<UUID> blockerTaskIds = new HashSet<>();
        int critBlockers = 0, highBlockers = 0, medBlockers = 0, lowBlockers = 0;
        for (DailyUpdateBlocker b : openDailyBlockers) {
            if (b.getRelatedTask() != null) blockerTaskIds.add(b.getRelatedTask().getId());
            BlockerSeverity sev = b.getSeverity() != null ? b.getSeverity() : BlockerSeverity.MEDIUM;
            switch (sev) {
                case CRITICAL -> critBlockers++;
                case HIGH -> highBlockers++;
                case MEDIUM -> medBlockers++;
                case LOW -> lowBlockers++;
            }
            risks.add(ProjectHealthRiskDto.builder()
                    .riskType("OPEN_BLOCKER")
                    .severity(sev.name())
                    .sourceEntityType("BLOCKER")
                    .sourceEntityId(b.getId())
                    .title(safeTitle(b.getTitle()))
                    .description(b.getDescription() != null && !b.getDescription().isBlank() ? b.getDescription() : "Active project blocker awaiting resolution.")
                    .recommendation("Resolve blocker '" + safeTitle(b.getTitle()) + "' with assigned owner.")
                    .status("OPEN")
                    .build());
        }
        int blockedTaskCountInFactorB = 0;
        int extraBlockedTasks = 0;
        for (Task bt : eligibleTasks) {
            if (bt.isBlocked() || bt.getStatus() == TaskStatus.BLOCKED) {
                blockedTaskCountInFactorB++;
                if (!blockerTaskIds.contains(bt.getId())) {
                    extraBlockedTasks++;
                    boolean isHighOrUrgent = bt.getPriority() == TaskPriority.URGENT || bt.getPriority() == TaskPriority.HIGH;
                    if (bt.getPriority() == TaskPriority.URGENT) critBlockers++;
                    else if (isHighOrUrgent) highBlockers++;
                    else medBlockers++;
                    risks.add(ProjectHealthRiskDto.builder()
                            .riskType("BLOCKED_TASK")
                            .severity(bt.getPriority() == TaskPriority.URGENT ? "CRITICAL" : (isHighOrUrgent ? "HIGH" : "MEDIUM"))
                            .sourceEntityType("TASK")
                            .sourceEntityId(bt.getId())
                            .title("Blocked task: " + safeTitle(bt.getTitle()))
                            .description(bt.getBlockerReason() != null && !bt.getBlockerReason().isBlank() ? bt.getBlockerReason() : "Task is marked as blocked.")
                            .recommendation("Unblock task '" + safeTitle(bt.getTitle()) + "'.")
                            .status("OPEN")
                            .build());
                }
            }
        }
        int openBlockersCount = openDailyBlockers.size() + extraBlockedTasks;
        double blockedTaskShare = (double) blockedTaskCountInFactorB / eligibleTasks.size();
        double blockerScore = ruleEngine.scoreBlockers(openBlockersCount, critBlockers, highBlockers, medBlockers, lowBlockers, blockedTaskShare);
        if (openBlockersCount > 0) {
            recommendations.add("Review and resolve " + openBlockersCount + " open blocker(s) impacting project flow.");
        }

        // E. Milestone Performance (10%)
        List<ProjectMilestone> milestones = allMilestones != null ? allMilestones : List.of();
        boolean milestonesApplicable = !milestones.isEmpty();
        double milestoneScore = 0.0;
        boolean hasCriticalOverdueMilestone = false;
        String milestoneSummary;
        if (!milestonesApplicable) {
            milestoneSummary = "No milestones configured (reweighted)";
        } else {
            double mWeightedSum = 0.0;
            double mTotalWeight = 0.0;
            int overdueMilestones = 0;
            for (ProjectMilestone m : milestones) {
                double baseWeight = (m.getWeight() != null && m.getWeight() > 0) ? m.getWeight() : 1.0;
                double priorityMultiplier = "CRITICAL".equalsIgnoreCase(m.getPriority()) ? 2.0
                        : ("HIGH".equalsIgnoreCase(m.getPriority()) ? 1.5 : 1.0);
                double w = baseWeight * priorityMultiplier;
                boolean isOverdue = m.getStatus() != MilestoneStatus.COMPLETED
                        && m.getDueDate() != null
                        && m.getDueDate().isBefore(refDate);
                double mScore;
                if (!isOverdue) {
                    mScore = 100.0;
                } else {
                    overdueMilestones++;
                    long daysLate = Math.max(1L, ChronoUnit.DAYS.between(m.getDueDate(), refDate));
                    mScore = Math.max(0.0, 100.0 - daysLate * 5.0);
                    if ("CRITICAL".equalsIgnoreCase(m.getPriority())) {
                        hasCriticalOverdueMilestone = true;
                    }
                    risks.add(ProjectHealthRiskDto.builder()
                            .riskType("MILESTONE_OVERDUE")
                            .severity("CRITICAL".equalsIgnoreCase(m.getPriority()) ? "CRITICAL" : "HIGH")
                            .sourceEntityType("MILESTONE")
                            .sourceEntityId(m.getId())
                            .title("Overdue milestone: " + safeTitle(m.getName()))
                            .description("Milestone due date " + m.getDueDate() + " has passed (" + daysLate + " day(s) late).")
                            .recommendation("Review milestone '" + safeTitle(m.getName()) + "' and unblock linked tasks.")
                            .status("OPEN")
                            .build());
                }
                mWeightedSum += w * mScore;
                mTotalWeight += w;
            }
            milestoneScore = clamp0100(mTotalWeight > 0 ? (mWeightedSum / mTotalWeight) : 100.0);
            milestoneSummary = overdueMilestones > 0
                    ? overdueMilestones + " overdue milestone(s)"
                    : "All milestones on schedule (" + milestones.size() + " total)";
        }

        // F. Team Activity & Updates (5%) — always exclude personal_checkin rows from org health,
        // and for PERSONAL, count check-ins only when enabled
        List<DailyUpdate> nonNullUpdates = dailyUpdates != null ? dailyUpdates : List.of();
        List<DailyUpdate> effectiveUpdates = (isPersonal && !includeCheckins)
                ? List.of()
                : nonNullUpdates.stream()
                        .filter(du -> isPersonal || !du.isPersonalCheckin())
                        .toList();
        Instant lastActivity = findLatestMeaningfulActivity(eligibleTasks, allBlockers, effectiveUpdates, timeEntries);
        long daysInactive = lastActivity != null
                ? Math.max(0L, ChronoUnit.DAYS.between(LocalDate.ofInstant(lastActivity, ZoneOffset.UTC), refDate))
                : 999L;
        int recentEvents = countRecentMeaningfulEvents(eligibleTasks, allBlockers, effectiveUpdates, timeEntries, refDate);
        long expectedEvents = Math.max(1L, Math.min(eligibleTasks.size(), 5L));
        double activityScore = clamp0100((recentEvents * 100.0) / expectedEvents);
        String activitySummary;
        if (daysInactive <= cfg.getInactivityWarningDays()) {
            activitySummary = recentEvents + " meaningful event(s) in last 7 days (last " + daysInactive + "d ago)";
        } else if (daysInactive <= cfg.getInactivityRiskDays()) {
            activitySummary = "No meaningful updates for " + daysInactive + " days (" + recentEvents + " event(s) in 7d)";
        } else if (daysInactive <= cfg.getInactivityCriticalDays()) {
            activitySummary = "Low activity (" + daysInactive + " days since last update)";
            risks.add(ProjectHealthRiskDto.builder()
                    .riskType("TEAM_INACTIVITY")
                    .severity("MEDIUM")
                    .sourceEntityType("ACTIVITY")
                    .sourceEntityId(project.getId())
                    .title("Reduced team activity")
                    .description("No meaningful task, blocker, or daily update activity for " + daysInactive + " days.")
                    .recommendation("Request a progress update from the Team Lead and task owners.")
                    .status("OPEN")
                    .build());
        } else {
            activitySummary = lastActivity == null ? "No recorded project activity yet" : "Critical inactivity (" + daysInactive + " days)";
            risks.add(ProjectHealthRiskDto.builder()
                    .riskType("TEAM_INACTIVITY")
                    .severity("HIGH")
                    .sourceEntityType("ACTIVITY")
                    .sourceEntityId(project.getId())
                    .title("Critical project inactivity")
                    .description(lastActivity == null
                            ? "No task, daily update, or work-log activity recorded for this project."
                            : "No meaningful project updates recorded for " + daysInactive + " days.")
                    .recommendation("Request an immediate status check-in from the Team Lead.")
                    .status("OPEN")
                    .build());
            recommendations.add("Request an update from task owners due to project inactivity.");
        }

        // Build factors & apply proportional reweighting for non-applicable factors
        List<ProjectHealthFactorDto> factors = new ArrayList<>();
        factors.add(ProjectHealthFactorDto.builder()
                .key("TASK_PROGRESS").label("Task completion & progress")
                .configuredWeight(cfg.getTaskWeight()).applicable(true).score(round1(taskScore))
                .summary(round0(taskCompletionPct) + "% effort-weighted task completion")
                .build());
        factors.add(ProjectHealthFactorDto.builder()
                .key("SCHEDULE").label("Deadline & schedule performance")
                .configuredWeight(cfg.getScheduleWeight()).applicable(scheduleApplicable).score(round1(scheduleScore))
                .summary(scheduleSummary)
                .build());
        factors.add(ProjectHealthFactorDto.builder()
                .key("OVERDUE").label("Overdue tasks")
                .configuredWeight(cfg.getOverdueWeight()).applicable(true).score(round1(overdueScore))
                .summary(overdueCount + " overdue of " + eligibleTasks.size() + " eligible tasks")
                .build());
        factors.add(ProjectHealthFactorDto.builder()
                .key("BLOCKERS").label("Blockers & dependencies")
                .configuredWeight(cfg.getBlockerWeight()).applicable(true).score(round1(blockerScore))
                .summary(openBlockersCount + " open blocker(s)")
                .build());
        factors.add(ProjectHealthFactorDto.builder()
                .key("MILESTONES").label("Milestone performance")
                .configuredWeight(cfg.getMilestoneWeight()).applicable(milestonesApplicable).score(round1(milestoneScore))
                .summary(milestoneSummary)
                .build());
        factors.add(ProjectHealthFactorDto.builder()
                .key("ACTIVITY").label("Team activity & updates")
                .configuredWeight(cfg.getActivityWeight()).applicable(true).score(round1(activityScore))
                .summary(activitySummary)
                .build());

        int applicableWeightSum = factors.stream()
                .filter(ProjectHealthFactorDto::isApplicable)
                .mapToInt(ProjectHealthFactorDto::getConfiguredWeight)
                .sum();

        double weightedTotal = 0.0;
        for (ProjectHealthFactorDto f : factors) {
            if (f.isApplicable() && applicableWeightSum > 0) {
                double eff = (f.getConfiguredWeight() * 100.0) / applicableWeightSum;
                f.setEffectiveWeight(round1(eff));
                weightedTotal += f.getScore() * (eff / 100.0);
            } else {
                f.setEffectiveWeight(0.0);
            }
        }

        int finalScore = (int) Math.max(0, Math.min(100, Math.round(weightedTotal)));
        String baseStatus = ruleEngine.baseStatusFromScore(finalScore);
        ProjectHealthRuleEngine.OverrideResult override = ruleEngine.applyRiskOverrides(
                baseStatus,
                critBlockers > 0,
                deadlinePassedIncomplete,
                hasCriticalOverdueTask,
                hasCriticalOverdueMilestone,
                risks);

        List<String> topReasons = buildTopReasons(override, risks, taskCompletionPct, scheduleSummary, overdueCount, openBlockersCount);
        String heading = switch (override.finalStatus()) {
            case ProjectHealthRuleEngine.STATUS_CRITICAL -> "Critical delivery risk";
            case ProjectHealthRuleEngine.STATUS_AT_RISK -> "Attention required";
            default -> "Healthy";
        };
        String desc = topReasons.isEmpty() ? "No major schedule or delivery risks detected." : topReasons.get(0);

        return CalculationResult.builder()
                .healthScore(finalScore)
                .healthStatus(override.finalStatus())
                .summaryHeading(heading)
                .summaryDescription(desc)
                .overrideApplied(override.overrideApplied())
                .overrideReason(override.overrideReason())
                .taskScore(round1(taskScore))
                .scheduleScore(round1(scheduleScore))
                .overdueScore(round1(overdueScore))
                .blockerScore(round1(blockerScore))
                .milestoneScore(round1(milestoneScore))
                .activityScore(round1(activityScore))
                .taskCompletionPct(taskCompletionPct)
                .schedulePerformancePct(round1(scheduleScore))
                .expectedProgressPct(expectedProgressPct)
                .openBlockersCount(openBlockersCount)
                .overdueTasksCount(overdueCount)
                .totalTasksCount(eligibleTasks.size())
                .completedTasksCount(completedTasksCount)
                .inProgressTasksCount(inProgressTasksCount)
                .blockedTasksCount(blockedTasksCount)
                .notStartedTasksCount(notStartedTasksCount)
                .topReasons(topReasons.stream().limit(3).toList())
                .recommendations(recommendations.stream().distinct().limit(5).toList())
                .factors(factors)
                .risks(risks)
                .build();
    }

    private double computeTaskProgress(Task t, List<TaskSubtask> subtasks) {
        return switch (t.getStatus()) {
            case COMPLETED -> 100.0;
            case IN_REVIEW -> 90.0;
            case IN_PROGRESS -> {
                if (t.getProgressPercent() != null) {
                    yield clamp0100(t.getProgressPercent());
                }
                if (subtasks != null && !subtasks.isEmpty()) {
                    long done = subtasks.stream().filter(TaskSubtask::isCompleted).count();
                    yield (done * 100.0) / subtasks.size();
                }
                yield 50.0;
            }
            case BLOCKED -> t.getProgressPercent() != null ? clamp0100(t.getProgressPercent()) : 25.0;
            case TODO, CANCELLED -> 0.0;
        };
    }

    private Instant findLatestMeaningfulActivity(
            List<Task> tasks,
            List<DailyUpdateBlocker> blockers,
            List<DailyUpdate> updates,
            List<TimeEntry> timeEntries) {
        Instant latest = null;
        for (Task t : tasks) {
            latest = maxInstant(latest, t.getCompletedAt());
            latest = maxInstant(latest, t.getUpdatedAt());
        }
        if (blockers != null) {
            for (DailyUpdateBlocker b : blockers) {
                latest = maxInstant(latest, b.getUpdatedAt());
                latest = maxInstant(latest, b.getCreatedAt());
            }
        }
        if (updates != null) {
            for (DailyUpdate du : updates) {
                latest = maxInstant(latest, du.getSubmittedAt());
                if (du.getUpdateDate() != null) {
                    latest = maxInstant(latest, du.getUpdateDate().atStartOfDay(ZoneOffset.UTC).toInstant());
                }
            }
        }
        if (timeEntries != null) {
            for (TimeEntry te : timeEntries) {
                if (te.getEntryDate() != null) {
                    latest = maxInstant(latest, te.getEntryDate().atStartOfDay(ZoneOffset.UTC).toInstant());
                }
            }
        }
        return latest;
    }

    private List<String> buildTopReasons(
            ProjectHealthRuleEngine.OverrideResult override,
            List<ProjectHealthRiskDto> risks,
            double taskCompletionPct,
            String scheduleSummary,
            int overdueCount,
            int openBlockersCount) {
        List<String> reasons = new ArrayList<>();
        if (override.overrideApplied() && override.overrideReason() != null && !override.overrideReason().isBlank()) {
            reasons.add(override.overrideReason());
        }
        risks.stream()
                .sorted(Comparator.comparingInt(r -> severityRank(r.getSeverity())))
                .map(ProjectHealthRiskDto::getTitle)
                .forEach(t -> {
                    if (!reasons.contains(t)) reasons.add(t);
                });
        if (reasons.isEmpty()) {
            reasons.add("No major schedule or delivery risks detected.");
            reasons.add(round0(taskCompletionPct) + "% effort-weighted task completion.");
            if (scheduleSummary != null && !scheduleSummary.isBlank()) {
                reasons.add(scheduleSummary + ".");
            }
        }
        return reasons;
    }

    private int severityRank(String severity) {
        if ("CRITICAL".equalsIgnoreCase(severity)) return 0;
        if ("HIGH".equalsIgnoreCase(severity)) return 1;
        if ("MEDIUM".equalsIgnoreCase(severity)) return 2;
        return 3;
    }

    private CalculationResult buildSpecialStatusResult(
            Project project,
            int totalTasks,
            int completed,
            int inProgress,
            int blocked,
            int notStarted,
            int score,
            String healthStatus,
            String heading,
            String desc,
            List<String> reasons,
            List<String> recs) {
        return CalculationResult.builder()
                .healthScore(score)
                .healthStatus(healthStatus)
                .summaryHeading(heading)
                .summaryDescription(desc)
                .totalTasksCount(totalTasks)
                .completedTasksCount(completed)
                .inProgressTasksCount(inProgress)
                .blockedTasksCount(blocked)
                .notStartedTasksCount(notStarted)
                .taskCompletionPct(totalTasks > 0 ? round1((completed * 100.0) / totalTasks) : 0.0)
                .topReasons(reasons)
                .recommendations(recs)
                .factors(List.of())
                .risks(List.of())
                .build();
    }

    private static Instant maxInstant(Instant a, Instant b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.isAfter(a) ? b : a;
    }

    private static double priorityWeight(TaskPriority priority) {
        if (priority == null) return 2.0;
        return switch (priority) {
            case URGENT -> 5.0;
            case HIGH -> 3.0;
            case MEDIUM -> 2.0;
            case LOW -> 1.0;
        };
    }

    private int countRecentMeaningfulEvents(
            List<Task> tasks,
            List<DailyUpdateBlocker> blockers,
            List<DailyUpdate> updates,
            List<TimeEntry> timeEntries,
            LocalDate refDate) {
        LocalDate windowStartDate = refDate.minusDays(7);
        Instant windowStartInstant = windowStartDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        int count = 0;
        for (Task t : tasks) {
            Instant ts = maxInstant(t.getCompletedAt(), t.getUpdatedAt());
            if (ts != null && !ts.isBefore(windowStartInstant)) {
                count++;
            }
        }
        if (blockers != null) {
            for (DailyUpdateBlocker b : blockers) {
                Instant ts = maxInstant(b.getUpdatedAt(), b.getCreatedAt());
                if (ts != null && !ts.isBefore(windowStartInstant)) {
                    count++;
                }
            }
        }
        if (updates != null) {
            for (DailyUpdate du : updates) {
                if ((du.getSubmittedAt() != null && !du.getSubmittedAt().isBefore(windowStartInstant))
                        || (du.getUpdateDate() != null && !du.getUpdateDate().isBefore(windowStartDate))) {
                    count++;
                }
            }
        }
        if (timeEntries != null) {
            for (TimeEntry te : timeEntries) {
                if (te.getEntryDate() != null && !te.getEntryDate().isBefore(windowStartDate)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static double clamp0100(double v) {
        return Math.max(0.0, Math.min(100.0, v));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static long round0(double v) {
        return Math.round(v);
    }

    private static String safeTitle(String s) {
        return s != null && !s.isBlank() ? s.trim() : "Untitled";
    }

    @lombok.Data
    @lombok.Builder
    public static class CalculationResult {
        private int healthScore;
        private String healthStatus;
        private String summaryHeading;
        private String summaryDescription;
        private String missingDataReason;
        private boolean overrideApplied;
        private String overrideReason;
        private double taskScore;
        private double scheduleScore;
        private double overdueScore;
        private double blockerScore;
        private double milestoneScore;
        private double activityScore;
        private double taskCompletionPct;
        private double schedulePerformancePct;
        private double expectedProgressPct;
        private int openBlockersCount;
        private int overdueTasksCount;
        private int totalTasksCount;
        private int completedTasksCount;
        private int inProgressTasksCount;
        private int blockedTasksCount;
        private int notStartedTasksCount;
        private List<String> topReasons;
        private List<String> recommendations;
        private List<ProjectHealthFactorDto> factors;
        private List<ProjectHealthRiskDto> risks;
    }
}
