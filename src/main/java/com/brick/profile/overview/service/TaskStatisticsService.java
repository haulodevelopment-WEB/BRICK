package com.brick.profile.overview.service;

import com.brick.inbox.entity.InboxAction;
import com.brick.inbox.repository.InboxActionRepository;
import com.brick.profile.overview.dto.OverviewFilterCriteria;
import com.brick.profile.overview.dto.TaskStatisticsDTO;
import com.brick.profile.overview.dto.TaskStatisticsDTO.CompletedTaskRecordDto;
import com.brick.profile.overview.dto.TaskStatisticsDTO.StatusDistributionDto;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TaskStatisticsService {

    private final OverviewFilterResolver filterResolver;
    private final TaskStatusHistoryRepository taskStatusHistoryRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final InboxActionRepository inboxActionRepository;

    @Transactional(readOnly = true)
    public TaskStatisticsDTO compute(AccessContext ctx, OverviewFilterCriteria c) {
        List<Task> tasks = filterResolver.findDistinctAssignedTasks(ctx, c);
        LocalDate today = LocalDate.now(c.getTimezone());

        Map<UUID, Long> approvedTaskMinutes = loadApprovedMinutesByTask(c);

        long completedInPeriod = 0;
        long inProgress = 0;
        long pending = 0;
        long blocked = 0;
        long overdue = 0;
        long awaitingReview = 0;
        long cancelledInPeriod = 0;
        long onTimeCount = 0;
        long delayedCount = 0;

        double elapsedDaysSum = 0.0;
        long elapsedValidCount = 0;
        long trackedMinutesOnCompletedSum = 0;
        long completedWithTrackedTime = 0;
        long delayDaysSum = 0;

        Set<UUID> taskIds = new HashSet<>();
        List<CompletedTaskRecordDto> completedRecords = new ArrayList<>();

        for (Task t : tasks) {
            taskIds.add(t.getId());
            TaskStatus st = t.getStatus();

            if (st == TaskStatus.IN_PROGRESS) inProgress++;
            else if (st == TaskStatus.TODO) pending++;
            else if (st == TaskStatus.BLOCKED) blocked++;
            else if (st == TaskStatus.IN_REVIEW) awaitingReview++;

            if (st.isOpen() && t.getDueDate() != null && t.getDueDate().isBefore(today)) {
                overdue++;
            }

            if (st == TaskStatus.CANCELLED && filterResolver.inRange(t.getUpdatedAt(), c)) {
                cancelledInPeriod++;
            }

            if (st == TaskStatus.COMPLETED && filterResolver.inRange(t.getCompletedAt(), c)) {
                completedInPeriod++;
                LocalDate completedLocal = LocalDate.ofInstant(t.getCompletedAt(), c.getTimezone());

                Instant startRef = t.getStartedAt() != null
                        ? t.getStartedAt()
                        : (t.getStartDate() != null ? t.getStartDate().atStartOfDay(c.getTimezone()).toInstant() : null);

                Double elapsedDays = null;
                if (startRef != null && !t.getCompletedAt().isBefore(startRef)) {
                    long mins = Duration.between(startRef, t.getCompletedAt()).toMinutes();
                    elapsedDays = round1(mins / 1440.0);
                    elapsedDaysSum += elapsedDays;
                    elapsedValidCount++;
                }

                long trackedMins = approvedTaskMinutes.getOrDefault(t.getId(), 0L);
                if (trackedMins > 0) {
                    trackedMinutesOnCompletedSum += trackedMins;
                    completedWithTrackedTime++;
                }

                String deliveryStatus = "NO_DEADLINE";
                Long delayDays = null;
                if (t.getDueDate() != null) {
                    if (!completedLocal.isAfter(t.getDueDate())) {
                        onTimeCount++;
                        deliveryStatus = "ON_TIME";
                        delayDays = 0L;
                    } else {
                        delayedCount++;
                        deliveryStatus = "DELAYED";
                        delayDays = ChronoUnit.DAYS.between(t.getDueDate(), completedLocal);
                        delayDaysSum += delayDays;
                    }
                }

                completedRecords.add(CompletedTaskRecordDto.builder()
                        .id(t.getId())
                        .taskCode(t.getTaskCode())
                        .title(t.getTitle())
                        .projectId(t.getProject() != null ? t.getProject().getId() : null)
                        .projectName(t.getProject() != null ? t.getProject().getName() : "General")
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .startedAt(startRef)
                        .completedAt(t.getCompletedAt())
                        .completedOn(completedLocal)
                        .dueDate(t.getDueDate())
                        .elapsedDays(elapsedDays)
                        .trackedMinutes(trackedMins)
                        .deliveryStatus(deliveryStatus)
                        .delayDays(delayDays)
                        .build());
            }
        }

        completedRecords.sort(Comparator.comparing(CompletedTaskRecordDto::getCompletedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));

        long reopenedTasks = taskIds.isEmpty() ? 0L
                : taskStatusHistoryRepository.countDistinctReopenedTasksInRange(
                        c.getOrganizationId(), taskIds, c.getFromInstant(), c.getToInstant());

        long completionCycles = 0L;
        for (UUID tid : taskIds) {
            for (TaskStatusHistory h : taskStatusHistoryRepository.findByTaskIdOrderByChangedAtAsc(tid)) {
                if ("COMPLETED".equals(h.getToStatus()) && filterResolver.inRange(h.getChangedAt(), c)) {
                    completionCycles++;
                }
            }
        }
        if (completionCycles == 0 && completedInPeriod > 0) {
            completionCycles = completedInPeriod;
        }

        Double reviewApprovalRate = computeReviewApprovalRate(ctx, c, taskIds);

        long totalAssigned = tasks.size();
        long eligibleDenominator = Math.max(0, totalAssigned - cancelledInPeriod);
        long deadlineCompleted = onTimeCount + delayedCount;

        Double avgElapsedDays = elapsedValidCount > 0 ? round1(elapsedDaysSum / elapsedValidCount) : null;
        Double avgTrackedHours = completedWithTrackedTime > 0
                ? round1((trackedMinutesOnCompletedSum / 60.0) / completedWithTrackedTime)
                : null;
        Double avgDelayDays = delayedCount > 0 ? round1((double) delayDaysSum / delayedCount) : null;
        Double onTimeRate = deadlineCompleted > 0 ? round1((onTimeCount * 100.0) / deadlineCompleted) : null;
        Double completionRate = eligibleDenominator > 0 ? round1((completedInPeriod * 100.0) / eligibleDenominator) : null;
        Double reworkRate = completedInPeriod > 0 ? round1((reopenedTasks * 100.0) / completedInPeriod) : null;

        return TaskStatisticsDTO.builder()
                .totalAssignedTasks(totalAssigned)
                .tasksCompleted(completedInPeriod)
                .tasksInProgress(inProgress)
                .pendingTasks(pending)
                .blockedTasks(blocked)
                .overdueTasks(overdue)
                .tasksAwaitingReview(awaitingReview)
                .reopenedTasks(reopenedTasks)
                .cancelledTasks(cancelledInPeriod)
                .completionCyclesCount(completionCycles)
                .onTimeTasks(onTimeCount)
                .delayedTasks(delayedCount)
                .averageElapsedDays(avgElapsedDays)
                .averageTrackedHours(avgTrackedHours)
                .averageDelayDays(avgDelayDays)
                .onTimeTaskRate(onTimeRate)
                .taskCompletionRate(completionRate)
                .reviewApprovalRate(reviewApprovalRate)
                .reworkRate(reworkRate)
                .statusDistribution(StatusDistributionDto.builder()
                        .completed(completedInPeriod)
                        .inProgress(inProgress)
                        .overdue(overdue)
                        .pending(pending)
                        .blocked(blocked)
                        .awaitingReview(awaitingReview)
                        .build())
                .completedTasks(completedRecords)
                .build();
    }

    private Double computeReviewApprovalRate(AccessContext ctx, OverviewFilterCriteria c, Set<UUID> taskIds) {
        UUID userId = ctx.user().getId();
        long approved = 0;
        long reviewedTotal = 0;

        for (InboxAction action : inboxActionRepository.findAllActiveByOrganization(c.getOrganizationId())) {
            boolean requestedByMe = action.getRequestedByUser() != null && Objects.equals(action.getRequestedByUser().getId(), userId);
            boolean forMyTask = "TASK".equalsIgnoreCase(action.getRelatedEntityType())
                    && action.getRelatedEntityId() != null && taskIds.contains(action.getRelatedEntityId());
            if (!requestedByMe && !forMyTask) continue;
            if (!filterResolver.inRange(action.getCompletedAt(), c)) continue;

            String st = action.getStatus();
            if ("APPROVED".equalsIgnoreCase(st)) {
                approved++;
                reviewedTotal++;
            } else if ("REJECTED".equalsIgnoreCase(st) || "CHANGES_REQUESTED".equalsIgnoreCase(st)) {
                reviewedTotal++;
            }
        }
        return reviewedTotal > 0 ? round1((approved * 100.0) / reviewedTotal) : null;
    }

    private Map<UUID, Long> loadApprovedMinutesByTask(OverviewFilterCriteria c) {
        Map<UUID, Long> map = new HashMap<>();
        for (TimeEntry te : timeEntryRepository.findAllApprovedByUser(c.getOrganizationId(), c.getUserId())) {
            if (te.getTask() == null) continue;
            if (c.getBillable() != null && !Objects.equals(c.getBillable(), te.getBillable())) continue;
            map.merge(te.getTask().getId(), te.getDurationMinutes() != null ? te.getDurationMinutes().longValue() : 0L, Long::sum);
        }
        return map;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
