package com.brick.profile.overview.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.employee.entity.Employee;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.overview.dto.OverviewFilterCriteria;
import com.brick.profile.overview.repository.TaskAssignmentRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.team.repository.TeamMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class OverviewFilterResolver {

    private final OrganizationAccessService accessService;
    private final UserPreferenceRepository userPreferenceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;

    public ResolvedContext resolve(String period, LocalDate from, LocalDate to,
                                   UUID projectId, String priority, String status, Boolean billable) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.employee() != null && "DEACTIVATED".equalsIgnoreCase(ctx.employee().getStatus())) {
            throw new ForbiddenException("Deactivated employees cannot access Personal Overview");
        }

        ZoneId zoneId = resolveUserTimezone(ctx.user().getId(), ctx.organization().getId());
        LocalDate today = LocalDate.now(zoneId);
        String key = normalizePeriodKey(period, from, to);

        LocalDate resolvedFrom;
        LocalDate resolvedTo;
        boolean allTime = false;

        switch (key) {
            case "TODAY" -> {
                resolvedFrom = today;
                resolvedTo = today;
            }
            case "THIS_WEEK" -> {
                resolvedFrom = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                resolvedTo = today;
            }
            case "THIS_MONTH" -> {
                resolvedFrom = today.withDayOfMonth(1);
                resolvedTo = today;
            }
            case "LAST_90_DAYS" -> {
                resolvedFrom = today.minusDays(89);
                resolvedTo = today;
            }
            case "THIS_QUARTER" -> {
                int firstMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                resolvedFrom = LocalDate.of(today.getYear(), firstMonth, 1);
                resolvedTo = today;
            }
            case "THIS_YEAR" -> {
                resolvedFrom = LocalDate.of(today.getYear(), 1, 1);
                resolvedTo = today;
            }
            case "LAST_YEAR" -> {
                int prevYear = today.getYear() - 1;
                resolvedFrom = LocalDate.of(prevYear, 1, 1);
                resolvedTo = LocalDate.of(prevYear, 12, 31);
            }
            case "CUSTOM" -> {
                if (from == null || to == null) {
                    throw new BadRequestException("Custom date range requires both 'from' and 'to' dates");
                }
                if (to.isBefore(from)) {
                    throw new BadRequestException("'to' date cannot be before 'from' date");
                }
                resolvedFrom = from;
                resolvedTo = to;
            }
            case "ALL_TIME" -> {
                allTime = true;
                resolvedFrom = LocalDate.of(2020, 1, 1);
                resolvedTo = today.plusDays(1);
            }
            default -> {
                key = "LAST_30_DAYS";
                resolvedFrom = today.minusDays(29);
                resolvedTo = today;
            }
        }

        Instant fromInstant = allTime
                ? Instant.EPOCH
                : resolvedFrom.atStartOfDay(zoneId).toInstant();
        Instant toInstant = allTime
                ? today.plusYears(10).atStartOfDay(zoneId).toInstant()
                : resolvedTo.plusDays(1).atStartOfDay(zoneId).toInstant().minusNanos(1);

        OverviewFilterCriteria criteria = OverviewFilterCriteria.builder()
                .organizationId(ctx.organization().getId())
                .userId(ctx.user().getId())
                .employeeId(ctx.employee() != null ? ctx.employee().getId() : null)
                .timezone(zoneId)
                .periodKey(key)
                .fromDate(resolvedFrom)
                .toDate(resolvedTo)
                .fromInstant(fromInstant)
                .toInstant(toInstant)
                .projectId(projectId)
                .priority(priority != null && !priority.isBlank() && !"ALL".equalsIgnoreCase(priority)
                        ? priority.trim().toUpperCase(Locale.ROOT) : null)
                .status(status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)
                        ? status.trim().toUpperCase(Locale.ROOT) : null)
                .billable(billable)
                .allTime(allTime)
                .build();

        return new ResolvedContext(ctx, criteria);
    }

    /**
     * Resolves distinct projects where the user has current or historical membership/ownership/team leadership.
     */
    public List<Project> findDistinctAssignedProjects(AccessContext ctx, UUID projectFilter) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Employee employee = ctx.employee();

        Set<UUID> historicalTeamIds = employee != null
                ? teamMemberRepository.findByOrganizationIdAndEmployeeId(orgId, employee.getId()).stream()
                    .map(tm -> tm.getTeam().getId())
                    .collect(Collectors.toSet())
                : Set.of();

        Map<UUID, Project> distinct = new LinkedHashMap<>();
        for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
            if (projectFilter != null && !Objects.equals(p.getId(), projectFilter)) {
                continue;
            }
            if (!accessService.canViewProject(ctx, p)) {
                continue;
            }
            boolean isOwner = p.getOwner() != null && Objects.equals(p.getOwner().getId(), userId);
            boolean isLead = p.getTeamLead() != null && Objects.equals(p.getTeamLead().getId(), userId);
            boolean isMember = projectMemberRepository.existsByProjectIdAndUserId(p.getId(), userId);
            boolean viaTeam = p.getTeamId() != null && historicalTeamIds.contains(p.getTeamId());

            if (isOwner || isLead || isMember || viaTeam) {
                distinct.putIfAbsent(p.getId(), p);
            }
        }
        return new ArrayList<>(distinct.values());
    }

    /**
     * Resolves distinct tasks currently or historically assigned to the authenticated user.
     */
    public List<Task> findDistinctAssignedTasks(AccessContext ctx, OverviewFilterCriteria c) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> historicalTaskIds = new HashSet<>(
                taskAssignmentRepository.findDistinctTaskIdsByOrganizationIdAndUserId(orgId, userId));

        Map<UUID, Task> distinct = new LinkedHashMap<>();
        for (Task t : taskRepository.findByOrganizationId(orgId)) {
            boolean currentlyAssigned = t.getAssignee() != null && Objects.equals(t.getAssignee().getId(), userId);
            boolean historicallyAssigned = historicalTaskIds.contains(t.getId());
            if (!currentlyAssigned && !historicallyAssigned) {
                continue;
            }
            if (c.getProjectId() != null && (t.getProject() == null || !Objects.equals(t.getProject().getId(), c.getProjectId()))) {
                continue;
            }
            if (c.getPriority() != null && (t.getPriority() == null || !c.getPriority().equals(t.getPriority().name()))) {
                continue;
            }
            if (c.getStatus() != null && (t.getStatus() == null || !c.getStatus().equals(t.getStatus().name()))) {
                continue;
            }
            distinct.putIfAbsent(t.getId(), t);
        }
        return new ArrayList<>(distinct.values());
    }

    public ZoneId resolveUserTimezone(UUID userId, UUID orgId) {
        String prefTz = userPreferenceRepository.findByUserId(userId)
                .map(UserPreference::getTimezone)
                .orElse(null);
        ZoneId parsedPref = tryParseZone(prefTz);
        if (parsedPref != null) return parsedPref;

        String orgTz = workspaceSettingRepository.findByOrganizationId(orgId)
                .map(WorkspaceSetting::getTimezone)
                .orElse(null);
        ZoneId parsedOrg = tryParseZone(orgTz);
        return parsedOrg != null ? parsedOrg : ZoneId.of("Asia/Kolkata");
    }

    private static ZoneId tryParseZone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim();
        int parenIdx = clean.indexOf('(');
        if (parenIdx > 0) {
            clean = clean.substring(0, parenIdx).trim();
        }
        try {
            return ZoneId.of(clean);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String normalizePeriodKey(String period, LocalDate from, LocalDate to) {
        if (from != null && to != null && (period == null || period.isBlank() || "CUSTOM".equalsIgnoreCase(period))) {
            return "CUSTOM";
        }
        if (period == null || period.isBlank()) return "LAST_30_DAYS";
        return period.trim().toUpperCase(Locale.ROOT);
    }

    public String describePeriod(OverviewFilterCriteria c) {
        return switch (c.getPeriodKey()) {
            case "TODAY" -> "Today";
            case "THIS_WEEK" -> "This Week";
            case "THIS_MONTH" -> "This Month";
            case "LAST_30_DAYS" -> "Last 30 Days";
            case "LAST_90_DAYS" -> "Last 90 Days";
            case "THIS_QUARTER" -> "This Quarter";
            case "THIS_YEAR" -> "This Year";
            case "LAST_YEAR" -> "Last Year";
            case "ALL_TIME" -> "All Time";
            case "CUSTOM" -> c.getFromDate() + " to " + c.getToDate();
            default -> "Last 30 Days";
        };
    }

    public boolean inRange(Instant ts, OverviewFilterCriteria c) {
        if (ts == null) return false;
        if (c.isAllTime()) return true;
        return !ts.isBefore(c.getFromInstant()) && !ts.isAfter(c.getToInstant());
    }

    public boolean inDateRange(LocalDate date, OverviewFilterCriteria c) {
        if (date == null) return false;
        if (c.isAllTime()) return true;
        return !date.isBefore(c.getFromDate()) && !date.isAfter(c.getToDate());
    }

    public record ResolvedContext(AccessContext accessContext, OverviewFilterCriteria criteria) {}
}
