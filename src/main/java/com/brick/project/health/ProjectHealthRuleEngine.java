package com.brick.project.health;

import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.project.health.dto.ProjectHealthRiskDto;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ProjectHealthRuleEngine {

    public static final String STATUS_ON_TRACK = "ON_TRACK";
    public static final String STATUS_AT_RISK = "AT_RISK";
    public static final String STATUS_CRITICAL = "CRITICAL";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_INSUFFICIENT_DATA = "INSUFFICIENT_DATA";

    public double scoreScheduleRatio(double actualPct, double expectedPct) {
        if (expectedPct <= 0.0) return 100.0;
        double ratio = (actualPct / expectedPct) * 100.0;
        return Math.max(0.0, Math.min(100.0, ratio));
    }

    public double scoreOverdueWeighted(double overdueWeight, double totalWeight, double daysLatePenalty) {
        if (overdueWeight <= 0.0 || totalWeight <= 0.0) return 100.0;
        double raw = 100.0 * (1.0 - (overdueWeight / totalWeight)) - Math.max(0.0, daysLatePenalty);
        return Math.max(0.0, Math.min(100.0, raw));
    }

    public double scoreBlockers(int totalOpen, int criticalCount, int highCount, int mediumCount, int lowCount, double blockedTaskShare) {
        if (totalOpen <= 0 && blockedTaskShare <= 0.0) return 100.0;
        double penalty = (criticalCount * 50.0)
                + (highCount * 30.0)
                + (mediumCount * 15.0)
                + (lowCount * 5.0)
                + (Math.max(0.0, blockedTaskShare) * 50.0);
        return Math.max(0.0, Math.min(100.0, 100.0 - penalty));
    }

    public double scoreScheduleVariance(double variance) {
        if (variance >= 0) return 100.0;
        if (variance >= -5.0) return 90.0;
        if (variance >= -10.0) return 75.0;
        if (variance >= -20.0) return 50.0;
        if (variance >= -30.0) return 25.0;
        return 0.0;
    }

    public double scoreOverduePercentage(double overduePct) {
        if (overduePct <= 0.0) return 100.0;
        if (overduePct <= 5.0) return 85.0;
        if (overduePct <= 10.0) return 70.0;
        if (overduePct <= 20.0) return 50.0;
        if (overduePct <= 30.0) return 25.0;
        return 0.0;
    }

    public double scoreBlockers(int totalOpen, int criticalCount, int highCount, int mediumCount, int lowCount) {
        return scoreBlockers(totalOpen, criticalCount, highCount, mediumCount, lowCount, 0.0);
    }

    public String severityFromBlocker(BlockerSeverity severity) {
        if (severity == null) return "MEDIUM";
        return severity.name();
    }

    public String baseStatusFromScore(int score) {
        if (score >= 80) return STATUS_ON_TRACK;
        if (score >= 60) return STATUS_AT_RISK;
        return STATUS_CRITICAL;
    }

    public OverrideResult applyRiskOverrides(
            String baseStatus,
            boolean hasCriticalBlocker,
            boolean projectDeadlinePassedIncomplete,
            boolean hasCriticalOverdueTask,
            boolean hasCriticalOverdueMilestone,
            List<ProjectHealthRiskDto> risks) {

        String finalStatus = baseStatus;
        boolean applied = false;
        StringBuilder reason = new StringBuilder();

        if (hasCriticalBlocker) {
            finalStatus = STATUS_CRITICAL;
            applied = !STATUS_CRITICAL.equals(baseStatus);
            reason.append("Unresolved critical blocker detected. ");
        }
        if (projectDeadlinePassedIncomplete) {
            finalStatus = STATUS_CRITICAL;
            applied = applied || !STATUS_CRITICAL.equals(baseStatus);
            reason.append("Project deadline has passed while work remains incomplete. ");
        }
        if (!STATUS_CRITICAL.equals(finalStatus) && (hasCriticalOverdueTask || hasCriticalOverdueMilestone)) {
            if (STATUS_ON_TRACK.equals(finalStatus)) {
                finalStatus = STATUS_AT_RISK;
                applied = true;
            }
            if (hasCriticalOverdueTask) {
                reason.append("Critical/urgent task is overdue. ");
            }
            if (hasCriticalOverdueMilestone) {
                reason.append("Critical milestone is overdue. ");
            }
        }

        return new OverrideResult(finalStatus, applied, reason.toString().trim());
    }

    public String statusLabel(String healthStatus) {
        if (healthStatus == null) return "On Track";
        return switch (healthStatus) {
            case STATUS_ON_TRACK -> "On Track";
            case STATUS_AT_RISK -> "At Risk";
            case STATUS_CRITICAL -> "Critical";
            case STATUS_PAUSED -> "Paused";
            case STATUS_COMPLETED -> "Completed";
            case STATUS_CANCELLED -> "Cancelled";
            case STATUS_INSUFFICIENT_DATA -> "Insufficient Data";
            default -> "On Track";
        };
    }

    public String dotColor(String healthStatus) {
        if (healthStatus == null) return "green";
        return switch (healthStatus) {
            case STATUS_ON_TRACK, STATUS_COMPLETED -> "green";
            case STATUS_AT_RISK -> "orange";
            case STATUS_CRITICAL -> "red";
            case STATUS_PAUSED, STATUS_CANCELLED, STATUS_INSUFFICIENT_DATA -> "gray";
            default -> "green";
        };
    }

    public record OverrideResult(String finalStatus, boolean overrideApplied, String overrideReason) {}
}
