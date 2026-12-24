package com.brick.project.health;

import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.dto.ProjectHealthFactorDto;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectHealthSoloAdjustmentTest {

    private final ProjectHealthCalculator calculator = new ProjectHealthCalculator(new ProjectHealthRuleEngine());
    private final LocalDate today = LocalDate.of(2026, 6, 15);

    private Project baseProject(LocalDate dueDate) {
        return Project.builder()
                .id(UUID.randomUUID())
                .name("Health Test Project")
                .status(ProjectStatus.ACTIVE)
                .startDate(today.minusDays(10))
                .dueDate(dueDate)
                .build();
    }

    private Task task(TaskStatus status, Instant updatedAt, LocalDate dueDate) {
        return Task.builder()
                .id(UUID.randomUUID())
                .title("Task " + status)
                .status(status)
                .priority(TaskPriority.MEDIUM)
                .dueDate(dueDate)
                .updatedAt(updatedAt)
                .completedAt(status == TaskStatus.COMPLETED ? updatedAt : null)
                .build();
    }

    @Test
    @DisplayName("No active tasks yields INSUFFICIENT_DATA")
    void noActiveTasksReturnsInsufficientData() {
        var res = calculator.calculate(baseProject(today.plusDays(10)), List.of(), Map.of(), List.of(),
                List.of(), List.of(), List.of(), null, null, today, true, false);
        assertThat(res.getHealthStatus()).isEqualTo(ProjectHealthRuleEngine.STATUS_INSUFFICIENT_DATA);
        assertThat(res.getSummaryHeading()).isEqualTo("Insufficient data");
    }

    @Test
    @DisplayName("PERSONAL ignores check-ins in Activity when disabled and counts them when enabled")
    void personalExcludesCheckinsWhenDisabledAndCountsWhenEnabled() {
        Project p = baseProject(today.plusDays(10));
        // Task was updated 20 days ago (outside 7-day activity window)
        Task staleTask = task(TaskStatus.IN_PROGRESS, today.minusDays(20).atStartOfDay(ZoneOffset.UTC).toInstant(), today.plusDays(5));
        DailyUpdate recentCheckin = DailyUpdate.builder()
                .id(UUID.randomUUID())
                .updateDate(today.minusDays(1))
                .submittedAt(today.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant())
                .build();

        var disabledRes = calculator.calculate(p, List.of(staleTask), Map.of(), List.of(),
                List.of(), List.of(recentCheckin), List.of(), null, null, today, true, false);
        var enabledRes = calculator.calculate(p, List.of(staleTask), Map.of(), List.of(),
                List.of(), List.of(recentCheckin), List.of(), null, null, today, true, true);

        assertThat(disabledRes.getActivityScore()).isEqualTo(0.0);
        assertThat(enabledRes.getActivityScore()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("ORGANIZATION always counts daily updates unchanged regardless of includeCheckins flag")
    void organizationAlwaysCountsCheckinsUnchanged() {
        Project p = baseProject(today.plusDays(10));
        Task staleTask = task(TaskStatus.IN_PROGRESS, today.minusDays(20).atStartOfDay(ZoneOffset.UTC).toInstant(), today.plusDays(5));
        DailyUpdate recentUpdate = DailyUpdate.builder()
                .id(UUID.randomUUID())
                .updateDate(today.minusDays(1))
                .submittedAt(today.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant())
                .build();

        var orgDefault = calculator.calculate(p, List.of(staleTask), Map.of(), List.of(),
                List.of(), List.of(recentUpdate), List.of(), null, null, today);
        var orgExplicit = calculator.calculate(p, List.of(staleTask), Map.of(), List.of(),
                List.of(), List.of(recentUpdate), List.of(), null, null, today, false, false);

        assertThat(orgDefault.getActivityScore()).isEqualTo(100.0);
        assertThat(orgExplicit.getActivityScore()).isEqualTo(100.0);
        assertThat(orgExplicit.getHealthScore()).isEqualTo(orgDefault.getHealthScore());
    }

    @Test
    @DisplayName("Missing deadline and milestones are dropped and remaining factor weights rescale to 100%")
    void missingDeadlineAndMilestonesDroppedAndReweightedTo100() {
        Project p = baseProject(null);
        Task t = task(TaskStatus.IN_PROGRESS, today.atStartOfDay(ZoneOffset.UTC).toInstant(), today.plusDays(5));

        var res = calculator.calculate(p, List.of(t), Map.of(), List.of(),
                List.of(), List.of(), List.of(), null, null, today, true, false);

        double effSum = res.getFactors().stream()
                .filter(ProjectHealthFactorDto::isApplicable)
                .mapToDouble(ProjectHealthFactorDto::getEffectiveWeight)
                .sum();
        assertThat(effSum).isBetween(99.5, 100.5);
        assertThat(res.getFactors().stream().filter(f -> "SCHEDULE".equals(f.getKey())).findFirst().orElseThrow().isApplicable()).isFalse();
        assertThat(res.getFactors().stream().filter(f -> "MILESTONES".equals(f.getKey())).findFirst().orElseThrow().isApplicable()).isFalse();
    }

    @Test
    @DisplayName("IN_REVIEW task retains existing 90% completion progress treatment")
    void inReviewTaskKeepsExisting90PercentProgress() {
        Project p = baseProject(today.plusDays(10));
        Task inReview = task(TaskStatus.IN_REVIEW, today.atStartOfDay(ZoneOffset.UTC).toInstant(), today.plusDays(5));

        var res = calculator.calculate(p, List.of(inReview), Map.of(), List.of(),
                List.of(), List.of(), List.of(), null, null, today, true, false);

        assertThat(res.getTaskCompletionPct()).isEqualTo(90.0);
    }
}
