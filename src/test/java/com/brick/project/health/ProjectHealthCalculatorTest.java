package com.brick.project.health;

import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.dailyupdate.entity.BlockerStatus;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.entity.ProjectHealthConfig;
import com.brick.project.health.entity.ProjectHealthSnapshot;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ProjectHealthCalculatorTest {

    private ProjectHealthRuleEngine ruleEngine;
    private ProjectHealthCalculator calculator;
    private Organization org;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        ruleEngine = new ProjectHealthRuleEngine();
        calculator = new ProjectHealthCalculator(ruleEngine);
        org = Organization.builder().id(UUID.randomUUID()).name("Test Org").build();
        today = LocalDate.of(2026, 12, 14);
    }

    private Project baseProject(ProjectStatus status, LocalDate start, LocalDate due) {
        return Project.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .name("Health Project")
                .status(status)
                .startDate(start)
                .dueDate(due)
                .build();
    }

    private Task task(TaskStatus status, TaskPriority priority, LocalDate due, Double estHours, Instant updatedAt) {
        return Task.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .title("Task " + status)
                .status(status)
                .priority(priority)
                .dueDate(due)
                .estimatedHours(estHours)
                .updatedAt(updatedAt)
                .completedAt(status == TaskStatus.COMPLETED ? updatedAt : null)
                .build();
    }

    @Test
    void test1_allTasksCompleted_healthy() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(
                task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.HIGH, today.plusDays(5), 20.0, Instant.now())
        );
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(100, res.getHealthScore());
        assertEquals("ON_TRACK", res.getHealthStatus());
        assertEquals(100.0, res.getTaskCompletionPct());
    }

    @Test
    void test2_noTasks_insufficientData() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(5), today.plusDays(10));
        var res = calculator.calculate(p, List.of(), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals("INSUFFICIENT_DATA", res.getHealthStatus());
        assertNotNull(res.getMissingDataReason());
    }

    @Test
    void test3_noDeadline_reweightsAndFlagsMissingSchedule() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(5), null);
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, null, 5.0, Instant.now()));
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        var sched = res.getFactors().stream().filter(f -> "SCHEDULE".equals(f.getKey())).findFirst().orElseThrow();
        assertFalse(sched.isApplicable());
        assertEquals(0.0, sched.getEffectiveWeight());
        assertTrue(res.getRisks().stream().anyMatch(r -> "MISSING_DEADLINE".equals(r.getRiskType())));
    }

    @Test
    void test4_overdueTasks_lowersOverdueScore() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(
                task(TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, today.minusDays(3), 10.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now())
        );
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(1, res.getOverdueTasksCount());
        assertTrue(res.getOverdueScore() < 100.0);
    }

    @Test
    void test5_criticalOverdueTask_triggersAtLeastAtRiskOverride() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(20));
        List<Task> tasks = List.of(
                task(TaskStatus.TODO, TaskPriority.URGENT, today.minusDays(2), 1.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.LOW, today.plusDays(5), 10.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.LOW, today.plusDays(5), 10.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.LOW, today.plusDays(5), 10.0, Instant.now()),
                task(TaskStatus.COMPLETED, TaskPriority.LOW, today.plusDays(5), 10.0, Instant.now())
        );
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertTrue(res.isOverrideApplied());
        assertNotEquals("ON_TRACK", res.getHealthStatus());
    }

    @Test
    void test6_criticalUnresolvedBlocker_triggersCriticalOverrideWithoutAlteringScore() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()));
        DailyUpdateBlocker blocker = DailyUpdateBlocker.builder()
                .id(UUID.randomUUID()).organization(org).project(p).title("Prod DB Down")
                .severity(BlockerSeverity.CRITICAL).status(BlockerStatus.REPORTED).createdAt(Instant.now()).build();
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(blocker), List.of(), List.of(), null, null, today);
        assertEquals(1, res.getOpenBlockersCount());
        assertEquals("CRITICAL", res.getHealthStatus());
        assertTrue(res.isOverrideApplied());
        assertTrue(res.getHealthScore() >= 80); // score preserved, status overridden
    }

    @Test
    void test7_resolvedBlocker_notCountedAsOpen() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()));
        DailyUpdateBlocker blocker = DailyUpdateBlocker.builder()
                .id(UUID.randomUUID()).organization(org).project(p).title("Fixed Blocker")
                .severity(BlockerSeverity.CRITICAL).status(BlockerStatus.RESOLVED).resolvedAt(Instant.now()).build();
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(blocker), List.of(), List.of(), null, null, today);
        assertEquals(0, res.getOpenBlockersCount());
        assertEquals(100.0, res.getBlockerScore());
        assertEquals("ON_TRACK", res.getHealthStatus());
    }

    @Test
    void test8_overdueMilestone_penalizesMilestoneScore() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()));
        ProjectMilestone m = ProjectMilestone.builder()
                .id(UUID.randomUUID()).organization(org).project(p).name("M1")
                .status(MilestoneStatus.CURRENT).priority("CRITICAL").dueDate(today.minusDays(12)).weight(1.0).build();
        var res = calculator.calculate(p, tasks, Map.of(), List.of(m), List.of(), List.of(), List.of(), null, null, today);
        assertTrue(res.getMilestoneScore() < 50.0);
        assertTrue(res.getRisks().stream().anyMatch(r -> "MILESTONE_OVERDUE".equals(r.getRiskType())));
    }

    @Test
    void test9_noMilestones_reweightsWithoutPenalty() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()));
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        var msFactor = res.getFactors().stream().filter(f -> "MILESTONES".equals(f.getKey())).findFirst().orElseThrow();
        assertFalse(msFactor.isApplicable());
        assertEquals(100, res.getHealthScore());
    }

    @Test
    void test10_cancelledTasksExcluded() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(
                task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(2), 10.0, Instant.now()),
                task(TaskStatus.CANCELLED, TaskPriority.URGENT, today.minusDays(5), 50.0, Instant.now())
        );
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(1, res.getTotalTasksCount());
        assertEquals(0, res.getOverdueTasksCount());
        assertEquals(100, res.getHealthScore());
    }

    @Test
    void test11_completedAfterDueDate_notOverdue() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        List<Task> tasks = List.of(
                task(TaskStatus.COMPLETED, TaskPriority.HIGH, today.minusDays(4), 10.0, Instant.now())
        );
        var res = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(0, res.getOverdueTasksCount());
        assertEquals(100.0, res.getOverdueScore());
    }

    @Test
    void test12_approvedDueDateExtension_notOverdue() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        Task t = task(TaskStatus.IN_PROGRESS, TaskPriority.HIGH, today.minusDays(2), 10.0, Instant.now());
        t.setApprovedDueDateExtension(true);
        var res = calculator.calculate(p, List.of(t), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(0, res.getOverdueTasksCount());
    }

    @Test
    void test13_14_15_16_specialProjectStatusesAndReopened() {
        List<Task> tasks = List.of(task(TaskStatus.TODO, TaskPriority.URGENT, today.minusDays(5), 10.0, Instant.now()));
        ProjectHealthSnapshot prev = ProjectHealthSnapshot.builder().healthScore(74).healthStatus("AT_RISK").build();

        var paused = calculator.calculate(baseProject(ProjectStatus.ON_HOLD, today.minusDays(10), today.plusDays(5)),
                tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, prev, today);
        assertEquals("PAUSED", paused.getHealthStatus());
        assertEquals(74, paused.getHealthScore());

        var completed = calculator.calculate(baseProject(ProjectStatus.COMPLETED, today.minusDays(10), today.minusDays(1)),
                tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, prev, today);
        assertEquals("COMPLETED", completed.getHealthStatus());

        var cancelled = calculator.calculate(baseProject(ProjectStatus.CANCELLED, today.minusDays(10), today.plusDays(5)),
                tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, prev, today);
        assertEquals("CANCELLED", cancelled.getHealthStatus());

        // Reopened -> ACTIVE recalculates live risks
        var reopened = calculator.calculate(baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(5)),
                tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, prev, today);
        assertNotEquals("PAUSED", reopened.getHealthStatus());
        assertEquals(1, reopened.getOverdueTasksCount());
    }

    @Test
    void test17_18_noActivityAndMissingTimeLogs() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(20), today.plusDays(20));
        Instant stale = today.minusDays(16).atStartOfDay().toInstant(java.time.ZoneOffset.UTC);
        List<Task> tasks = List.of(task(TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, today.plusDays(10), 10.0, stale));

        // 17. No meaningful activity in last 7 days -> 0.0
        var inactive = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(0.0, inactive.getActivityScore());

        // 18. Missing time logs, but recent DailyUpdate exists -> healthy activity
        DailyUpdate du = DailyUpdate.builder().id(UUID.randomUUID()).organization(org).project(p)
                .updateDate(today).submittedAt(Instant.now()).build();
        var activeWithoutTimeLogs = calculator.calculate(p, tasks, Map.of(), List.of(), List.of(), List.of(du), List.of(), null, null, today);
        assertEquals(100.0, activeWithoutTimeLogs.getActivityScore());
    }

    @Test
    void test24_25_thresholdBoundariesAndConfigValidation() {
        assertEquals("ON_TRACK", ruleEngine.baseStatusFromScore(80));
        assertEquals("AT_RISK", ruleEngine.baseStatusFromScore(79));
        assertEquals("AT_RISK", ruleEngine.baseStatusFromScore(60));
        assertEquals("CRITICAL", ruleEngine.baseStatusFromScore(59));

        ProjectHealthConfig badCfg = ProjectHealthConfig.builder()
                .taskWeight(50).scheduleWeight(50).overdueWeight(10).blockerWeight(0).milestoneWeight(0).activityWeight(0)
                .build();
        assertThrows(IllegalArgumentException.class, badCfg::preSave);
    }

    @Test
    void test26_scheduleRatioFormula_andDeadlinePassedOverride() {
        // 10 of 20 days elapsed -> 50% expected; 40% effort-weighted progress -> D = 80.0
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        Task done = task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(5), 4.0, Instant.now());
        Task todo = task(TaskStatus.TODO, TaskPriority.MEDIUM, today.plusDays(5), 6.0, Instant.now());
        var res = calculator.calculate(p, List.of(done, todo), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(40.0, res.getTaskScore());
        assertEquals(80.0, res.getScheduleScore());

        // Deadline passed while incomplete -> D = 0.0 and CRITICAL override
        Project pastDue = baseProject(ProjectStatus.ACTIVE, today.minusDays(20), today.minusDays(1));
        Task mostlyDone = task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(5), 8.0, Instant.now());
        Task smallTodo = task(TaskStatus.TODO, TaskPriority.MEDIUM, today.plusDays(5), 2.0, Instant.now());
        var pastRes = calculator.calculate(pastDue, List.of(mostlyDone, smallTodo), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(0.0, pastRes.getScheduleScore());
        assertTrue(pastRes.isOverrideApplied());
        assertEquals("CRITICAL", pastRes.getHealthStatus());
    }

    @Test
    void test27_priorityWeightedOverdue_andBlockedTaskShare() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(10), today.plusDays(10));
        Task urgentOverdue = task(TaskStatus.IN_PROGRESS, TaskPriority.URGENT, today.minusDays(2), 5.0, Instant.now());
        Task lowOnTime = task(TaskStatus.IN_PROGRESS, TaskPriority.LOW, today.plusDays(5), 5.0, Instant.now());
        var urgentRes = calculator.calculate(p, List.of(urgentOverdue, lowOnTime), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);

        Task lowOverdue = task(TaskStatus.IN_PROGRESS, TaskPriority.LOW, today.minusDays(2), 5.0, Instant.now());
        Task urgentOnTime = task(TaskStatus.IN_PROGRESS, TaskPriority.URGENT, today.plusDays(5), 5.0, Instant.now());
        var lowRes = calculator.calculate(p, List.of(lowOverdue, urgentOnTime), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);

        assertTrue(urgentRes.getOverdueScore() < lowRes.getOverdueScore());

        Task blockedTask = task(TaskStatus.BLOCKED, TaskPriority.MEDIUM, today.plusDays(5), 5.0, Instant.now());
        var blockedRes = calculator.calculate(p, List.of(blockedTask, lowOnTime), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertTrue(blockedRes.getBlockerScore() < 100.0);
    }

    @Test
    void test28_upcomingMilestoneOnTrack_scores100_andCriticalOverdueOverride() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(5), today.plusDays(15));
        List<Task> tasks = List.of(task(TaskStatus.COMPLETED, TaskPriority.MEDIUM, today.plusDays(5), 5.0, Instant.now()));
        ProjectMilestone upcoming = ProjectMilestone.builder()
                .id(UUID.randomUUID()).organization(org).project(p).name("M-Upcoming")
                .status(MilestoneStatus.UPCOMING).priority("HIGH").dueDate(today.plusDays(10)).weight(1.0).build();
        var onTrackRes = calculator.calculate(p, tasks, Map.of(), List.of(upcoming), List.of(), List.of(), List.of(), null, null, today);
        assertEquals(100.0, onTrackRes.getMilestoneScore());
        assertEquals("ON_TRACK", onTrackRes.getHealthStatus());

        ProjectMilestone criticalOverdue = ProjectMilestone.builder()
                .id(UUID.randomUUID()).organization(org).project(p).name("M-Crit")
                .status(MilestoneStatus.CURRENT).priority("CRITICAL").dueDate(today.minusDays(3)).weight(1.0).build();
        var critRes = calculator.calculate(p, tasks, Map.of(), List.of(criticalOverdue), List.of(), List.of(), List.of(), null, null, today);
        assertTrue(critRes.isOverrideApplied());
        assertNotEquals("ON_TRACK", critRes.getHealthStatus());
    }

    @Test
    void test29_zeroTasks_returnsInsufficientData() {
        Project p = baseProject(ProjectStatus.ACTIVE, today.minusDays(5), today.plusDays(10));
        var res = calculator.calculate(p, List.of(), Map.of(), List.of(), List.of(), List.of(), List.of(), null, null, today);
        assertEquals("INSUFFICIENT_DATA", res.getHealthStatus());
    }
}
