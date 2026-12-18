package com.brick.project.activity.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.profile.overview.entity.TaskAssignment;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TaskAssignmentRepository;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.activity.dto.ProjectActivityJournalDto.*;
import com.brick.project.activity.entity.ProjectActivityComment;
import com.brick.project.activity.entity.ProjectActivityMention;
import com.brick.project.activity.entity.ProjectActivityRead;
import com.brick.project.activity.entity.UserProjectActivityCursor;
import com.brick.project.activity.repository.ProjectActivityCommentRepository;
import com.brick.project.activity.repository.ProjectActivityMentionRepository;
import com.brick.project.activity.repository.ProjectActivityReadRepository;
import com.brick.project.activity.repository.UserProjectActivityCursorRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectDocument;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectDocumentRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectActivityService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int DEFAULT_PAGE_SIZE = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final ProjectRepository projectRepository;
    private final ActivityEventRepository activityEventRepository;
    private final UserProjectActivityCursorRepository cursorRepository;
    private final ProjectActivityMentionRepository mentionRepository;
    private final ProjectActivityReadRepository readRepository;
    private final ProjectActivityCommentRepository commentRepository;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final EmployeeRepository employeeRepository;
    private final TaskRepository taskRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectDocumentRepository documentRepository;
    private final TaskStatusHistoryRepository taskStatusHistoryRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;
    private final ProjectActivityExportService exportService;

    public record FeedFilterQuery(
            String tab,
            String searchQuery,
            String dateRange,
            LocalDate from,
            LocalDate to,
            UUID actorUserId,
            String category,
            String activityType,
            String importance,
            String targetType,
            String status,
            String sort,
            String cursor,
            int size
    ) {}

    @Transactional(readOnly = true)
    public ProjectActivityFeedResponseDto getActivitiesFeed(UUID projectId, FeedFilterQuery query) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        ZoneId zone = ZoneId.systemDefault();

        List<ActivityEvent> visibleEvents = loadVisibleProjectEvents(ctx, project);
        Map<UUID, ProjectActivityMention> mentionMap = loadUserMentionMap(ctx, project);
        Set<UUID> readIds = loadUserReadEventIds(ctx, project);
        Optional<UserProjectActivityCursor> cursorOpt = cursorRepository
                .findByOrganizationIdAndProjectIdAndUserId(ctx.organization().getId(), project.getId(), ctx.user().getId());
        Instant lastViewedAt = cursorOpt.map(UserProjectActivityCursor::getLastViewedAt).orElse(null);

        Map<UUID, Employee> empByUserId = loadEmployeeMap(ctx.organization().getId());
        Map<UUID, Long> commentCounts = loadCommentCounts(visibleEvents);
        TargetAvailabilityCache targetsCache = loadTargetAvailability(project.getId());

        // Partition & tally tab counts after date/search/attribute filters (except tab pill itself)
        DateWindow window = resolveDateWindow(query.dateRange(), query.from(), query.to(), zone);

        List<ActivityJournalItemDto> mapped = visibleEvents.stream()
                .filter(ev -> matchesWindow(ev, window, zone))
                .filter(ev -> matchesSecondaryFilters(ev, query, empByUserId))
                .map(ev -> toItemDto(ctx, project, ev, mentionMap, readIds, lastViewedAt, empByUserId, commentCounts, targetsCache, zone))
                .toList();

        long importantCount = mapped.stream().filter(ActivityJournalItemDto::isImportant).count();
        long allCount = mapped.size();
        long mentionsCount = mapped.stream().filter(ActivityJournalItemDto::isMention).count();
        long unreadMentionsCount = mapped.stream().filter(i -> i.isMention() && i.isMentionUnread()).count();

        String tabNorm = normalizeTab(query.tab());
        List<ActivityJournalItemDto> tabFiltered = mapped.stream()
                .filter(item -> switch (tabNorm) {
                    case "IMPORTANT" -> item.isImportant();
                    case "MENTIONS" -> item.isMention();
                    default -> true;
                })
                .collect(Collectors.toCollection(ArrayList::new));

        if ("OLDEST".equalsIgnoreCase(query.sort())) {
            Collections.reverse(tabFiltered);
        }

        int pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, query.size() > 0 ? query.size() : DEFAULT_PAGE_SIZE));
        int startIndex = resolveCursorStartIndex(tabFiltered, query.cursor(), "OLDEST".equalsIgnoreCase(query.sort()));
        int endIndex = Math.min(tabFiltered.size(), startIndex + pageSize);
        List<ActivityJournalItemDto> pageItems = tabFiltered.subList(startIndex, endIndex);
        boolean hasMore = endIndex < tabFiltered.size();
        String nextCursor = hasMore ? encodeCursor(pageItems.get(pageItems.size() - 1)) : null;

        LastVisitSummaryDto lastVisit = computeLastVisitSummary(ctx, project, visibleEvents, mentionMap, lastViewedAt);
        CategoryCountsDto filterCounts = computeCategoryCounts(mapped);
        List<ActivityDateGroupDto> dateGroups = buildDateGroups(pageItems, zone);

        return ProjectActivityFeedResponseDto.builder()
                .projectId(project.getId().toString())
                .header(buildProjectHeader(ctx, project))
                .tab(tabNorm)
                .totalElements(tabFiltered.size())
                .importantCount(importantCount)
                .allCount(allCount)
                .mentionsCount(mentionsCount)
                .unreadMentionsCount(unreadMentionsCount)
                .newSinceLastVisit(lastVisit.getCount())
                .sinceLastVisit(lastVisit)
                .filterCounts(filterCounts)
                .activities(pageItems)
                .dateGroups(dateGroups)
                .nextCursor(nextCursor)
                .hasMore(hasMore)
                .build();
    }

    @Transactional(readOnly = true)
    public LastVisitSummaryDto getLastVisitSummary(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        List<ActivityEvent> visibleEvents = loadVisibleProjectEvents(ctx, project);
        Map<UUID, ProjectActivityMention> mentionMap = loadUserMentionMap(ctx, project);
        Instant lastViewedAt = cursorRepository
                .findByOrganizationIdAndProjectIdAndUserId(ctx.organization().getId(), project.getId(), ctx.user().getId())
                .map(UserProjectActivityCursor::getLastViewedAt)
                .orElse(null);
        return computeLastVisitSummary(ctx, project, visibleEvents, mentionMap, lastViewedAt);
    }

    @Transactional(readOnly = true)
    public ActivityFilterOptionsDto getFilterOptions(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        List<ActivityEvent> visibleEvents = loadVisibleProjectEvents(ctx, project);
        Map<UUID, Employee> empByUserId = loadEmployeeMap(ctx.organization().getId());

        Map<String, ActorFilterOptionDto> actors = new LinkedHashMap<>();
        Set<String> categories = new LinkedHashSet<>();
        Set<String> types = new LinkedHashSet<>();
        Set<String> targetTypes = new LinkedHashSet<>();
        Set<String> statuses = new LinkedHashSet<>();

        for (ActivityEvent ev : visibleEvents) {
            if (ev.getActor() != null) {
                UUID uid = ev.getActor().getId();
                actors.computeIfAbsent(uid.toString(), k -> {
                    Employee e = empByUserId.get(uid);
                    return ActorFilterOptionDto.builder()
                            .userId(uid.toString())
                            .fullName(ev.getActor().getFullName())
                            .initials(computeInitials(ev.getActor().getFullName()))
                            .department(e != null ? e.getDepartmentName() : "Workspace")
                            .roleLabel(e != null ? e.getRoleTitle() : "Member")
                            .build();
                });
            }
            categories.add(resolveNormalizedCategory(ev));
            if (ev.getEventType() != null) types.add(ev.getEventType().name());
            if (ev.getEntityType() != null) targetTypes.add(ev.getEntityType().toUpperCase(Locale.ROOT));
            if (ev.getStatusTo() != null && !ev.getStatusTo().isBlank()) statuses.add(ev.getStatusTo().toUpperCase(Locale.ROOT));
        }

        List<String> teams = teamRepository.findByOrganizationIdOrderByCreatedAtDesc(ctx.organization().getId()).stream()
                .filter(t -> accessService.canViewTeam(ctx, t))
                .map(Team::getName)
                .distinct()
                .sorted()
                .toList();

        return ActivityFilterOptionsDto.builder()
                .employees(new ArrayList<>(actors.values()))
                .categories(new ArrayList<>(categories))
                .activityTypes(new ArrayList<>(types))
                .targetTypes(new ArrayList<>(targetTypes))
                .statuses(new ArrayList<>(statuses))
                .teams(teams)
                .build();
    }

    @Transactional
    public ActivityDetailResponseDto getActivityDetail(UUID projectId, UUID activityId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        ActivityEvent ev = activityEventRepository.findById(activityId)
                .orElseThrow(() -> new ResourceNotFoundException("Activity not found: " + activityId));
        if (!Objects.equals(ev.getOrganization().getId(), ctx.organization().getId())
                || ev.getProject() == null
                || !Objects.equals(ev.getProject().getId(), project.getId())) {
            throw new ResourceNotFoundException("Activity does not belong to this project");
        }
        if (!canViewProjectActivityEvent(ctx, ev, Map.of())) {
            throw new ForbiddenException("You do not have permission to view this activity record");
        }

        // Track individual read + mention read for caller
        if (!readRepository.existsByActivityEventIdAndUserId(ev.getId(), ctx.user().getId())) {
            readRepository.save(ProjectActivityRead.builder()
                    .id(UUID.randomUUID())
                    .organization(ctx.organization())
                    .project(project)
                    .activityEvent(ev)
                    .user(ctx.user())
                    .readAt(Instant.now())
                    .build());
        }
        mentionRepository.findByActivityEventIdAndMentionedUserId(ev.getId(), ctx.user().getId())
                .ifPresent(m -> {
                    if (!Boolean.TRUE.equals(m.getIsRead())) {
                        m.setIsRead(true);
                        m.setReadAt(Instant.now());
                        mentionRepository.save(m);
                    }
                });

        ZoneId zone = ZoneId.systemDefault();
        Map<UUID, ProjectActivityMention> mentionMap = loadUserMentionMap(ctx, project);
        Map<UUID, Employee> empByUserId = loadEmployeeMap(ctx.organization().getId());
        TargetAvailabilityCache targetsCache = loadTargetAvailability(project.getId());
        Instant cursorTs = cursorRepository
                .findByOrganizationIdAndProjectIdAndUserId(ctx.organization().getId(), project.getId(), ctx.user().getId())
                .map(UserProjectActivityCursor::getLastViewedAt)
                .orElse(null);

        List<ProjectActivityComment> comments = commentRepository.findByEventWithAuthor(
                ctx.organization().getId(), project.getId(), ev.getId());
        DateTimeFormatter commentTimeFmt = DateTimeFormatter.ofPattern("dd MMM, HH:mm").withZone(zone);
        List<ActivityCommentDto> commentDtos = comments.stream()
                .map(c -> ActivityCommentDto.builder()
                        .id(c.getId().toString())
                        .authorUserId(c.getAuthor() != null ? c.getAuthor().getId().toString() : null)
                        .authorName(c.getAuthor() != null ? c.getAuthor().getFullName() : "Member")
                        .authorInitials(computeInitials(c.getAuthor() != null ? c.getAuthor().getFullName() : "BR"))
                        .body(c.getBody())
                        .timeFormatted(commentTimeFmt.format(c.getCreatedAt()))
                        .createdAt(c.getCreatedAt())
                        .build())
                .toList();

        ActivityJournalItemDto itemDto = toItemDto(ctx, project, ev, mentionMap, Set.of(ev.getId()),
                cursorTs, empByUserId, Map.of(ev.getId(), (long) comments.size()), targetsCache, zone);

        TaskHistorySummaryDto taskHistory = buildTaskHistorySummary(ctx, ev);

        return ActivityDetailResponseDto.builder()
                .activity(itemDto)
                .fieldChanges(itemDto.getFieldChanges())
                .taskHistory(taskHistory)
                .comments(commentDtos)
                .canComment(project.getStatus() != ProjectStatus.CANCELLED)
                .canToggleImportance(canManageProjectImportance(ctx, project))
                .auditNotice("Activity records are immutable audit history entries preserved for project traceability.")
                .build();
    }

    @Transactional
    public ActivityCommentDto addActivityComment(UUID projectId, UUID activityId, AddActivityCommentRequestDto req) {
        if (req == null || req.getBody() == null || req.getBody().trim().isEmpty()) {
            throw new BadRequestException("Comment body is required");
        }
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new ForbiddenException("Comments cannot be added to an archived/cancelled project");
        }
        ActivityEvent ev = activityEventRepository.findById(activityId)
                .orElseThrow(() -> new ResourceNotFoundException("Activity not found: " + activityId));
        if (!Objects.equals(ev.getOrganization().getId(), ctx.organization().getId())
                || ev.getProject() == null
                || !Objects.equals(ev.getProject().getId(), project.getId())) {
            throw new ResourceNotFoundException("Activity does not belong to this project");
        }
        if (!canViewProjectActivityEvent(ctx, ev, Map.of())) {
            throw new ForbiddenException("You do not have permission to comment on this activity");
        }

        ProjectActivityComment saved = commentRepository.save(ProjectActivityComment.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .project(project)
                .activityEvent(ev)
                .author(ctx.user())
                .body(req.getBody().trim())
                .createdAt(Instant.now())
                .build());

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM, HH:mm").withZone(ZoneId.systemDefault());
        return ActivityCommentDto.builder()
                .id(saved.getId().toString())
                .authorUserId(ctx.user().getId().toString())
                .authorName(ctx.user().getFullName())
                .authorInitials(computeInitials(ctx.user().getFullName()))
                .body(saved.getBody())
                .timeFormatted(fmt.format(saved.getCreatedAt()))
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Transactional
    public ActivityJournalItemDto updateImportance(UUID projectId, UUID activityId, UpdateImportanceRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        if (!canManageProjectImportance(ctx, project)) {
            throw new ForbiddenException("Only project leads, department heads, managers, admins, or owners can update activity importance");
        }

        ActivityEvent ev = activityEventRepository.findById(activityId)
                .orElseThrow(() -> new ResourceNotFoundException("Activity not found: " + activityId));
        if (!Objects.equals(ev.getOrganization().getId(), ctx.organization().getId())
                || ev.getProject() == null
                || !Objects.equals(ev.getProject().getId(), project.getId())) {
            throw new ResourceNotFoundException("Activity does not belong to this project");
        }

        boolean nextVal = req != null && req.getImportant() != null ? req.getImportant() : !ev.isImportant();
        boolean prevVal = ev.isImportant();
        ev.setIsImportant(nextVal);
        ev = activityEventRepository.save(ev);

        auditLogService.record(
                ctx.organization(),
                ctx.user(),
                ctx.role(),
                "PROJECT_ACTIVITY_IMPORTANCE_UPDATED",
                "ACTIVITY_EVENT",
                ev.getId(),
                Map.of("isImportant", prevVal),
                Map.of("isImportant", nextVal),
                "Updated project activity importance");

        ZoneId zone = ZoneId.systemDefault();
        return toItemDto(ctx, project, ev, loadUserMentionMap(ctx, project), Set.of(), null,
                loadEmployeeMap(ctx.organization().getId()), Map.of(), loadTargetAvailability(project.getId()), zone);
    }

    @Transactional
    public LastVisitSummaryDto updateReadCursor(UUID projectId, UpdateReadCursorRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = requireAccessibleProject(ctx, projectId);
        Organization org = ctx.organization();
        User user = ctx.user();

        Instant targetTs = (req != null && req.getLastViewedAt() != null) ? req.getLastViewedAt() : Instant.now();
        UUID targetActivityId = null;
        if (req != null && req.getLastViewedActivityId() != null && !req.getLastViewedActivityId().isBlank()) {
            try {
                targetActivityId = UUID.fromString(req.getLastViewedActivityId().trim());
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed optional cursor ID
            }
        }

        UserProjectActivityCursor cursor = cursorRepository
                .findByOrganizationIdAndProjectIdAndUserId(org.getId(), project.getId(), user.getId())
                .orElseGet(() -> UserProjectActivityCursor.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .project(project)
                        .user(user)
                        .build());

        if (cursor.getLastViewedAt() == null || targetTs.isAfter(cursor.getLastViewedAt())) {
            cursor.setLastViewedAt(targetTs);
        }
        if (targetActivityId != null) {
            cursor.setLastViewedActivityId(targetActivityId);
        }
        cursor.setUpdatedAt(Instant.now());
        cursorRepository.save(cursor);

        if (req == null || Boolean.TRUE.equals(req.getMarkMentionsRead())) {
            for (ProjectActivityMention m : mentionRepository
                    .findByOrganizationIdAndProjectIdAndMentionedUserId(org.getId(), project.getId(), user.getId())) {
                if (!Boolean.TRUE.equals(m.getIsRead())) {
                    m.setIsRead(true);
                    m.setReadAt(Instant.now());
                    mentionRepository.save(m);
                }
            }
        }

        List<ActivityEvent> visibleEvents = loadVisibleProjectEvents(ctx, project);
        Map<UUID, ProjectActivityMention> mentionMap = loadUserMentionMap(ctx, project);
        return computeLastVisitSummary(ctx, project, visibleEvents, mentionMap, cursor.getLastViewedAt());
    }

    @Transactional(readOnly = true)
    public byte[] exportActivities(UUID projectId, FeedFilterQuery query, String format) {
        FeedFilterQuery exportQuery = new FeedFilterQuery(
                query.tab(), query.searchQuery(), query.dateRange(), query.from(), query.to(),
                query.actorUserId(), query.category(), query.activityType(), query.importance(),
                query.targetType(), query.status(), query.sort(), null, 500
        );
        ProjectActivityFeedResponseDto feed = getActivitiesFeed(projectId, exportQuery);
        if ("pdf".equalsIgnoreCase(format)) {
            String summary = (query.tab() != null ? query.tab() : "ALL")
                    + (query.dateRange() != null ? " / " + query.dateRange() : "");
            return exportService.exportPdf(feed.getHeader(), feed.getActivities(), summary);
        }
        return exportService.exportCsv(feed.getHeader(), feed.getActivities());
    }

    // -------------------------------------------------------------------------
    // Internal Helpers
    // -------------------------------------------------------------------------

    private Project requireAccessibleProject(AccessContext ctx, UUID projectId) {
        if (projectId == null) {
            throw new BadRequestException("Project ID is required");
        }
        Project project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to view activity for this project");
        }
        return project;
    }

    private List<ActivityEvent> loadVisibleProjectEvents(AccessContext ctx, Project project) {
        Map<UUID, ProjectActivityMention> mentionMap = loadUserMentionMap(ctx, project);
        return activityEventRepository
                .findByOrganizationIdAndProjectIdOrderByEventTimestampDesc(ctx.organization().getId(), project.getId())
                .stream()
                .filter(ev -> canViewProjectActivityEvent(ctx, ev, mentionMap))
                .toList();
    }

    private boolean canViewProjectActivityEvent(AccessContext ctx, ActivityEvent ev, Map<UUID, ProjectActivityMention> mentionMap) {
        if (!accessService.canViewActivityEvent(ctx, ev)) {
            return false;
        }
        String scope = ev.getVisibilityScope() != null ? ev.getVisibilityScope().toUpperCase(Locale.ROOT) : "PROJECT";
        if ("RESTRICTED".equals(scope)) {
            if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
                return true;
            }
            boolean isActor = ev.getActor() != null && Objects.equals(ev.getActor().getId(), ctx.user().getId());
            boolean isMentioned = mentionMap.containsKey(ev.getId());
            return isActor || isMentioned;
        }
        return true;
    }

    private Map<UUID, ProjectActivityMention> loadUserMentionMap(AccessContext ctx, Project project) {
        return mentionRepository
                .findByOrganizationIdAndProjectIdAndMentionedUserId(ctx.organization().getId(), project.getId(), ctx.user().getId())
                .stream()
                .filter(m -> m.getActivityEvent() != null)
                .collect(Collectors.toMap(m -> m.getActivityEvent().getId(), m -> m, (a, b) -> a));
    }

    private Set<UUID> loadUserReadEventIds(AccessContext ctx, Project project) {
        return readRepository
                .findByOrganizationIdAndProjectIdAndUserId(ctx.organization().getId(), project.getId(), ctx.user().getId())
                .stream()
                .filter(r -> r.getActivityEvent() != null)
                .map(r -> r.getActivityEvent().getId())
                .collect(Collectors.toSet());
    }

    private Map<UUID, Employee> loadEmployeeMap(UUID orgId) {
        Map<UUID, Employee> map = new HashMap<>();
        for (Employee emp : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (emp.getUser() != null) {
                map.putIfAbsent(emp.getUser().getId(), emp);
            }
        }
        return map;
    }

    private Map<UUID, Long> loadCommentCounts(List<ActivityEvent> events) {
        Map<UUID, Long> map = new HashMap<>();
        for (ActivityEvent ev : events) {
            long c = commentRepository.countByActivityEventId(ev.getId());
            if (c > 0) map.put(ev.getId(), c);
        }
        return map;
    }

    private record TargetAvailabilityCache(
            Set<UUID> taskIds,
            Map<UUID, String> taskTitles,
            Set<UUID> milestoneIds,
            Map<UUID, String> milestoneNames,
            Set<UUID> docIds,
            Map<UUID, String> docTitles
    ) {}

    private TargetAvailabilityCache loadTargetAvailability(UUID projectId) {
        List<Task> tasks = taskRepository.findByProjectIdWithDetails(projectId);
        Set<UUID> taskIds = new HashSet<>();
        Map<UUID, String> taskTitles = new HashMap<>();
        for (Task t : tasks) {
            taskIds.add(t.getId());
            taskTitles.put(t.getId(), t.getTitle());
        }

        List<ProjectMilestone> milestones = milestoneRepository.findByProjectIdOrderBySeqNumAsc(projectId);
        Set<UUID> milestoneIds = new HashSet<>();
        Map<UUID, String> milestoneNames = new HashMap<>();
        for (ProjectMilestone m : milestones) {
            milestoneIds.add(m.getId());
            milestoneNames.put(m.getId(), m.getName());
        }

        List<ProjectDocument> docs = documentRepository.findByProjectIdWithAuthor(projectId);
        Set<UUID> docIds = new HashSet<>();
        Map<UUID, String> docTitles = new HashMap<>();
        for (ProjectDocument d : docs) {
            docIds.add(d.getId());
            docTitles.put(d.getId(), d.getTitle());
        }
        return new TargetAvailabilityCache(taskIds, taskTitles, milestoneIds, milestoneNames, docIds, docTitles);
    }

    private record DateWindow(LocalDate startDate, LocalDate endDate) {}

    private DateWindow resolveDateWindow(String range, LocalDate from, LocalDate to, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        if (from != null || to != null) {
            return new DateWindow(from, to);
        }
        if (range == null || range.isBlank() || "ALL".equalsIgnoreCase(range)) {
            return new DateWindow(null, null);
        }
        return switch (range.trim().toUpperCase(Locale.ROOT)) {
            case "TODAY" -> new DateWindow(today, today);
            case "LAST_7_DAYS", "7_DAYS" -> new DateWindow(today.minusDays(6), today);
            case "LAST_30_DAYS", "30_DAYS" -> new DateWindow(today.minusDays(29), today);
            case "PREV_WEEK", "PREVIOUS_WEEK", "WEEK" -> {
                LocalDate thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate prevMonday = thisMonday.minusWeeks(1);
                LocalDate prevSunday = prevMonday.plusDays(6);
                yield new DateWindow(prevMonday, prevSunday);
            }
            case "PREV_MONTH", "PREVIOUS_MONTH", "MONTH" -> {
                LocalDate firstPrev = today.minusMonths(1).withDayOfMonth(1);
                LocalDate lastPrev = firstPrev.withDayOfMonth(firstPrev.lengthOfMonth());
                yield new DateWindow(firstPrev, lastPrev);
            }
            default -> new DateWindow(null, null);
        };
    }

    private boolean matchesWindow(ActivityEvent ev, DateWindow window, ZoneId zone) {
        if (window.startDate() == null && window.endDate() == null) return true;
        Instant ts = ev.getEventTimestamp() != null ? ev.getEventTimestamp() : Instant.now();
        LocalDate d = LocalDate.ofInstant(ts, zone);
        if (window.startDate() != null && d.isBefore(window.startDate())) return false;
        if (window.endDate() != null && d.isAfter(window.endDate())) return false;
        return true;
    }

    private boolean matchesSecondaryFilters(ActivityEvent ev, FeedFilterQuery q, Map<UUID, Employee> empByUserId) {
        if (q.actorUserId() != null) {
            if (ev.getActor() == null || !Objects.equals(ev.getActor().getId(), q.actorUserId())) {
                return false;
            }
        }
        if (q.category() != null && !q.category().isBlank()) {
            String filterCat = q.category().trim().toLowerCase(Locale.ROOT);
            String evKey = ev.getCategoryKey() != null ? ev.getCategoryKey().toLowerCase(Locale.ROOT) : "";
            String normCat = resolveNormalizedCategory(ev).toLowerCase(Locale.ROOT);
            if (!evKey.equals(filterCat) && !normCat.equals(filterCat)
                    && !(filterCat.equals("tasks") && ("task".equals(normCat) || "assignment".equals(normCat) || "blocker".equals(normCat)))
                    && !(filterCat.equals("decisions") && "approval".equals(normCat))
                    && !(filterCat.equals("milestones") && "milestone".equals(normCat))
                    && !(filterCat.equals("documents") && "document".equals(normCat))
                    && !(filterCat.equals("comments") && "comment".equals(normCat))
                    && !(filterCat.equals("deadlines") && "deadline".equals(normCat))) {
                return false;
            }
        }
        if (q.activityType() != null && !q.activityType().isBlank()) {
            if (ev.getEventType() == null || !ev.getEventType().name().equalsIgnoreCase(q.activityType().trim())) {
                return false;
            }
        }
        if (q.importance() != null && !q.importance().isBlank()) {
            if ("IMPORTANT".equalsIgnoreCase(q.importance()) && !ev.isImportant()) return false;
            if ("NORMAL".equalsIgnoreCase(q.importance()) && ev.isImportant()) return false;
        }
        if (q.targetType() != null && !q.targetType().isBlank()) {
            if (ev.getEntityType() == null || !ev.getEntityType().equalsIgnoreCase(q.targetType().trim())) {
                return false;
            }
        }
        if (q.status() != null && !q.status().isBlank()) {
            String s = ev.getStatusTo() != null ? ev.getStatusTo() : ev.getBadgeType();
            if (s == null || !s.toUpperCase(Locale.ROOT).contains(q.status().trim().toUpperCase(Locale.ROOT))) {
                return false;
            }
        }
        if (q.searchQuery() != null && !q.searchQuery().isBlank()) {
            String needle = q.searchQuery().trim().toLowerCase(Locale.ROOT);
            Employee actorEmp = ev.getActor() != null ? empByUserId.get(ev.getActor().getId()) : null;
            String haystack = String.join(" ",
                    safe(ev.getTitle()),
                    safe(ev.getDescription()),
                    safe(ev.getTargetTitle()),
                    safe(ev.getTargetCode()),
                    safe(ev.getSubMeta()),
                    safe(ev.getQuotePreview()),
                    safe(resolveNormalizedCategory(ev)),
                    ev.getEventType() != null ? ev.getEventType().name() : "",
                    ev.getActor() != null ? safe(ev.getActor().getFullName()) : "",
                    actorEmp != null ? safe(actorEmp.getDepartmentName()) : ""
            ).toLowerCase(Locale.ROOT);
            if (!haystack.contains(needle)) return false;
        }
        return true;
    }

    private ActivityJournalItemDto toItemDto(
            AccessContext ctx,
            Project project,
            ActivityEvent ev,
            Map<UUID, ProjectActivityMention> mentionMap,
            Set<UUID> readIds,
            Instant lastViewedAt,
            Map<UUID, Employee> empByUserId,
            Map<UUID, Long> commentCounts,
            TargetAvailabilityCache targetsCache,
            ZoneId zone
    ) {
        Instant ts = ev.getEventTimestamp() != null ? ev.getEventTimestamp() : Instant.now();
        String timeStr = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH).withZone(zone).format(ts);
        String dateStr = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH).withZone(zone).format(ts);
        String fullDate = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone).format(ts);

        String actorName = ev.getActor() != null && ev.getActor().getFullName() != null
                ? ev.getActor().getFullName() : "Workspace Member";
        Employee actorEmp = ev.getActor() != null ? empByUserId.get(ev.getActor().getId()) : null;
        String actorDept = actorEmp != null && actorEmp.getDepartmentName() != null ? actorEmp.getDepartmentName() : "Workspace";
        String actorRole = actorEmp != null && actorEmp.getRoleTitle() != null ? actorEmp.getRoleTitle() : "Member";

        ProjectActivityMention mentionRow = mentionMap.get(ev.getId());
        boolean isUserMention = mentionRow != null || isLegacyMentionForUser(ev, ctx.user());
        boolean mentionUnread = mentionRow != null && !Boolean.TRUE.equals(mentionRow.getIsRead());
        boolean isNew = lastViewedAt == null || ts.isAfter(lastViewedAt);

        String targetType = ev.getEntityType() != null ? ev.getEntityType().toUpperCase(Locale.ROOT) : "PROJECT";
        UUID targetId = ev.getEntityId();
        boolean targetAvailable = true;
        String targetName = ev.getTargetTitle();
        if ("TASK".equals(targetType) && targetId != null) {
            targetAvailable = targetsCache.taskIds().contains(targetId);
            if (targetAvailable && (targetName == null || targetName.isBlank())) {
                targetName = targetsCache.taskTitles().get(targetId);
            }
        } else if ("MILESTONE".equals(targetType) && targetId != null) {
            targetAvailable = targetsCache.milestoneIds().contains(targetId);
            if (targetAvailable && (targetName == null || targetName.isBlank())) {
                targetName = targetsCache.milestoneNames().get(targetId);
            }
        } else if ("DOCUMENT".equals(targetType) && targetId != null) {
            targetAvailable = targetsCache.docIds().contains(targetId);
            if (targetAvailable && (targetName == null || targetName.isBlank())) {
                targetName = targetsCache.docTitles().get(targetId);
            }
        }

        String category = resolveNormalizedCategory(ev);
        List<FieldChangeDto> fieldChanges = parseFieldChanges(ev);

        return ActivityJournalItemDto.builder()
                .id(ev.getId().toString())
                .projectId(project.getId().toString())
                .projectName(project.getName())
                .activityType(ev.getEventType() != null ? ev.getEventType().name() : "PROJECT_UPDATED")
                .category(category)
                .categoryKey(ev.getCategoryKey() != null ? ev.getCategoryKey() : mapCategoryKey(category))
                .title(ev.getTitle())
                .description(ev.getDescription())
                .statusFrom(ev.getStatusFrom())
                .statusTo(ev.getStatusTo())
                .targetType(targetType)
                .targetId(targetId != null ? targetId.toString() : null)
                .targetCode(ev.getTargetCode())
                .targetName(targetName)
                .targetAvailable(targetAvailable)
                .oldValue(ev.getOldValue())
                .newValue(ev.getNewValue())
                .fieldChanges(fieldChanges)
                .actorUserId(ev.getActor() != null ? ev.getActor().getId().toString() : null)
                .actorName(actorName)
                .actorInitials(computeInitials(actorName))
                .actorDepartment(actorDept)
                .actorRoleLabel(actorRole)
                .actorTeam(actorDept + " · " + actorRole)
                .avatarColor("#18181b")
                .dotColor(ev.getDotColor() != null ? ev.getDotColor() : "blue")
                .iconType(ev.getIconType() != null ? ev.getIconType() : "check-circle")
                .iconBgClass(ev.getIconBgClass() != null ? ev.getIconBgClass() : "icon-bg-blue")
                .isImportant(ev.isImportant())
                .isMention(isUserMention)
                .mentionUnread(mentionUnread)
                .isNewSinceLastVisit(isNew)
                .isRead(readIds.contains(ev.getId()) || !isNew)
                .canToggleImportance(canManageProjectImportance(ctx, project))
                .commentCount(commentCounts.getOrDefault(ev.getId(), 0L))
                .actionLabel(ev.getActionLabel() != null ? ev.getActionLabel() : defaultActionLabel(ev, targetType))
                .actionType(ev.getActionType() != null ? ev.getActionType() : targetType.toLowerCase(Locale.ROOT))
                .actionTargetId(ev.getActionTargetId() != null ? ev.getActionTargetId()
                        : (targetId != null ? targetId.toString() : project.getId().toString()))
                .timeFormatted(timeStr)
                .dateFormatted(dateStr)
                .fullDate(fullDate)
                .createdAt(ts)
                .build();
    }

    private LastVisitSummaryDto computeLastVisitSummary(
            AccessContext ctx,
            Project project,
            List<ActivityEvent> visibleEvents,
            Map<UUID, ProjectActivityMention> mentionMap,
            Instant lastViewedAt
    ) {
        long tasksCompleted = 0;
        long assignmentsChanged = 0;
        long milestonesCompleted = 0;
        long deadlinesUpdated = 0;
        long other = 0;
        long unreadMentions = mentionRepository.countByOrganizationIdAndProjectIdAndMentionedUserIdAndIsReadFalse(
                ctx.organization().getId(), project.getId(), ctx.user().getId());

        long newCount = 0;
        for (ActivityEvent ev : visibleEvents) {
            Instant ts = ev.getEventTimestamp() != null ? ev.getEventTimestamp() : Instant.now();
            boolean isNew = lastViewedAt == null || ts.isAfter(lastViewedAt);
            if (!isNew) continue;
            newCount++;
            String typeName = ev.getEventType() != null ? ev.getEventType().name() : "";
            if ("TASK_COMPLETED".equals(typeName)) tasksCompleted++;
            else if (typeName.contains("ASSIGN") || "PROJECT_LEAD_CHANGED".equals(typeName)) assignmentsChanged++;
            else if ("MILESTONE_COMPLETED".equals(typeName)) milestonesCompleted++;
            else if ("PROJECT_DEADLINE_CHANGED".equals(typeName)) deadlinesUpdated++;
            else other++;
        }

        List<String> parts = new ArrayList<>();
        if (tasksCompleted > 0) parts.add(tasksCompleted + " task" + (tasksCompleted == 1 ? "" : "s") + " completed");
        if (assignmentsChanged > 0) parts.add(assignmentsChanged + " assignment update" + (assignmentsChanged == 1 ? "" : "s"));
        if (milestonesCompleted > 0) parts.add(milestonesCompleted + " milestone" + (milestonesCompleted == 1 ? "" : "s") + " completed");
        if (deadlinesUpdated > 0) parts.add(deadlinesUpdated + " deadline change" + (deadlinesUpdated == 1 ? "" : "s"));
        if (unreadMentions > 0) parts.add(unreadMentions + " unread mention" + (unreadMentions == 1 ? "" : "s"));
        if (parts.isEmpty() && newCount > 0) {
            parts.add(newCount + " project activity event" + (newCount == 1 ? "" : "s"));
        }

        String title = newCount == 0
                ? "All caught up"
                : newCount + " new activit" + (newCount == 1 ? "y" : "ies");
        String desc = parts.isEmpty()
                ? (unreadMentions > 0 ? unreadMentions + " unread mention(s) waiting for review." : "Since your previous visit to this project.")
                : String.join(" · ", parts) + ".";

        return LastVisitSummaryDto.builder()
                .count(newCount)
                .tasksCompleted(tasksCompleted)
                .assignmentsChanged(assignmentsChanged)
                .milestonesCompleted(milestonesCompleted)
                .unreadMentions(unreadMentions)
                .deadlinesUpdated(deadlinesUpdated)
                .otherUpdates(other)
                .lastViewedAt(lastViewedAt)
                .title(title)
                .description(desc)
                .actionLabel(newCount > 0 ? "Review new activity" : "Refresh activity")
                .build();
    }

    private CategoryCountsDto computeCategoryCounts(List<ActivityJournalItemDto> items) {
        long milestones = 0, decisions = 0, tasks = 0, docs = 0, comments = 0, files = 0, mentions = 0, deadlines = 0, team = 0, timeTracking = 0;
        for (ActivityJournalItemDto it : items) {
            String key = it.getCategoryKey() != null ? it.getCategoryKey().toLowerCase(Locale.ROOT) : "";
            switch (key) {
                case "milestones" -> milestones++;
                case "decisions" -> decisions++;
                case "tasks" -> tasks++;
                case "documents" -> docs++;
                case "comments" -> comments++;
                case "files" -> files++;
                case "deadlines" -> deadlines++;
                case "team" -> team++;
                case "time" -> timeTracking++;
                default -> { /* ignore */ }
            }
            if (it.isMention()) mentions++;
        }
        return CategoryCountsDto.builder()
                .milestones(milestones)
                .decisions(decisions)
                .tasks(tasks)
                .documents(docs)
                .comments(comments)
                .files(files)
                .mentions(mentions)
                .deadlines(deadlines)
                .team(team)
                .timeTracking(timeTracking)
                .build();
    }

    private List<ActivityDateGroupDto> buildDateGroups(List<ActivityJournalItemDto> items, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        LocalDate yesterday = today.minusDays(1);
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("dd").withZone(zone);
        DateTimeFormatter myFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH).withZone(zone);
        DateTimeFormatter wkFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH).withZone(zone);
        DateTimeFormatter headerFmt = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH).withZone(zone);

        Map<String, List<ActivityJournalItemDto>> grouped = new LinkedHashMap<>();
        for (ActivityJournalItemDto it : items) {
            grouped.computeIfAbsent(it.getFullDate(), k -> new ArrayList<>()).add(it);
        }
        List<ActivityDateGroupDto> groups = new ArrayList<>();
        for (Map.Entry<String, List<ActivityJournalItemDto>> entry : grouped.entrySet()) {
            Instant firstTs = entry.getValue().get(0).getCreatedAt();
            LocalDate localDate = LocalDate.ofInstant(firstTs, zone);
            String wk = localDate.equals(today) ? "TODAY" : (localDate.equals(yesterday) ? "YESTERDAY" : wkFmt.format(firstTs).toUpperCase(Locale.ENGLISH));
            String header = (localDate.equals(today) ? "Today · " : (localDate.equals(yesterday) ? "Yesterday · " : ""))
                    + headerFmt.format(firstTs);
            groups.add(ActivityDateGroupDto.builder()
                    .dayNumber(dayFmt.format(firstTs))
                    .monthYear(myFmt.format(firstTs).toUpperCase(Locale.ENGLISH))
                    .weekday(wk)
                    .fullDate(entry.getKey())
                    .displayHeader(header)
                    .events(entry.getValue())
                    .build());
        }
        return groups;
    }

    private ProjectHeaderDto buildProjectHeader(AccessContext ctx, Project project) {
        String deptName = "General";
        if (project.getDepartmentId() != null) {
            deptName = departmentRepository.findById(project.getDepartmentId())
                    .map(Department::getName)
                    .orElse("General");
        }
        String teamName = project.getTeamName() != null && !project.getTeamName().isBlank()
                ? project.getTeamName()
                : (project.getTeamId() != null
                        ? teamRepository.findById(project.getTeamId()).map(Team::getName).orElse("Assigned Team")
                        : "Cross-functional");

        List<Task> projectTasks = taskRepository.findByProjectIdWithDetails(project.getId());
        int progress = project.getProgress() != null ? project.getProgress() : 0;
        if (!projectTasks.isEmpty() && progress == 0) {
            long done = projectTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
            progress = (int) Math.round((done * 100.0) / projectTasks.size());
        }

        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        Long daysRemaining = project.getDueDate() != null ? ChronoUnit.DAYS.between(today, project.getDueDate()) : null;
        boolean overdue = daysRemaining != null && daysRemaining < 0 && project.getStatus() != ProjectStatus.COMPLETED;
        String dueFormatted = project.getDueDate() != null
                ? project.getDueDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
                : "No deadline";

        boolean canEditDeadline = canManageProjectImportance(ctx, project);
        boolean archived = project.getStatus() == ProjectStatus.CANCELLED || project.getStatus() == ProjectStatus.COMPLETED;

        return ProjectHeaderDto.builder()
                .projectId(project.getId().toString())
                .projectCode(project.getProjectCode())
                .projectName(project.getName())
                .projectStatus(project.getStatus() != null ? project.getStatus().name() : "ACTIVE")
                .health(project.getHealth() != null ? project.getHealth() : "ON_TRACK")
                .archived(archived)
                .departmentName(deptName)
                .teamName(teamName)
                .projectLeadName(project.getTeamLead() != null ? project.getTeamLead().getFullName()
                        : (project.getOwner() != null ? project.getOwner().getFullName() : "Unassigned"))
                .ownerName(project.getOwner() != null ? project.getOwner().getFullName() : "Unassigned")
                .startDate(project.getStartDate() != null ? project.getStartDate().toString() : null)
                .dueDate(project.getDueDate() != null ? project.getDueDate().toString() : null)
                .dueDateFormatted(dueFormatted)
                .daysRemaining(daysRemaining)
                .overdue(overdue)
                .progress(progress)
                .canEditDeadline(canEditDeadline)
                .canManageImportance(canEditDeadline)
                .canComment(project.getStatus() != ProjectStatus.CANCELLED)
                .build();
    }

    private TaskHistorySummaryDto buildTaskHistorySummary(AccessContext ctx, ActivityEvent ev) {
        if (!"TASK".equalsIgnoreCase(ev.getEntityType()) || ev.getEntityId() == null) {
            return null;
        }
        Optional<Task> taskOpt = taskRepository.findById(ev.getEntityId());
        if (taskOpt.isEmpty()) return null;
        Task t = taskOpt.get();
        if (!Objects.equals(t.getOrganization().getId(), ctx.organization().getId())) return null;
        if (!accessService.canViewTask(ctx, t)) return null;

        List<TaskStatusHistory> history = taskStatusHistoryRepository.findByTaskIdOrderByChangedAtAsc(t.getId());
        List<Map<String, Object>> historyRows = new ArrayList<>();
        for (TaskStatusHistory h : history) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fromStatus", h.getFromStatus());
            row.put("toStatus", h.getToStatus());
            row.put("changedBy", h.getChangedByUser() != null ? h.getChangedByUser().getFullName() : "System");
            row.put("note", h.getNote());
            row.put("changedAt", h.getChangedAt());
            historyRows.add(row);
        }

        List<TaskAssignment> assignments = taskAssignmentRepository.findByTaskIdAndIsActiveTrue(t.getId());
        String currentAssignee = t.getAssignee() != null ? t.getAssignee().getFullName()
                : (!assignments.isEmpty() && assignments.get(0).getUser() != null ? assignments.get(0).getUser().getFullName() : "Unassigned");

        long trackedMinutes = timeEntryRepository
                .findByUserInDateRange(
                        ctx.organization().getId(),
                        t.getAssignee() != null ? t.getAssignee().getId() : ctx.user().getId(),
                        LocalDate.now().minusYears(2),
                        LocalDate.now().plusDays(1))
                .stream()
                .filter(te -> te.getTask() != null && Objects.equals(te.getTask().getId(), t.getId()))
                .mapToLong(TimeEntry::getDurationMinutes)
                .sum();

        return TaskHistorySummaryDto.builder()
                .taskId(t.getId().toString())
                .title(t.getTitle())
                .status(t.getStatus() != null ? t.getStatus().name() : "TODO")
                .currentAssignee(currentAssignee)
                .dueDate(t.getDueDate() != null ? t.getDueDate().toString() : null)
                .createdAt(t.getCreatedAt())
                .completedAt(t.getCompletedAt())
                .trackedMinutes(trackedMinutes)
                .historyEntries(historyRows)
                .build();
    }

    private boolean canManageProjectImportance(AccessContext ctx, Project project) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        UUID uid = ctx.user().getId();
        if ((project.getOwner() != null && Objects.equals(project.getOwner().getId(), uid))
                || (project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), uid))) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.canViewProject(ctx, project);
        }
        return accessService.canEditProject(ctx, project);
    }

    private boolean isLegacyMentionForUser(ActivityEvent ev, User user) {
        if (!ev.isMention() || user == null) return false;
        String text = (safe(ev.getDescription()) + " " + safe(ev.getQuotePreview()) + " " + safe(ev.getTitle())).toLowerCase(Locale.ROOT);
        String name = safe(user.getFullName()).toLowerCase(Locale.ROOT);
        String email = safe(user.getEmail()).toLowerCase(Locale.ROOT);
        return (!name.isBlank() && text.contains(name)) || (!email.isBlank() && text.contains(email)) || !text.contains("@");
    }

    private List<FieldChangeDto> parseFieldChanges(ActivityEvent ev) {
        List<FieldChangeDto> list = new ArrayList<>();
        Map<String, Object> oldMap = parseJsonMap(ev.getOldValue());
        Map<String, Object> newMap = parseJsonMap(ev.getNewValue());
        if (!oldMap.isEmpty() || !newMap.isEmpty()) {
            Set<String> keys = new LinkedHashSet<>();
            keys.addAll(oldMap.keySet());
            keys.addAll(newMap.keySet());
            for (String k : keys) {
                list.add(FieldChangeDto.builder()
                        .field(k)
                        .previousValue(oldMap.get(k) != null ? String.valueOf(oldMap.get(k)) : "—")
                        .updatedValue(newMap.get(k) != null ? String.valueOf(newMap.get(k)) : "—")
                        .build());
            }
            return list;
        }
        if (ev.getStatusFrom() != null || ev.getStatusTo() != null) {
            list.add(FieldChangeDto.builder()
                    .field("Status")
                    .previousValue(safe(ev.getStatusFrom()))
                    .updatedValue(safe(ev.getStatusTo()))
                    .build());
        } else if (ev.getOldValue() != null || ev.getNewValue() != null) {
            list.add(FieldChangeDto.builder()
                    .field(resolveNormalizedCategory(ev))
                    .previousValue(ev.getOldValue() != null ? ev.getOldValue() : "—")
                    .updatedValue(ev.getNewValue() != null ? ev.getNewValue() : "—")
                    .build());
        }
        return list;
    }

    private Map<String, Object> parseJsonMap(String json) {
        if (json == null || !json.trim().startsWith("{")) return Map.of();
        try {
            return MAPPER.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String normalizeTab(String tab) {
        if (tab == null || tab.isBlank()) return "ALL";
        String up = tab.trim().toUpperCase(Locale.ROOT);
        if ("IMPORTANT".equals(up) || "MENTIONS".equals(up)) return up;
        return "ALL";
    }

    private int resolveCursorStartIndex(List<ActivityJournalItemDto> items, String cursor, boolean oldestFirst) {
        if (cursor == null || cursor.isBlank()) return 0;
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = decoded.split("\\|");
            if (parts.length == 2) {
                String lastId = parts[1];
                for (int i = 0; i < items.size(); i++) {
                    if (lastId.equals(items.get(i).getId())) {
                        return i + 1;
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // fallback to beginning
        }
        return 0;
    }

    private String encodeCursor(ActivityJournalItemDto item) {
        String raw = item.getCreatedAt().toEpochMilli() + "|" + item.getId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static String resolveNormalizedCategory(ActivityEvent ev) {
        if (ev.getCategory() != null && !ev.getCategory().isBlank()) {
            return ev.getCategory().toUpperCase(Locale.ROOT);
        }
        String key = ev.getCategoryKey() != null ? ev.getCategoryKey().toLowerCase(Locale.ROOT) : "";
        return switch (key) {
            case "milestones" -> "MILESTONE";
            case "decisions" -> "APPROVAL";
            case "tasks" -> "TASK";
            case "documents", "files" -> "DOCUMENT";
            case "comments" -> "COMMENT";
            default -> ev.getEntityType() != null ? ev.getEntityType().toUpperCase(Locale.ROOT) : "PROJECT";
        };
    }

    private static String mapCategoryKey(String category) {
        return switch (category) {
            case "MILESTONE" -> "milestones";
            case "APPROVAL" -> "decisions";
            case "DOCUMENT" -> "documents";
            case "COMMENT" -> "comments";
            case "DEADLINE" -> "deadlines";
            case "EMPLOYEE" -> "team";
            case "TIME_TRACKING" -> "time";
            default -> "tasks";
        };
    }

    private static String defaultActionLabel(ActivityEvent ev, String targetType) {
        return switch (targetType) {
            case "TASK" -> "View task";
            case "MILESTONE" -> "View milestone";
            case "DOCUMENT" -> "View document";
            default -> "View details";
        };
    }

    private static String computeInitials(String name) {
        if (name == null || name.isBlank()) return "BR";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ENGLISH);
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ENGLISH);
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }
}
