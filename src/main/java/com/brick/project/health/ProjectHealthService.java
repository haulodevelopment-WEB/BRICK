package com.brick.project.health;

import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.repository.DailyUpdateBlockerRepository;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.health.dto.ProjectHealthFactorDto;
import com.brick.project.health.dto.ProjectHealthHistoryDto;
import com.brick.project.health.dto.ProjectHealthResponseDto;
import com.brick.project.health.dto.ProjectHealthRiskDto;
import com.brick.project.health.entity.ProjectHealthConfig;
import com.brick.project.health.entity.ProjectHealthHistory;
import com.brick.project.health.entity.ProjectHealthRisk;
import com.brick.project.health.entity.ProjectHealthSnapshot;
import com.brick.project.health.repository.ProjectHealthConfigRepository;
import com.brick.project.health.repository.ProjectHealthHistoryRepository;
import com.brick.project.health.repository.ProjectHealthRiskRepository;
import com.brick.project.health.repository.ProjectHealthSnapshotRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskSubtask;
import com.brick.task.repository.TaskRepository;
import com.brick.task.repository.TaskSubtaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectHealthService {

    private static final long MANUAL_RECALC_COOLDOWN_SECONDS = 5L;

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TaskSubtaskRepository taskSubtaskRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final DailyUpdateBlockerRepository blockerRepository;
    private final DailyUpdateRepository dailyUpdateRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final ProjectHealthConfigRepository configRepository;
    private final ProjectHealthSnapshotRepository snapshotRepository;
    private final ProjectHealthRiskRepository riskRepository;
    private final ProjectHealthHistoryRepository historyRepository;
    private final ProjectHealthCalculator calculator;
    private final ProjectHealthRuleEngine ruleEngine;
    private final OrganizationAccessService accessService;

    private final Map<String, Instant> manualRecalcRateLimits = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private UserPreferenceRepository userPreferenceRepository;

    @Transactional
    public ProjectHealthResponseDto getProjectHealth(UUID projectId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = loadAuthorizedProjectForView(ctx, projectId);
        return calculateAndPersist(project, "On-demand health evaluation", false);
    }

    @Transactional(readOnly = true)
    public List<ProjectHealthFactorDto> getProjectHealthFactors(UUID projectId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = loadAuthorizedProjectForView(ctx, projectId);
        return computeOnly(project).getFactors();
    }

    @Transactional(readOnly = true)
    public List<ProjectHealthRiskDto> getProjectHealthRisks(UUID projectId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = loadAuthorizedProjectForView(ctx, projectId);
        List<ProjectHealthRisk> stored = riskRepository.findByProjectIdOrderByDetectedAtDesc(project.getId());
        if (!stored.isEmpty()) {
            return stored.stream().map(this::toRiskDto).toList();
        }
        return computeOnly(project).getRisks();
    }

    @Transactional(readOnly = true)
    public List<ProjectHealthHistoryDto> getProjectHealthHistory(UUID projectId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = loadAuthorizedProjectForView(ctx, projectId);
        return historyRepository.findTop50ByProjectIdOrderByCalculatedAtDesc(project.getId()).stream()
                .map(this::toHistoryDto)
                .toList();
    }

    @Transactional
    public ProjectHealthResponseDto recalculateProjectHealth(UUID projectId, String reason) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        accessService.requireCanEditProject(ctx, project);

        String rateKey = ctx.user().getId() + ":" + projectId;
        Instant now = Instant.now();
        Instant last = manualRecalcRateLimits.get(rateKey);
        if (last != null && last.plusSeconds(MANUAL_RECALC_COOLDOWN_SECONDS).isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait a few seconds before triggering another manual health recalculation.");
        }
        manualRecalcRateLimits.put(rateKey, now);

        return calculateAndPersist(project, reason != null && !reason.isBlank() ? reason : "Manual recalculation", true);
    }

    @Transactional
    public ProjectHealthResponseDto recalculateInternal(UUID projectId, String reason) {
        Project project = projectRepository.findById(projectId).orElse(null);
        if (project == null) return null;
        return calculateAndPersist(project, reason, false);
    }

    @Transactional(readOnly = true)
    public ProjectHealthResponseDto computeForOverview(Project project) {
        ProjectHealthCalculator.CalculationResult calc = computeOnly(project);
        List<ProjectHealthHistoryDto> history = historyRepository.findTop50ByProjectIdOrderByCalculatedAtDesc(project.getId())
                .stream().map(this::toHistoryDto).toList();
        return toResponseDto(project, calc, history, Instant.now());
    }

    private ProjectHealthCalculator.CalculationResult computeOnly(Project project) {
        UUID orgId = project.getOrganization().getId();
        List<Task> tasks = taskRepository.findByProjectIdWithDetails(project.getId());
        Map<UUID, List<TaskSubtask>> subtasksByTaskId = loadSubtasksMap(tasks);
        List<ProjectMilestone> milestones = milestoneRepository.findByOrganizationIdAndProjectIdOrderBySeqNumAsc(orgId, project.getId());
        List<DailyUpdateBlocker> blockers = blockerRepository.findByOrganizationIdAndProjectIdOrderByCreatedAtDesc(orgId, project.getId());
        List<DailyUpdate> updates = dailyUpdateRepository.findByOrganizationIdAndProjectIdOrderByUpdateDateDesc(orgId, project.getId());
        List<TimeEntry> timeEntries = timeEntryRepository.findByOrganizationIdAndProjectIdOrderByEntryDateDescCreatedAtDesc(orgId, project.getId());
        ProjectHealthConfig config = configRepository.findByOrganizationId(orgId).orElse(null);
        ProjectHealthSnapshot previousSnapshot = snapshotRepository.findTopByProjectIdOrderByCalculatedAtDesc(project.getId()).orElse(null);

        boolean isPersonal = project.getOrganization() != null
                && "PERSONAL".equalsIgnoreCase(project.getOrganization().getAccountType());
        boolean includeCheckins = true;
        if (isPersonal && project.getOwner() != null && userPreferenceRepository != null) {
            includeCheckins = userPreferenceRepository.findByUserId(project.getOwner().getId())
                    .map(p -> Boolean.TRUE.equals(p.getDailyCheckinEnabled()))
                    .orElse(false);
        } else if (isPersonal) {
            includeCheckins = false;
        }

        return calculator.calculate(
                project,
                tasks,
                subtasksByTaskId,
                milestones,
                blockers,
                updates,
                timeEntries,
                config,
                previousSnapshot,
                LocalDate.now(ZoneOffset.UTC),
                isPersonal,
                includeCheckins
        );
    }

    private synchronized ProjectHealthResponseDto calculateAndPersist(Project project, String reason, boolean forceSnapshot) {
        ProjectHealthSnapshot previousSnapshot = snapshotRepository.findTopByProjectIdOrderByCalculatedAtDesc(project.getId()).orElse(null);
        ProjectHealthCalculator.CalculationResult calc = computeOnly(project);
        Instant now = Instant.now();

        boolean changed = previousSnapshot == null
                || previousSnapshot.getHealthScore() != calc.getHealthScore()
                || !Objects.equals(previousSnapshot.getHealthStatus(), calc.getHealthStatus())
                || previousSnapshot.getOpenBlockersCount() != calc.getOpenBlockersCount()
                || previousSnapshot.getOverdueTasksCount() != calc.getOverdueTasksCount();

        if (changed || forceSnapshot) {
            ProjectHealthSnapshot snapshot = ProjectHealthSnapshot.builder()
                    .organization(project.getOrganization())
                    .project(project)
                    .healthScore(calc.getHealthScore())
                    .healthStatus(calc.getHealthStatus())
                    .taskScore(calc.getTaskScore())
                    .scheduleScore(calc.getScheduleScore())
                    .overdueScore(calc.getOverdueScore())
                    .blockerScore(calc.getBlockerScore())
                    .milestoneScore(calc.getMilestoneScore())
                    .activityScore(calc.getActivityScore())
                    .taskCompletionPct(calc.getTaskCompletionPct())
                    .schedulePerformancePct(calc.getSchedulePerformancePct())
                    .openBlockersCount(calc.getOpenBlockersCount())
                    .overdueTasksCount(calc.getOverdueTasksCount())
                    .calculationVersion(ProjectHealthCalculator.CALCULATION_VERSION)
                    .calculatedAt(now)
                    .build();
            snapshotRepository.save(snapshot);

            if (previousSnapshot == null
                    || previousSnapshot.getHealthScore() != calc.getHealthScore()
                    || !Objects.equals(previousSnapshot.getHealthStatus(), calc.getHealthStatus())) {
                ProjectHealthHistory hist = ProjectHealthHistory.builder()
                        .organization(project.getOrganization())
                        .project(project)
                        .previousScore(previousSnapshot != null ? previousSnapshot.getHealthScore() : null)
                        .newScore(calc.getHealthScore())
                        .previousStatus(previousSnapshot != null ? previousSnapshot.getHealthStatus() : null)
                        .newStatus(calc.getHealthStatus())
                        .reason(reason != null ? reason : calc.getSummaryDescription())
                        .calculatedAt(now)
                        .build();
                historyRepository.save(hist);
            }

            syncRisks(project, calc.getRisks(), now);

            if (!Objects.equals(project.getHealth(), calc.getHealthStatus())) {
                project.setHealth(calc.getHealthStatus());
                projectRepository.save(project);
            }
        }

        List<ProjectHealthHistoryDto> history = historyRepository.findTop50ByProjectIdOrderByCalculatedAtDesc(project.getId())
                .stream().map(this::toHistoryDto).toList();
        return toResponseDto(project, calc, history, now);
    }

    private void syncRisks(Project project, List<ProjectHealthRiskDto> currentRisks, Instant now) {
        List<ProjectHealthRisk> existingOpen = riskRepository.findByProjectIdAndStatusOrderByDetectedAtDesc(project.getId(), "OPEN");
        Map<String, ProjectHealthRiskDto> activeByKey = new LinkedHashMap<>();
        for (ProjectHealthRiskDto r : currentRisks) {
            activeByKey.put(riskKey(r.getRiskType(), r.getSourceEntityType(), r.getSourceEntityId()), r);
        }

        Set<String> alreadyOpenKeys = new HashSet<>();
        for (ProjectHealthRisk open : existingOpen) {
            String key = riskKey(open.getRiskType(), open.getSourceEntityType(), open.getSourceEntityId());
            if (!activeByKey.containsKey(key)) {
                open.setStatus("RESOLVED");
                open.setResolvedAt(now);
                riskRepository.save(open);
            } else {
                alreadyOpenKeys.add(key);
            }
        }

        for (Map.Entry<String, ProjectHealthRiskDto> entry : activeByKey.entrySet()) {
            if (!alreadyOpenKeys.contains(entry.getKey())) {
                ProjectHealthRiskDto r = entry.getValue();
                riskRepository.save(ProjectHealthRisk.builder()
                        .organization(project.getOrganization())
                        .project(project)
                        .riskType(r.getRiskType())
                        .severity(r.getSeverity())
                        .sourceEntityType(r.getSourceEntityType())
                        .sourceEntityId(r.getSourceEntityId())
                        .title(r.getTitle())
                        .description(r.getDescription())
                        .recommendation(r.getRecommendation())
                        .status("OPEN")
                        .detectedAt(now)
                        .build());
            }
        }
    }

    private Map<UUID, List<TaskSubtask>> loadSubtasksMap(List<Task> tasks) {
        List<UUID> taskIds = tasks.stream().filter(t -> t.getSubtasksCount() > 0).map(Task::getId).toList();
        if (taskIds.isEmpty()) return Map.of();
        return taskSubtaskRepository.findByTaskIdInOrderBySeqNumAsc(taskIds).stream()
                .collect(Collectors.groupingBy(st -> st.getTask().getId()));
    }

    private Project loadAuthorizedProjectForView(OrganizationAccessService.AccessContext ctx, UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to view this project's health.");
        }
        return project;
    }

    private ProjectHealthResponseDto toResponseDto(
            Project project,
            ProjectHealthCalculator.CalculationResult calc,
            List<ProjectHealthHistoryDto> history,
            Instant calculatedAt) {
        return ProjectHealthResponseDto.builder()
                .projectId(project.getId())
                .projectName(project.getName())
                .projectStatus(project.getStatus() != null ? project.getStatus().name() : "ACTIVE")
                .healthScore(calc.getHealthScore())
                .healthStatus(calc.getHealthStatus())
                .healthStatusLabel(ruleEngine.statusLabel(calc.getHealthStatus()))
                .healthDotColor(ruleEngine.dotColor(calc.getHealthStatus()))
                .summaryHeading(calc.getSummaryHeading())
                .summaryDescription(calc.getSummaryDescription())
                .openBlockersCount(calc.getOpenBlockersCount())
                .overdueTasksCount(calc.getOverdueTasksCount())
                .totalTasksCount(calc.getTotalTasksCount())
                .completedTasksCount(calc.getCompletedTasksCount())
                .inProgressTasksCount(calc.getInProgressTasksCount())
                .blockedTasksCount(calc.getBlockedTasksCount())
                .notStartedTasksCount(calc.getNotStartedTasksCount())
                .taskCompletionPct(calc.getTaskCompletionPct())
                .schedulePerformancePct(calc.getSchedulePerformancePct())
                .expectedProgressPct(calc.getExpectedProgressPct())
                .missingDataReason(calc.getMissingDataReason())
                .overrideApplied(calc.isOverrideApplied())
                .overrideReason(calc.getOverrideReason())
                .calculationVersion(ProjectHealthCalculator.CALCULATION_VERSION)
                .calculatedAt(calculatedAt)
                .topReasons(calc.getTopReasons())
                .recommendations(calc.getRecommendations())
                .factors(calc.getFactors())
                .risks(calc.getRisks())
                .history(history)
                .build();
    }

    private ProjectHealthRiskDto toRiskDto(ProjectHealthRisk r) {
        return ProjectHealthRiskDto.builder()
                .id(r.getId())
                .riskType(r.getRiskType())
                .severity(r.getSeverity())
                .sourceEntityType(r.getSourceEntityType())
                .sourceEntityId(r.getSourceEntityId())
                .title(r.getTitle())
                .description(r.getDescription())
                .recommendation(r.getRecommendation())
                .status(r.getStatus())
                .detectedAt(r.getDetectedAt())
                .resolvedAt(r.getResolvedAt())
                .build();
    }

    private ProjectHealthHistoryDto toHistoryDto(ProjectHealthHistory h) {
        return ProjectHealthHistoryDto.builder()
                .id(h.getId())
                .previousScore(h.getPreviousScore())
                .newScore(h.getNewScore())
                .previousStatus(h.getPreviousStatus())
                .newStatus(h.getNewStatus())
                .reason(h.getReason())
                .calculatedAt(h.getCalculatedAt())
                .build();
    }

    private static String riskKey(String type, String entityType, UUID entityId) {
        return type + ":" + entityType + ":" + (entityId != null ? entityId : "none");
    }
}
