package com.brick.workspace.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.DecisionStatus;
import com.brick.project.entity.ProjectDecision;
import com.brick.project.entity.ProjectDocument;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectDecisionRepository;
import com.brick.project.repository.ProjectDocumentRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.workspace.dto.WorkspaceDataDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class WorkspaceService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_LABEL_FMT = DateTimeFormatter.ofPattern("dd MMM");

    private final ProjectDocumentRepository projectDocumentRepository;
    private final ActivityEventRepository activityEventRepository;
    private final DailyUpdateRepository dailyUpdateRepository;
    private final ProjectRepository projectRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final TaskRepository taskRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationAccessService accessService;

    @Transactional(readOnly = true)
    public WorkspaceDataDto getWorkspaceData() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User currentUser = ctx.user();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);

        List<ProjectDocument> docs = projectDocumentRepository.findByOrganizationId(org.getId()).stream()
                .filter(d -> {
                    if (d.getProject() != null) {
                        return accessService.canViewProject(ctx, d.getProject());
                    }
                    if (currentUser != null && d.getAuthor() != null
                            && d.getAuthor().getId().equals(currentUser.getId())) {
                        return true;
                    }
                    if (isCompanyCategory(d)) {
                        return true;
                    }
                    return d.getAuthor() == null || accessService.canViewUserInHierarchy(ctx, d.getAuthor());
                })
                .toList();
        List<ActivityEvent> events = activityEventRepository.findRecentByOrganizationId(org.getId(), PageRequest.of(0, 30))
                .stream()
                .filter(ev -> accessService.canViewActivityEvent(ctx, ev))
                .limit(10)
                .toList();
        List<DailyUpdate> todayUpdates = dailyUpdateRepository.findByOrganizationIdAndUpdateDateOrderByCreatedAtDesc(org.getId(), today)
                .stream()
                .filter(u -> u.getUser() == null
                        || (currentUser != null && u.getUser().getId().equals(currentUser.getId()))
                        || accessService.canViewUserInHierarchy(ctx, u.getUser()))
                .toList();
        List<ProjectDecision> orgDecisions = projectDecisionRepository.findByOrganizationId(org.getId()).stream()
                .filter(d -> d.getProject() == null || accessService.canViewProject(ctx, d.getProject()))
                .toList();

        WorkspaceDataDto.ContinueWorkingDto continueWorking = buildContinueWorking(docs);
        WorkspaceDataDto.KnowledgeIndexDto knowledgeIndex = buildKnowledgeIndex(docs, currentUser);
        List<WorkspaceDataDto.RecentItemDto> recentItems = events.stream()
                .map(e -> mapActivityToRecent(e, today, zone))
                .toList();

        long draftsCount = todayUpdates.stream()
                .filter(u -> u.getStatus() == DailyUpdateStatus.DRAFT)
                .filter(u -> currentUser == null || (u.getUser() != null && u.getUser().getId().equals(currentUser.getId())))
                .count();
        long pendingDecisionsCount = orgDecisions.stream()
                .filter(d -> d.getStatus() == DecisionStatus.PENDING || d.getStatus() == DecisionStatus.IN_REVIEW)
                .count();
        long reviewTasksCount = taskRepository.findByOrganizationId(org.getId()).stream()
                .filter(t -> t.getStatus() == TaskStatus.IN_REVIEW && accessService.canViewTask(ctx, t))
                .count();
        long starredCount = docs.stream().filter(ProjectDocument::isPinned).count();

        WorkspaceDataDto.DeskCountsDto desk = WorkspaceDataDto.DeskCountsDto.builder()
                .drafts(draftsCount)
                .review(pendingDecisionsCount + reviewTasksCount)
                .recent(docs.size())
                .starred(starredCount)
                .build();

        List<WorkspaceDataDto.ShortcutDto> shortcuts = docs.stream()
                .filter(ProjectDocument::isPinned)
                .limit(5)
                .map(d -> WorkspaceDataDto.ShortcutDto.builder()
                        .id(d.getId().toString())
                        .label(d.getTitle())
                        .type(d.getCategory() != null ? d.getCategory() : "Document")
                        .url(resolveDocUrl(d))
                        .build())
                .toList();

        List<WorkspaceDataDto.WorkspaceDocumentDto> documents = docs.stream()
                .map(this::mapDocumentDto)
                .toList();

        long totalMembers = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId()).stream()
                .filter(e -> accessService.canViewEmployee(ctx, e))
                .count();
        if (totalMembers == 0 && ctx.role() != com.brick.organization.entity.MembershipRole.MEMBER) {
            totalMembers = membershipRepository.countByOrganizationIdAndStatus(org.getId(), MembershipStatus.ACTIVE);
        }
        long updatesToday = todayUpdates.stream()
                .filter(u -> u.getStatus() == DailyUpdateStatus.SUBMITTED)
                .count();
        long activeProjects = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(p -> p.getStatus() == ProjectStatus.ACTIVE
                        && accessService.canViewProject(ctx, p))
                .count();

        WorkspaceDataDto.WorkspaceStatsDto stats = WorkspaceDataDto.WorkspaceStatsDto.builder()
                .totalDocs(docs.size())
                .totalMembers(totalMembers)
                .updatesToday(updatesToday)
                .activeProjects(activeProjects)
                .build();

        return WorkspaceDataDto.builder()
                .continueWorking(continueWorking)
                .knowledgeIndex(knowledgeIndex)
                .recentItems(recentItems)
                .desk(desk)
                .shortcuts(shortcuts)
                .documents(documents)
                .stats(stats)
                .build();
    }

    private WorkspaceDataDto.ContinueWorkingDto buildContinueWorking(List<ProjectDocument> docs) {
        if (docs.isEmpty()) {
            return null;
        }
        ProjectDocument latest = docs.get(0);
        String section = latest.getProject() != null ? latest.getProject().getName()
                : (latest.getCategory() != null ? latest.getCategory() : "Workspace");
        String desc = latest.getContent() != null && !latest.getContent().isBlank()
                ? truncate(latest.getContent().trim(), 160)
                : "";
        return WorkspaceDataDto.ContinueWorkingDto.builder()
                .id(latest.getId().toString())
                .title(latest.getTitle())
                .section(section)
                .lastEdited(formatRelativeTime(latest.getUpdatedAt() != null ? latest.getUpdatedAt() : latest.getCreatedAt()))
                .status(latest.isPinned() ? "Pinned" : "Active")
                .description(desc)
                .completion(latest.getContent() != null && !latest.getContent().isBlank() ? 100 : 25)
                .url(resolveDocUrl(latest))
                .build();
    }

    private WorkspaceDataDto.KnowledgeIndexDto buildKnowledgeIndex(List<ProjectDocument> docs, User currentUser) {
        List<ProjectDocument> personalDocs = docs.stream()
                .filter(d -> currentUser != null && d.getAuthor() != null && d.getAuthor().getId().equals(currentUser.getId()))
                .toList();
        List<ProjectDocument> teamDocs = docs.stream()
                .filter(d -> d.getProject() == null && !isCompanyCategory(d))
                .toList();
        List<ProjectDocument> projectDocs = docs.stream()
                .filter(d -> d.getProject() != null)
                .toList();
        List<ProjectDocument> companyDocs = docs.stream()
                .filter(this::isCompanyCategory)
                .toList();

        return WorkspaceDataDto.KnowledgeIndexDto.builder()
                .personalCount(personalDocs.size())
                .teamCount(teamDocs.size())
                .projectsCount(projectDocs.size())
                .companyCount(companyDocs.size())
                .personalFiles(personalDocs.stream().limit(2).map(ProjectDocument::getTitle).toList())
                .teamFiles(teamDocs.stream().limit(2).map(ProjectDocument::getTitle).toList())
                .projectFiles(projectDocs.stream().limit(2).map(ProjectDocument::getTitle).toList())
                .companyFiles(companyDocs.stream().limit(2).map(ProjectDocument::getTitle).toList())
                .build();
    }

    private boolean isCompanyCategory(ProjectDocument d) {
        String cat = d.getCategory() != null ? d.getCategory().toLowerCase(Locale.ROOT) : "";
        String key = d.getCategoryKey() != null ? d.getCategoryKey().toLowerCase(Locale.ROOT) : "";
        return cat.contains("policy") || cat.contains("company") || cat.contains("guideline")
                || key.contains("policy") || key.contains("company") || key.contains("guideline");
    }

    private WorkspaceDataDto.RecentItemDto mapActivityToRecent(ActivityEvent e, LocalDate today, ZoneId zone) {
        Instant ts = e.getEventTimestamp() != null ? e.getEventTimestamp() : Instant.now();
        LocalDate eventDate = ts.atZone(zone).toLocalDate();
        String dayLabel;
        if (eventDate.equals(today)) {
            dayLabel = "TODAY";
        } else if (eventDate.equals(today.minusDays(1))) {
            dayLabel = "YESTERDAY";
        } else {
            dayLabel = eventDate.format(DATE_LABEL_FMT).toUpperCase(Locale.ROOT);
        }

        String actorName = e.getActor() != null && e.getActor().getFullName() != null
                ? e.getActor().getFullName()
                : "System";
        String type = e.getBadgeType() != null && !e.getBadgeType().isBlank()
                ? e.getBadgeType()
                : "Activity";
        String action = e.getActionText() != null && !e.getActionText().isBlank()
                ? e.getActionText()
                : "updated";
        String target = e.getTargetTitle() != null && !e.getTargetTitle().isBlank()
                ? e.getTargetTitle()
                : e.getTitle();
        String subMeta = e.getProject() != null ? e.getProject().getName()
                : (e.getSubMeta() != null ? e.getSubMeta() : "");

        return WorkspaceDataDto.RecentItemDto.builder()
                .id(e.getId().toString())
                .time(ts.atZone(zone).format(TIME_FMT))
                .dayLabel(dayLabel)
                .dotColor(e.getDotColor() != null && !e.getDotColor().isBlank() ? e.getDotColor() : "blue")
                .type(type)
                .author(actorName)
                .action(action)
                .docTitle(target)
                .subMeta(subMeta)
                .url(e.getProject() != null
                        ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + e.getProject().getId()
                        : "/pages/activity/activity.html")
                .build();
    }

    private WorkspaceDataDto.WorkspaceDocumentDto mapDocumentDto(ProjectDocument d) {
        Instant ts = d.getUpdatedAt() != null ? d.getUpdatedAt() : d.getCreatedAt();
        String authorName = d.getAuthor() != null && d.getAuthor().getFullName() != null
                ? d.getAuthor().getFullName()
                : "Workspace";
        String desc = d.getContent() != null && !d.getContent().isBlank()
                ? truncate(d.getContent().trim(), 160)
                : "";
        return WorkspaceDataDto.WorkspaceDocumentDto.builder()
                .id(d.getId().toString())
                .docNumber(d.getDocNumber())
                .title(d.getTitle())
                .category(d.getCategory() != null ? d.getCategory() : "Document")
                .categoryKey(d.getCategoryKey() != null ? d.getCategoryKey() : "Notes")
                .fileType(d.getFileType() != null ? d.getFileType() : "DOC")
                .description(desc)
                .author(authorName)
                .updatedLabel(formatRelativeTime(ts))
                .updatedEpochMillis(ts != null ? ts.toEpochMilli() : 0L)
                .pinned(d.isPinned())
                .projectId(d.getProject() != null ? d.getProject().getId().toString() : null)
                .projectName(d.getProject() != null ? d.getProject().getName() : null)
                .url(resolveDocUrl(d))
                .build();
    }

    private String resolveDocUrl(ProjectDocument doc) {
        if (doc.getProject() != null) {
            return "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + doc.getProject().getId() + "&tab=documents";
        }
        return "/pages/workspace/team-libraries/team-libraries.html";
    }

    private String formatRelativeTime(Instant instant) {
        if (instant == null) {
            return "Updated recently";
        }
        long minutes = Math.max(0, ChronoUnit.MINUTES.between(instant, Instant.now()));
        if (minutes < 1) return "Edited just now";
        if (minutes < 60) return "Edited " + minutes + "m ago";
        long hours = ChronoUnit.HOURS.between(instant, Instant.now());
        if (hours < 24) return "Edited " + hours + "h ago";
        long days = ChronoUnit.DAYS.between(instant, Instant.now());
        return "Edited " + days + "d ago";
    }

    private String truncate(String val, int max) {
        if (val.length() <= max) return val;
        return val.substring(0, max - 1) + "…";
    }
}
