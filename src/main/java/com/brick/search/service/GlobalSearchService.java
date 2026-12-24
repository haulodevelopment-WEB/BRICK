package com.brick.search.service;

import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.checklist.entity.Checklist;
import com.brick.checklist.repository.ChecklistItemRepository;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingComment;
import com.brick.meeting.repository.MeetingCommentRepository;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.note.entity.Note;
import com.brick.note.repository.NoteRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectDecision;
import com.brick.project.entity.ProjectDocument;
import com.brick.project.repository.ProjectDecisionRepository;
import com.brick.project.repository.ProjectDocumentRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.search.dto.ConnectedContextDto;
import com.brick.search.dto.GlobalSearchResponseDto;
import com.brick.search.dto.GlobalSearchResultDto;
import com.brick.search.dto.SavedSearchDto;
import com.brick.search.entity.SavedSearch;
import com.brick.search.repository.SavedSearchRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.SecurityUtils;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class GlobalSearchService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final OrganizationMembershipRepository orgMembershipRepository;
    private final ProjectDocumentRepository projectDocumentRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingCommentRepository meetingCommentRepository;
    private final NoteRepository noteRepository;
    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final OrganizationAccessService accessService;
    private final SavedSearchRepository savedSearchRepository;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    @Transactional(readOnly = true)
    public GlobalSearchResponseDto search(
            UUID orgId,
            String query,
            String category,
            String sort,
            String statusFilter,
            UUID projectIdFilter,
            String priorityFilter,
            int limit
    ) {
        int safeLimit = limit <= 0 ? 30 : Math.min(limit, 100);
        String q = (query == null) ? "" : query.trim().toLowerCase();
        String cat = (category == null || category.isBlank()) ? "ALL" : category.trim().toUpperCase();
        String sortType = (sort == null || sort.isBlank()) ? "best_match" : sort.trim().toLowerCase();
        AccessContext accessCtx = SecurityUtils.getAuthenticatedUser().isPresent()
                ? accessService.requireAuthenticatedContext()
                : null;

        List<GlobalSearchResultDto> tasks = new ArrayList<>();
        List<GlobalSearchResultDto> documents = new ArrayList<>();
        List<GlobalSearchResultDto> projects = new ArrayList<>();
        List<GlobalSearchResultDto> meetings = new ArrayList<>();
        List<GlobalSearchResultDto> decisions = new ArrayList<>();
        List<GlobalSearchResultDto> people = new ArrayList<>();
        List<GlobalSearchResultDto> notes = new ArrayList<>();
        List<GlobalSearchResultDto> checklists = new ArrayList<>();

        List<Task> allOrgTasks = (cat.equals("ALL") || cat.equals("TASKS") || cat.equals("PROJECTS"))
                ? taskRepository.findByOrganizationId(orgId)
                : List.of();

        // 1. Search Tasks
        if (cat.equals("ALL") || cat.equals("TASKS")) {
            tasks = allOrgTasks.stream()
                .filter(t -> accessCtx == null || accessService.canViewTask(accessCtx, t))
                .filter(t -> matchesQuery(q, t.getTitle(), t.getDescription(), t.getTaskCode()))
                .filter(t -> statusFilter == null || statusFilter.isBlank() || (t.getStatus() != null && t.getStatus().name().equalsIgnoreCase(statusFilter)))
                .filter(t -> projectIdFilter == null || (t.getProject() != null && t.getProject().getId().equals(projectIdFilter)))
                .filter(t -> priorityFilter == null || priorityFilter.isBlank() || (t.getPriority() != null && t.getPriority().name().equalsIgnoreCase(priorityFilter)))
                .map(t -> {
                    String initials = getInitials(t.getAssignee() != null ? t.getAssignee().getFullName() : "BR");
                    return GlobalSearchResultDto.builder()
                        .id(t.getId())
                        .type("TASK")
                        .title(t.getTitle())
                        .subtitle(t.getProject() != null ? t.getProject().getName() : "No Project")
                        .meta(t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned")
                        .status(t.getStatus() != null ? t.getStatus().name() : "TODO")
                        .url("/pages/tasks/create.html?taskId=" + t.getId())
                        .iconType("task")
                        .taskCode(t.getTaskCode() != null ? t.getTaskCode() : "T-" + t.getId().toString().substring(0, 4).toUpperCase())
                        .description(t.getDescription())
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .dueDate(t.getDueDate() != null ? t.getDueDate().format(DATE_FMT) : null)
                        .projectName(t.getProject() != null ? t.getProject().getName() : null)
                        .ownerInitials(initials)
                        .timestamp(t.getCreatedAt() != null ? t.getCreatedAt().toEpochMilli() : 0L)
                        .build();
                })
                .collect(Collectors.toList());
        }

        // 2. Search Projects
        if (cat.equals("ALL") || cat.equals("PROJECTS")) {
            Map<UUID, Long> taskCountByProject = allOrgTasks.stream()
                    .filter(t -> t.getProject() != null)
                    .collect(Collectors.groupingBy(t -> t.getProject().getId(), Collectors.counting()));
            List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(orgId);
            projects = allProjects.stream()
                .filter(p -> accessCtx == null || accessService.canViewProject(accessCtx, p))
                .filter(p -> matchesQuery(q, p.getName(), p.getDescription(), p.getProjectType()))
                .filter(p -> statusFilter == null || statusFilter.isBlank() || (p.getStatus() != null && p.getStatus().name().equalsIgnoreCase(statusFilter)))
                .map(p -> {
                    long taskCount = taskCountByProject.getOrDefault(p.getId(), 0L);
                    return GlobalSearchResultDto.builder()
                        .id(p.getId())
                        .type("PROJECT")
                        .title(p.getName())
                        .subtitle(p.getProjectType() != null ? p.getProjectType() : "Project")
                        .meta(p.getOwner() != null ? p.getOwner().getFullName() : "No Owner")
                        .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                        .url("/pages/projects/project-tabs/project-detail/project-detail.html?projectId=" + p.getId())
                        .iconType("project")
                        .description(p.getDescription())
                        .linkedTasksCount((int) taskCount)
                        .timestamp(p.getCreatedAt() != null ? p.getCreatedAt().toEpochMilli() : 0L)
                        .build();
                })
                .collect(Collectors.toList());
        }

        // 3. Search Documents
        if (cat.equals("ALL") || cat.equals("DOCUMENTS")) {
            List<ProjectDocument> docList = projectDocumentRepository.findByOrganizationId(orgId);
            documents = docList.stream()
                .filter(d -> accessCtx == null || accessService.canViewProjectDocument(accessCtx, d))
                .filter(d -> matchesQuery(q, d.getTitle(), d.getContent(), d.getDocNumber()))
                .map(d -> GlobalSearchResultDto.builder()
                    .id(d.getId())
                    .type("DOCUMENT")
                    .title(d.getTitle())
                    .subtitle(d.getProject() != null ? d.getProject().getName() : "General Library")
                    .meta(d.getAuthor() != null ? d.getAuthor().getFullName() : "Team")
                    .status("ACTIVE")
                    .url("/pages/workspace/team-libraries/team-libraries.html?docId=" + d.getId())
                    .iconType("document")
                    .taskCode(d.getDocNumber())
                    .description(d.getContent())
                    .projectName(d.getProject() != null ? d.getProject().getName() : null)
                    .date(d.getUpdatedAt() != null ? d.getUpdatedAt().toString() : "Recent")
                    .timestamp(d.getCreatedAt() != null ? d.getCreatedAt().toEpochMilli() : 0L)
                    .build())
                .collect(Collectors.toList());
        }

        // 4. Search Meetings (Calendar Events + Structured Meetings + Authorized Visible Comments Only)
        if (cat.equals("ALL") || cat.equals("MEETINGS")) {
            UUID currentUserId = accessCtx != null ? accessCtx.user().getId() : null;
            Set<UUID> matchedMeetingIds = new HashSet<>();
            List<CalendarEvent> allEvents = calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgId);
            meetings = new ArrayList<>();
            for (CalendarEvent ev : allEvents) {
                boolean visibleEvent = accessCtx == null
                        ? !"personal".equalsIgnoreCase(ev.getCategory())
                        : accessService.canViewCalendarEvent(accessCtx, ev);
                if (!visibleEvent || !matchesQuery(q, ev.getTitle(), ev.getDescription(), ev.getLocation())) {
                    continue;
                }
                if (ev.getMeetingId() != null) {
                    matchedMeetingIds.add(ev.getMeetingId());
                }
                String targetUrl = ev.getMeetingId() != null
                        ? "/pages/calendar/meetings/meeting-details.html?meetingId=" + ev.getMeetingId()
                        : "/pages/calendar/calendar-page/calendar.html";
                meetings.add(GlobalSearchResultDto.builder()
                    .id(ev.getMeetingId() != null ? ev.getMeetingId() : ev.getId())
                    .type("MEETING")
                    .title(ev.getTitle())
                    .subtitle(ev.getLocation() != null ? ev.getLocation() : "BRICK Meeting")
                    .meta(ev.getEventDate() != null ? ev.getEventDate().format(DATE_FMT) : "Scheduled")
                    .status("ACTIVE")
                    .url(targetUrl)
                    .iconType("meeting")
                    .description(ev.getDescription())
                    .date(ev.getEventDate() != null ? ev.getEventDate().format(DATE_FMT) : "")
                    .timestamp(ev.getCreatedAt() != null ? ev.getCreatedAt().toEpochMilli() : 0L)
                    .build());
            }

            if (currentUserId != null && q != null && !q.isBlank()) {
                List<Meeting> userMeetings = meetingRepository.findAccessibleMeetings(orgId, currentUserId);
                for (Meeting m : userMeetings) {
                    if (!matchedMeetingIds.contains(m.getId())
                            && matchesQuery(q, m.getTitle(), m.getDescription(), m.getLocation())) {
                        matchedMeetingIds.add(m.getId());
                        meetings.add(GlobalSearchResultDto.builder()
                                .id(m.getId())
                                .type("MEETING")
                                .title(m.getTitle())
                                .subtitle(m.getLocation() != null ? m.getLocation() : m.getMeetingType())
                                .meta(m.getMeetingDate().format(DATE_FMT))
                                .status(m.getStatus().name())
                                .url("/pages/calendar/meetings/meeting-details.html?meetingId=" + m.getId())
                                .iconType("meeting")
                                .description(m.getDescription())
                                .date(m.getMeetingDate().format(DATE_FMT))
                                .timestamp(m.getCreatedAt() != null ? m.getCreatedAt().toEpochMilli() : 0L)
                                .build());
                    }
                }
                // Strictly query only PUBLIC or explicitly authorized PRIVATE comments for currentUserId
                List<MeetingComment> visibleComments = meetingCommentRepository.searchVisibleCommentsForUser(orgId, currentUserId, q);
                for (MeetingComment mc : visibleComments) {
                    Meeting m = mc.getMeeting();
                    if (!matchedMeetingIds.contains(m.getId())) {
                        matchedMeetingIds.add(m.getId());
                        meetings.add(GlobalSearchResultDto.builder()
                                .id(m.getId())
                                .type("MEETING")
                                .title(m.getTitle())
                                .subtitle(mc.getCommentType().name() + " comment match")
                                .meta(m.getMeetingDate().format(DATE_FMT))
                                .status(m.getStatus().name())
                                .url("/pages/calendar/meetings/meeting-details.html?meetingId=" + m.getId() + "&tab=comments")
                                .iconType("meeting")
                                .description(mc.getContent())
                                .date(m.getMeetingDate().format(DATE_FMT))
                                .timestamp(mc.getCreatedAt() != null ? mc.getCreatedAt().toEpochMilli() : 0L)
                                .build());
                    }
                }
            }
        }

        // 5. Search Decisions
        if (cat.equals("ALL") || cat.equals("DECISIONS")) {
            List<ProjectDecision> decList = projectDecisionRepository.findByOrganizationId(orgId);
            decisions = decList.stream()
                .filter(d -> accessCtx == null || d.getProject() == null || accessService.canViewProject(accessCtx, d.getProject()))
                .filter(d -> matchesQuery(q, d.getTitle(), d.getDescription(), d.getDecisionCode()))
                .map(d -> GlobalSearchResultDto.builder()
                    .id(d.getId())
                    .type("DECISION")
                    .title(d.getTitle())
                    .subtitle(d.getProject() != null ? d.getProject().getName() : "General")
                    .meta(d.getStatus() != null ? d.getStatus().name() : "APPROVED")
                    .status(d.getStatus() != null ? d.getStatus().name() : "APPROVED")
                    .url("/pages/projects/project-tabs/project-detail/project-detail.html?projectId=" + (d.getProject() != null ? d.getProject().getId() : ""))
                    .iconType("decision")
                    .taskCode(d.getDecisionCode())
                    .description(d.getDescription())
                    .date(d.getDueDate() != null ? d.getDueDate().format(DATE_FMT) : "Recorded")
                    .timestamp(d.getCreatedAt() != null ? d.getCreatedAt().toEpochMilli() : 0L)
                    .build())
                .collect(Collectors.toList());
        }

        // 6. Search People
        if (cat.equals("ALL") || cat.equals("PEOPLE")) {
            List<OrganizationMembership> members = orgMembershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE);
            people = members.stream()
                .filter(m -> m.getUser() != null
                        && (accessCtx == null || accessService.canViewUserInHierarchy(accessCtx, m.getUser()))
                        && matchesQuery(q, m.getUser().getFullName(), m.getUser().getEmail(), m.getRole() != null ? m.getRole().name() : ""))
                .map(m -> GlobalSearchResultDto.builder()
                    .id(m.getUser().getId())
                    .type("PERSON")
                    .title(m.getUser().getFullName())
                    .subtitle(m.getRole() != null ? m.getRole().name() : "Member")
                    .meta(m.getUser().getEmail())
                    .status("ACTIVE")
                    .url("/workspace/teams")
                    .iconType("person")
                    .ownerInitials(getInitials(m.getUser().getFullName()))
                    .timestamp(m.getCreatedAt() != null ? m.getCreatedAt().toEpochMilli() : 0L)
                    .build())
                .collect(Collectors.toList());
        }

        // 7. Search Notes (strictly owner-scoped, excludes soft-deleted trash)
        if ((cat.equals("ALL") || cat.equals("NOTES")) && accessCtx != null && accessCtx.user() != null) {
            List<Note> ownerNotes = noteRepository.findActiveByOrgAndOwner(orgId, accessCtx.user().getId());
            notes = ownerNotes.stream()
                .filter(n -> projectIdFilter == null || (n.getProject() != null && projectIdFilter.equals(n.getProject().getId())))
                .filter(n -> matchesQuery(q, n.getTitle(), n.getBodyMarkdown(), String.join(" ", n.getTags())))
                .map(n -> GlobalSearchResultDto.builder()
                    .id(n.getId())
                    .type("NOTE")
                    .title(n.getTitle())
                    .subtitle(n.getProject() != null ? n.getProject().getName() : "Personal note")
                    .meta(n.getTags().isEmpty() ? (n.isPinned() ? "Pinned" : "Note") : "#" + String.join(" #", n.getTags()))
                    .status(n.isArchived() ? "ARCHIVED" : "ACTIVE")
                    .projectName(n.getProject() != null ? n.getProject().getName() : null)
                    .url("/pages/notes/notes.html?id=" + n.getId())
                    .iconType("note")
                    .description(n.getBodyMarkdown() != null && n.getBodyMarkdown().length() > 160
                            ? n.getBodyMarkdown().substring(0, 160) + "..."
                            : n.getBodyMarkdown())
                    .date(n.getUpdatedAt() != null ? n.getUpdatedAt().toString() : "")
                    .timestamp(n.getUpdatedAt() != null ? n.getUpdatedAt().toEpochMilli() : 0L)
                    .build())
                .collect(Collectors.toList());
        }

        // 8. Search Checklists (strictly owner-scoped; excludes soft-deleted trash and ARCHIVED by default; matches title + item text)
        if ((cat.equals("ALL") || cat.equals("CHECKLISTS")) && accessCtx != null && accessCtx.user() != null) {
            List<Checklist> ownerLists = checklistRepository.findActiveByOrgAndOwner(orgId, accessCtx.user().getId()).stream()
                    .filter(c -> c.getStatus() == Checklist.Status.ACTIVE)
                    .filter(c -> projectIdFilter == null || (c.getProject() != null && projectIdFilter.equals(c.getProject().getId())))
                    .toList();
            Set<UUID> itemMatchIds = (!q.isEmpty() && !ownerLists.isEmpty())
                    ? new HashSet<>(checklistItemRepository.findChecklistIdsMatchingItemText(
                            ownerLists.stream().map(Checklist::getId).toList(), q))
                    : Set.of();
            checklists = ownerLists.stream()
                .filter(c -> q.isEmpty()
                        || itemMatchIds.contains(c.getId())
                        || matchesQuery(q, c.getTitle(), c.getDescription(), c.getRecurrence().name()))
                .map(c -> GlobalSearchResultDto.builder()
                    .id(c.getId())
                    .type("CHECKLIST")
                    .title(c.getTitle())
                    .subtitle(c.getProject() != null ? c.getProject().getName() : "Personal checklist")
                    .meta(c.getRecurrence().name())
                    .status(c.getStatus().name())
                    .projectName(c.getProject() != null ? c.getProject().getName() : null)
                    .url("/pages/checklists/checklists.html?id=" + c.getId())
                    .iconType("checklist")
                    .description(c.getDescription())
                    .date(c.getUpdatedAt() != null ? c.getUpdatedAt().toString() : "")
                    .timestamp(c.getUpdatedAt() != null ? c.getUpdatedAt().toEpochMilli() : 0L)
                    .build())
                .collect(Collectors.toList());
        }

        // Assemble Counts
        Map<String, Long> counts = new LinkedHashMap<>();
        long totalAll = (long) tasks.size() + documents.size() + projects.size() + meetings.size() + decisions.size() + people.size() + notes.size() + checklists.size();
        counts.put("ALL", totalAll);
        counts.put("TASKS", (long) tasks.size());
        counts.put("DOCUMENTS", (long) documents.size());
        counts.put("PROJECTS", (long) projects.size());
        counts.put("MEETINGS", (long) meetings.size());
        counts.put("DECISIONS", (long) decisions.size());
        counts.put("PEOPLE", (long) people.size());
        counts.put("NOTES", (long) notes.size());
        counts.put("CHECKLISTS", (long) checklists.size());

        // Merge results according to category
        List<GlobalSearchResultDto> combined = new ArrayList<>();
        if (cat.equals("ALL")) {
            combined.addAll(tasks);
            combined.addAll(documents);
            combined.addAll(projects);
            combined.addAll(meetings);
            combined.addAll(decisions);
            combined.addAll(people);
            combined.addAll(notes);
            combined.addAll(checklists);
        } else {
            switch (cat) {
                case "TASKS" -> combined.addAll(tasks);
                case "DOCUMENTS" -> combined.addAll(documents);
                case "PROJECTS" -> combined.addAll(projects);
                case "MEETINGS" -> combined.addAll(meetings);
                case "DECISIONS" -> combined.addAll(decisions);
                case "PEOPLE" -> combined.addAll(people);
                case "NOTES" -> combined.addAll(notes);
                case "CHECKLISTS" -> combined.addAll(checklists);
                default -> combined.addAll(tasks);
            }
        }

        // Sort results
        sortResults(combined, sortType, q);

        // Apply limit
        List<GlobalSearchResultDto> limited = combined.stream().limit(safeLimit).collect(Collectors.toList());

        return GlobalSearchResponseDto.builder()
            .query(query)
            .results(limited)
            .counts(counts)
            .total(combined.size())
            .build();
    }

    @Transactional(readOnly = true)
    public ConnectedContextDto getConnectedContext(UUID orgId, String type, UUID id) {
        String itemType = (type == null) ? "TASK" : type.toUpperCase();

        GlobalSearchResultDto selected = null;
        GlobalSearchResultDto originatedFrom = null;
        GlobalSearchResultDto discussedDuring = null;
        GlobalSearchResultDto relatedDecision = null;
        GlobalSearchResultDto partOfProject = null;
        List<GlobalSearchResultDto> relatedItems = new ArrayList<>();

        AccessContext accessCtx = SecurityUtils.getAuthenticatedUser().isPresent()
                ? accessService.requireAuthenticatedContext()
                : null;
        if (itemType.equals("TASK") && id != null) {
            Optional<Task> optTask = taskRepository.findById(id);
            if (optTask.isPresent() && optTask.get().getOrganization().getId().equals(orgId)
                    && (accessCtx == null || accessService.canViewTask(accessCtx, optTask.get()))) {
                Task t = optTask.get();
                selected = GlobalSearchResultDto.builder()
                    .id(t.getId())
                    .type("TASK")
                    .title(t.getTitle())
                    .subtitle(t.getProject() != null ? t.getProject().getName() : "Workspace")
                    .meta(t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned")
                    .status(t.getStatus() != null ? t.getStatus().name() : "IN_PROGRESS")
                    .taskCode(t.getTaskCode() != null ? t.getTaskCode() : "")
                    .description(t.getDescription() != null ? t.getDescription() : "")
                    .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                    .dueDate(t.getDueDate() != null ? t.getDueDate().format(DATE_FMT) : "")
                    .projectName(t.getProject() != null ? t.getProject().getName() : "Workspace")
                    .ownerInitials(t.getAssignee() != null ? getInitials(t.getAssignee().getFullName()) : "")
                    .url("/pages/tasks/create.html?taskId=" + t.getId())
                    .build();

                // Build authentic connected records
                if (t.getProject() != null) {
                    Project p = t.getProject();
                    int taskCount = taskRepository.findByProjectIdWithDetails(p.getId()).size();

                    partOfProject = GlobalSearchResultDto.builder()
                        .id(p.getId())
                        .type("PROJECT")
                        .title(p.getName())
                        .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                        .linkedTasksCount(taskCount)
                        .url("/pages/projects/project-tabs/project-detail/project-detail.html?projectId=" + p.getId())
                        .build();

                    // Originated from (Document)
                    List<ProjectDocument> pDocs = projectDocumentRepository.findByProjectIdWithAuthor(p.getId());
                    if (!pDocs.isEmpty()) {
                        ProjectDocument d = pDocs.get(0);
                        originatedFrom = GlobalSearchResultDto.builder()
                            .id(d.getId())
                            .type("DOCUMENT")
                            .title(d.getTitle())
                            .subtitle(d.getCategory() != null ? d.getCategory() : "Document")
                            .url("/pages/workspace/team-libraries/team-libraries.html?docId=" + d.getId())
                            .build();
                    }

                    // Discussed during (matching Meeting for this project/task)
                    List<CalendarEvent> pEvents = calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgId);
                    String projLower = p.getName() != null ? p.getName().toLowerCase() : "";
                    String taskLower = t.getTitle() != null ? t.getTitle().toLowerCase() : "";
                    Optional<CalendarEvent> matchedEv = pEvents.stream()
                        .filter(ev -> !"personal".equalsIgnoreCase(ev.getCategory()))
                        .filter(ev -> accessCtx == null || accessService.canViewCalendarEvent(accessCtx, ev))
                        .filter(ev -> (ev.getProject() != null && !projLower.isEmpty() && ev.getProject().toLowerCase().contains(projLower))
                                || (ev.getTitle() != null && ((!projLower.isEmpty() && ev.getTitle().toLowerCase().contains(projLower))
                                || (!taskLower.isEmpty() && ev.getTitle().toLowerCase().contains(taskLower)))))
                        .findFirst();
                    if (matchedEv.isPresent()) {
                        CalendarEvent ev = matchedEv.get();
                        discussedDuring = GlobalSearchResultDto.builder()
                            .id(ev.getId())
                            .type("MEETING")
                            .title(ev.getTitle())
                            .subtitle(ev.getEventDate() != null ? ev.getEventDate().format(DATE_FMT) : p.getName())
                            .url("/pages/calendar/calendar-page/calendar.html")
                            .build();
                    }

                    // Related decision
                    List<ProjectDecision> pDecs = projectDecisionRepository.findByProjectIdWithDecider(p.getId());
                    if (!pDecs.isEmpty()) {
                        ProjectDecision dec = pDecs.get(0);
                        relatedDecision = GlobalSearchResultDto.builder()
                            .id(dec.getId())
                            .type("DECISION")
                            .title(dec.getTitle())
                            .subtitle(dec.getStatus() != null ? dec.getStatus().name() : "PENDING")
                            .url("/pages/projects/project-tabs/project-detail/project-detail.html?projectId=" + p.getId())
                            .build();
                    }
                }
            }
        } else if (itemType.equals("PROJECT") && id != null) {
            Optional<Project> optProj = projectRepository.findByOrganizationIdAndId(orgId, id);
            if (optProj.isPresent() && (accessCtx == null || accessService.canViewProject(accessCtx, optProj.get()))) {
                Project p = optProj.get();
                List<Task> projTasks = taskRepository.findByProjectIdWithDetails(p.getId());
                long taskCount = projTasks.size();
                selected = GlobalSearchResultDto.builder()
                    .id(p.getId())
                    .type("PROJECT")
                    .title(p.getName())
                    .subtitle(p.getProjectType() != null ? p.getProjectType() : "Project")
                    .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                    .description(p.getDescription() != null ? p.getDescription() : "Comprehensive organizational project initiative.")
                    .linkedTasksCount((int) taskCount)
                    .url("/pages/projects/project-tabs/project-detail/project-detail.html?projectId=" + p.getId())
                    .build();

                partOfProject = selected;
                // Gather related tasks
                List<Task> pTasks = projTasks.stream()
                    .filter(pt -> accessCtx == null || accessService.canViewTask(accessCtx, pt))
                    .limit(4)
                    .toList();
                for (Task pt : pTasks) {
                    relatedItems.add(GlobalSearchResultDto.builder()
                        .id(pt.getId())
                        .type("TASK")
                        .title(pt.getTitle())
                        .taskCode(pt.getTaskCode())
                        .status(pt.getStatus() != null ? pt.getStatus().name() : "TODO")
                        .url("/pages/tasks/create.html?taskId=" + pt.getId())
                        .build());
                }
            }
        }

        return ConnectedContextDto.builder()
            .selectedItem(selected)
            .originatedFrom(originatedFrom)
            .discussedDuring(discussedDuring)
            .relatedDecision(relatedDecision)
            .partOfProject(partOfProject)
            .relatedItems(relatedItems)
            .build();
    }

    @Transactional(readOnly = true)
    public List<SavedSearchDto> getSavedSearches(UUID orgId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID scopedOrgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        return savedSearchRepository.findByOrganizationIdAndUserIdOrderByUpdatedAtDesc(scopedOrgId, userId)
                .stream()
                .map(s -> SavedSearchDto.builder()
                        .id(s.getId().toString())
                        .name(s.getName())
                        .query(s.getQuery())
                        .category(s.getCategory())
                        .count(s.getHitCount())
                        .build())
                .toList();
    }

    @Transactional
    public SavedSearchDto saveSearch(UUID orgId, String name, String query, String category) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        String safeQuery = query != null ? query.trim() : "";
        String safeName = (name != null && !name.isBlank()) ? name.trim() : (!safeQuery.isEmpty() ? safeQuery : "Saved Search");
        String safeCategory = (category != null && !category.isBlank()) ? category.trim() : "ALL";
        SavedSearch entity = SavedSearch.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .name(safeName.length() > 255 ? safeName.substring(0, 255) : safeName)
                .query(safeQuery.length() > 500 ? safeQuery.substring(0, 500) : safeQuery)
                .category(safeCategory.length() > 60 ? safeCategory.substring(0, 60) : safeCategory)
                .hitCount(1L)
                .build();
        entity = savedSearchRepository.save(entity);
        return SavedSearchDto.builder()
                .id(entity.getId().toString())
                .name(entity.getName())
                .query(entity.getQuery())
                .category(entity.getCategory())
                .count(entity.getHitCount())
                .build();
    }

    @Transactional
    public void deleteSavedSearch(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        SavedSearch entity = savedSearchRepository.findByIdAndOrganizationIdAndUserId(
                        id, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new com.brick.common.exception.ResourceNotFoundException("Saved search not found: " + id));
        savedSearchRepository.delete(entity);
    }

    private boolean matchesQuery(String query, String... fields) {
        if (query.isEmpty()) return true;
        for (String field : fields) {
            if (field != null && field.toLowerCase().contains(query)) {
                return true;
            }
        }
        return false;
    }

    private void sortResults(List<GlobalSearchResultDto> items, String sortType, String query) {
        switch (sortType) {
            case "recent" -> items.sort(Comparator.comparing(GlobalSearchResultDto::getTimestamp, Comparator.nullsLast(Comparator.reverseOrder())));
            case "oldest" -> items.sort(Comparator.comparing(GlobalSearchResultDto::getTimestamp, Comparator.nullsLast(Comparator.naturalOrder())));
            case "alphabetical" -> items.sort(Comparator.comparing(r -> r.getTitle() != null ? r.getTitle().toLowerCase() : "", String.CASE_INSENSITIVE_ORDER));
            case "best_match" -> {
                if (!query.isEmpty()) {
                    items.sort((a, b) -> {
                        String tA = a.getTitle() != null ? a.getTitle().toLowerCase() : "";
                        String tB = b.getTitle() != null ? b.getTitle().toLowerCase() : "";
                        boolean exactA = tA.equals(query);
                        boolean exactB = tB.equals(query);
                        if (exactA != exactB) return exactA ? -1 : 1;
                        boolean startsA = tA.startsWith(query);
                        boolean startsB = tB.startsWith(query);
                        if (startsA != startsB) return startsA ? -1 : 1;
                        return 0;
                    });
                }
            }
        }
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "BR";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
}
