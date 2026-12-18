package com.brick.overview.service;

import com.brick.overview.dto.OverviewDataDto.PulseSummaryDto;
import org.springframework.stereotype.Service;

/**
 * Computes the Organisation Pulse status, headline, and supporting description
 * using strict risk precedence:
 * 1. Critical blockers / blocked handoffs
 * 2. Overdue delivery / milestones
 * 3. Pending decisions awaiting direction
 * 4. Upcoming milestones within 7 days
 * 5. Healthy (only when active work exists and no risks are present)
 * 6. Insufficient data
 */
@Service
public class WorkspacePulseService {

    public PulseSummaryDto evaluatePulse(
            long activeProjects,
            long pendingDecisions,
            long blockedHandoffs,
            long upcomingMilestones,
            long overdueMilestones) {

        if (blockedHandoffs > 0) {
            return PulseSummaryDto.builder()
                    .status("BLOCKED")
                    .heading("Critical dependencies are affecting delivery.")
                    .subtext(blockedHandoffs + " blocked handoff" + plural(blockedHandoffs) + " require resolution across accessible projects.")
                    .build();
        }

        if (overdueMilestones > 0) {
            return PulseSummaryDto.builder()
                    .status("DELIVERY_AT_RISK")
                    .heading("Several delivery commitments are overdue.")
                    .subtext(overdueMilestones + " overdue milestone" + plural(overdueMilestones) + " need immediate review.")
                    .build();
        }

        if (pendingDecisions > 0) {
            return PulseSummaryDto.builder()
                    .status("AWAITING_DIRECTION")
                    .heading("Delivery is progressing, but decisions need attention.")
                    .subtext(pendingDecisions + " pending decision" + plural(pendingDecisions) + " awaiting direction.")
                    .build();
        }

        if (upcomingMilestones > 0) {
            return PulseSummaryDto.builder()
                    .status("ATTENTION_REQUIRED")
                    .heading("Upcoming milestones need close attention.")
                    .subtext(upcomingMilestones + " milestone" + plural(upcomingMilestones) + " due within the next 7 days.")
                    .build();
        }

        if (activeProjects == 0) {
            return PulseSummaryDto.builder()
                    .status("INSUFFICIENT_DATA")
                    .heading("Not enough delivery activity to assess organizational health.")
                    .subtext("Create or activate a project in your workspace scope to begin tracking delivery cadence.")
                    .build();
        }

        return PulseSummaryDto.builder()
                .status("HEALTHY")
                .heading("All handoffs are clear. Delivery cadence is optimal.")
                .subtext("No active blockers reported across accessible project milestones.")
                .build();
    }

    private String plural(long count) {
        return count == 1 ? "" : "s";
    }
}
