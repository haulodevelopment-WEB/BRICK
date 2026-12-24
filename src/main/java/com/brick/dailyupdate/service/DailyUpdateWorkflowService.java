package com.brick.dailyupdate.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarSyncDomainEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.common.service.ImageStorageService;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto.AttachmentInputDto;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto.BlockerInputDto;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto.TaskSelectionDto;
import com.brick.dailyupdate.dto.DailyUpdateResponseDto;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.*;
import com.brick.dailyupdate.entity.*;
import com.brick.dailyupdate.repository.*;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.organization.entity.Organization;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.overview.service.TaskHistoryService;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.health.ProjectHealthRecalcEvent;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DailyUpdateWorkflowService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEE, d MMM yyyy");
    private static final Set<BlockerStatus> OPEN_BLOCKER_STATUSES = EnumSet.of(
            BlockerStatus.REPORTED, BlockerStatus.ACKNOWLEDGED, BlockerStatus.IN_PROGRESS);
    private static final Set<String> ALLOWED_DOC_EXTENSIONS = Set.of("pdf", "txt", "md", "csv", "json");

    private final DailyUpdateRepository dailyUpdateRepository;
    private final DailyUpdateTaskRepository linkedTaskRepository;
    private final DailyUpdateBlockerRepository blockerRepository;
    private final DailyUpdateCommentRepository commentRepository;
    private final DailyUpdateReviewRepository reviewRepository;
    private final DailyUpdateVersionRepository versionRepository;
    private final DailyUpdateAttachmentRepository attachmentRepository;
    private final DailyUpdateReminderRepository reminderRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final TaskRepository taskRepository;
    private final EmployeeRepository employeeRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final DepartmentRepository departmentRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final OrganizationAccessService accessService;
    private final DailyUpdatePermissionService permissionService;
    private final DailyUpdatePolicyService policyService;
    private final DailyUpdateNotificationHelper notificationHelper;
    private final DailyUpdateMapper mapper;
    private final TaskHistoryService taskHistoryService;
    private final DeadlineReminderService deadlineReminderService;
    private final ProjectActivityRecorder projectActivityRecorder;
    private final ApplicationEventPublisher eventPublisher;
    private final ImageStorageService imageStorageService;

    private volatile Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    @Transactional(readOnly = true)
    public MyTodayContextDto getMyTodayContext(UUID requestedProjectId, LocalDate reportDate) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();
        LocalDate date = reportDate != null ? reportDate : LocalDate.now(ZoneId.systemDefault());

        List<Project> visibleProjects = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(p -> p.getStatus() != ProjectStatus.CANCELLED)
                .filter(p -> accessService.canViewProject(ctx, p))
                .sorted(Comparator.comparing((Project p) -> p.getStatus() == ProjectStatus.ACTIVE ? 0 : 1)
                        .thenComparing(p -> p.getDueDate() != null ? p.getDueDate() : LocalDate.MAX))
                .toList();

        List<DailyUpdate> todayUpdates = dailyUpdateRepository.findAllByOrganizationIdAndUserIdAndUpdateDate(
                org.getId(), user.getId(), date);
        Map<UUID, DailyUpdate> updateByProject = new HashMap<>();
        for (DailyUpdate du : todayUpdates) {
            if (du.getProject() != null) {
                updateByProject.put(du.getProject().getId(), du);
            }
        }

        UUID selectedProjectId = requestedProjectId;
        if (selectedProjectId == null && !visibleProjects.isEmpty()) {
            selectedProjectId = visibleProjects.get(0).getId();
        }
        Project selectedProject = null;
        if (selectedProjectId != null) {
            UUID targetPid = selectedProjectId;
            selectedProject = visibleProjects.stream()
                    .filter(p -> p.getId().equals(targetPid))
                    .findFirst()
                    .orElseGet(() -> projectRepository.findByOrganizationIdAndId(org.getId(), targetPid)
                            .filter(p -> accessService.canViewProject(ctx, p))
                            .orElse(null));
            if (selectedProject == null && requestedProjectId != null) {
                throw new ForbiddenException("You do not have access to this project");
            }
        }

        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, selectedProject != null ? selectedProject.getId() : null);
        boolean workingDayToday = policyService.isWorkingDay(policy, date);
        boolean onLeaveToday = policyService.isUserOnLeave(org, user, date);

        int trackedMinutes = timeEntryRepository.findByUserInDateRange(org.getId(), user.getId(), date, date)
                .stream()
                .mapToInt(TimeEntry::getDurationMinutes)
                .sum();
        String workingHoursLabel = formatWorkingHours(trackedMinutes);

        List<ProjectOptionDto> projectOptions = visibleProjects.stream()
                .map(p -> {
                    DailyUpdate existing = updateByProject.get(p.getId());
                    String leadName = p.getTeamLead() != null ? p.getTeamLead().getFullName()
                            : (p.getOwner() != null ? p.getOwner().getFullName() : null);
                    return ProjectOptionDto.builder()
                            .id(p.getId())
                            .projectCode(p.getProjectCode())
                            .name(p.getName())
                            .teamName(p.getTeamName())
                            .leadName(leadName)
                            .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                            .dueDate(p.getDueDate())
                            .todayUpdateStatus(existing != null ? existing.getStatus().name() : DailyUpdateStatus.NOT_STARTED.name())
                            .todayUpdateId(existing != null ? existing.getId() : null)
                            .build();
                })
                .toList();

        List<TaskOptionDto> taskOptions = buildProjectTaskOptions(ctx, selectedProject);

        DailyUpdate currentUpdate = selectedProject != null
                ? updateByProject.get(selectedProject.getId())
                : todayUpdates.stream().filter(du -> du.getProject() == null).findFirst().orElse(null);

        DailyUpdateResponseDto currentUpdateDto = currentUpdate != null
                ? hydrateResponse(currentUpdate, ctx, policy)
                : buildNotStartedSkeleton(ctx, selectedProject, date, workingHoursLabel, trackedMinutes, policy);

        List<DailyUpdateResponseDto> myTodayDtos = todayUpdates.stream()
                .map(du -> hydrateResponse(du, ctx, policyService.resolveEffectivePolicy(org, du.getProject() != null ? du.getProject().getId() : null)))
                .toList();

        List<ColleagueOptionDto> colleagues = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId())
                .stream()
                .filter(e -> e.getUser() != null && "ACTIVE".equalsIgnoreCase(e.getStatus())
                        && accessService.canViewEmployee(ctx, e))
                .map(e -> ColleagueOptionDto.builder()
                        .id(e.getUser().getId())
                        .fullName(e.getFullName())
                        .jobTitle(e.getJobTitle())
                        .build())
                .toList();

        List<TeamOptionDto> teams = teamRepository.findByOrganizationIdWithDetails(org.getId())
                .stream()
                .filter(t -> !"ARCHIVED".equalsIgnoreCase(t.getStatus()) && accessService.canViewTeam(ctx, t))
                .map(t -> TeamOptionDto.builder().id(t.getId()).name(t.getName()).build())
                .toList();

        List<DailyUpdate> allUserUpdates = dailyUpdateRepository.findByOrganizationIdAndUserIdOrderByUpdateDateDesc(org.getId(), user.getId());
        PersonalStatsDto personalStats = computePersonalStats(ctx, allUserUpdates);

        return MyTodayContextDto.builder()
                .userId(user.getId())
                .authorName(user.getFullName())
                .authorInitials(mapper.computeInitials(user.getFullName()))
                .reportDate(date)
                .formattedDate(date.format(DATE_FMT))
                .workingHoursLabel(workingHoursLabel)
                .trackedWorkMinutesToday(trackedMinutes)
                .workingDayToday(workingDayToday)
                .onLeaveToday(onLeaveToday)
                .selectedProjectId(selectedProject != null ? selectedProject.getId() : null)
                .projects(projectOptions)
                .projectTasks(taskOptions)
                .assistanceUsers(colleagues)
                .assistanceTeams(teams)
                .currentUpdate(currentUpdateDto)
                .myTodayUpdates(myTodayDtos)
                .policy(policyService.toDto(policy, permissionService.canConfigurePolicy(ctx)))
                .personalStats(personalStats)
                .build();
    }

    @Transactional
    public DailyUpdateResponseDto saveOrCreateProjectUpdate(UUID projectId, DailyUpdateRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();

        Project project = projectRepository.findByOrganizationIdAndId(org.getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!permissionService.canSubmitToProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to submit updates for this project");
        }

        LocalDate reportDate = request.getReportDate() != null ? request.getReportDate() : LocalDate.now(ZoneId.systemDefault());
        Optional<DailyUpdate> existingOpt = dailyUpdateRepository.findByOrganizationIdAndUserIdAndProjectIdAndUpdateDate(
                org.getId(), user.getId(), project.getId(), reportDate);

        if (existingOpt.isPresent()) {
            return applySaveOrSubmit(ctx, existingOpt.get(), project, request, false);
        }

        DailyUpdate fresh = DailyUpdate.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .user(user)
                .updateDate(reportDate)
                .status(DailyUpdateStatus.DRAFT)
                .moodTag(DailyUpdateMood.ON_TRACK)
                .revisionNumber(1)
                .build();
        return applySaveOrSubmit(ctx, fresh, project, request, false);
    }

    @Transactional
    public DailyUpdateResponseDto updateExistingUpdate(UUID updateId, DailyUpdateRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = findAuthorizedUpdateForAuthorEdit(ctx, updateId);
        return applySaveOrSubmit(ctx, update, update.getProject(), request, false);
    }

    @Transactional
    public DailyUpdateResponseDto submitUpdate(UUID updateId, DailyUpdateRequestDto optionalUpdates) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = findAuthorizedUpdateForAuthorEdit(ctx, updateId);
        DailyUpdateRequestDto payload = optionalUpdates != null ? optionalUpdates : new DailyUpdateRequestDto();
        payload.setStatus(DailyUpdateStatus.SUBMITTED);
        return applySaveOrSubmit(ctx, update, update.getProject(), payload, false);
    }

    @Transactional
    public DailyUpdateResponseDto resubmitUpdate(UUID updateId, DailyUpdateRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = findAuthorizedUpdateForAuthorEdit(ctx, updateId);
        if (update.getStatus() != DailyUpdateStatus.NEEDS_CLARIFICATION) {
            throw new BadRequestException("Only updates marked Needs Clarification can be resubmitted");
        }
        DailyUpdateRequestDto payload = request != null ? request : new DailyUpdateRequestDto();
        payload.setStatus(DailyUpdateStatus.RESUBMITTED);
        return applySaveOrSubmit(ctx, update, update.getProject(), payload, true);
    }

    @Transactional
    public DailyUpdateResponseDto reviewUpdate(UUID updateId, ReviewActionRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));

        permissionService.requireCanReviewDailyUpdate(ctx, update);

        if (request == null || request.getAction() == null) {
            throw new BadRequestException("Review action is required");
        }

        if (request.getAction() == DailyUpdateReviewAction.REQUEST_CLARIFICATION) {
            return requestClarification(updateId, ClarificationRequestDto.builder().comment(request.getComment()).build());
        }

        if (request.getAction() == DailyUpdateReviewAction.ESCALATE_BLOCKER) {
            if (request.getBlockerId() == null) {
                throw new BadRequestException("blockerId is required to escalate a blocker");
            }
            escalateBlocker(request.getBlockerId(), request.getComment());
            return getUpdateDetail(updateId);
        }

        if (!mapper.isSubmittedStatus(update.getStatus())) {
            throw new BadRequestException("Cannot review an unsubmitted draft");
        }

        User reviewer = ctx.user();
        if (request.getAction() == DailyUpdateReviewAction.ACKNOWLEDGE) {
            update.setAcknowledgedAt(Instant.now());
            update.setReviewer(reviewer);
        } else if (request.getAction() == DailyUpdateReviewAction.MARK_REVIEWED) {
            update.setStatus(DailyUpdateStatus.REVIEWED);
            update.setReviewedAt(Instant.now());
            if (update.getAcknowledgedAt() == null) {
                update.setAcknowledgedAt(Instant.now());
            }
            update.setReviewer(reviewer);
        }

        DailyUpdate saved = dailyUpdateRepository.save(update);
        reviewRepository.save(DailyUpdateReview.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .dailyUpdate(saved)
                .reviewer(reviewer)
                .action(request.getAction())
                .comment(trimOrNull(request.getComment()))
                .versionNumber(saved.getRevisionNumber())
                .build());

        if (request.getComment() != null && !request.getComment().isBlank()) {
            commentRepository.save(DailyUpdateComment.builder()
                    .id(UUID.randomUUID())
                    .organization(ctx.organization())
                    .dailyUpdate(saved)
                    .author(reviewer)
                    .commentType(request.getAction() == DailyUpdateReviewAction.ACKNOWLEDGE ? "ACKNOWLEDGEMENT" : "COMMENT")
                    .body(request.getComment().trim())
                    .build());
        }

        if (request.getAction() == DailyUpdateReviewAction.MARK_REVIEWED) {
            notificationHelper.notifyReviewed(ctx.organization(), saved, reviewer, request.getComment());
        }

        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(ctx.organization(),
                saved.getProject() != null ? saved.getProject().getId() : null);
        return hydrateResponse(saved, ctx, policy);
    }

    @Transactional
    public DailyUpdateResponseDto requestClarification(UUID updateId, ClarificationRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));

        permissionService.requireCanReviewDailyUpdate(ctx, update);

        if (request == null || request.getComment() == null || request.getComment().trim().isBlank()) {
            throw new BadRequestException("A clarification comment is required when requesting clarification");
        }
        if (!mapper.isSubmittedStatus(update.getStatus())) {
            throw new BadRequestException("Cannot request clarification on an unsubmitted draft");
        }

        String comment = request.getComment().trim();
        User reviewer = ctx.user();
        update.setStatus(DailyUpdateStatus.NEEDS_CLARIFICATION);
        update.setReviewer(reviewer);
        DailyUpdate saved = dailyUpdateRepository.save(update);

        reviewRepository.save(DailyUpdateReview.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .dailyUpdate(saved)
                .reviewer(reviewer)
                .action(DailyUpdateReviewAction.REQUEST_CLARIFICATION)
                .comment(comment)
                .versionNumber(saved.getRevisionNumber())
                .build());

        commentRepository.save(DailyUpdateComment.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .dailyUpdate(saved)
                .author(reviewer)
                .commentType("CLARIFICATION_REQUEST")
                .body(comment)
                .build());

        notificationHelper.notifyClarificationRequested(ctx.organization(), saved, reviewer, comment);

        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(ctx.organization(),
                saved.getProject() != null ? saved.getProject().getId() : null);
        return hydrateResponse(saved, ctx, policy);
    }

    @Transactional
    public CommentDto addComment(UUID updateId, CommentRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));

        if (!permissionService.canViewDailyUpdate(ctx, update)) {
            throw new ForbiddenException("You do not have permission to comment on this daily update");
        }
        if (request == null || request.getBody() == null || request.getBody().trim().isBlank()) {
            throw new BadRequestException("Comment body cannot be empty");
        }

        boolean isAuthor = update.getUser() != null && Objects.equals(update.getUser().getId(), ctx.user().getId());
        String rawType = request.getCommentType() != null ? request.getCommentType().trim().toUpperCase(Locale.ROOT) : "";
        String commentType = switch (rawType) {
            case "QUESTION", "FEEDBACK", "REPLY", "COMMENT" -> rawType;
            default -> isAuthor ? "REPLY" : "COMMENT";
        };

        DailyUpdateComment comment = commentRepository.save(DailyUpdateComment.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .dailyUpdate(update)
                .author(ctx.user())
                .commentType(commentType)
                .body(request.getBody().trim())
                .build());

        if (!isAuthor && update.getUser() != null) {
            notificationHelper.notifyReviewed(ctx.organization(), update, ctx.user(), comment.getBody());
        } else if (isAuthor && update.getReviewer() != null && !Objects.equals(update.getReviewer().getId(), ctx.user().getId())) {
            notificationHelper.notifyReviewed(ctx.organization(), update, ctx.user(), comment.getBody());
        }

        return CommentDto.builder()
                .id(comment.getId())
                .authorId(ctx.user().getId())
                .authorName(ctx.user().getFullName())
                .authorInitials(mapper.computeInitials(ctx.user().getFullName()))
                .commentType(comment.getCommentType())
                .body(comment.getBody())
                .createdAt(comment.getCreatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public DailyUpdateResponseDto getUpdateDetail(UUID updateId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));
        if (!permissionService.canViewDailyUpdate(ctx, update)) {
            throw new ForbiddenException("You do not have permission to view this daily update");
        }
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(ctx.organization(),
                update.getProject() != null ? update.getProject().getId() : null);
        return hydrateResponse(update, ctx, policy);
    }

    @Transactional(readOnly = true)
    public UpdateHistoryResponseDto getUpdateHistory(UUID updateId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));
        if (!permissionService.canViewDailyUpdate(ctx, update)) {
            throw new ForbiddenException("You do not have permission to view history for this daily update");
        }

        List<VersionDto> versions = versionRepository.findByDailyUpdateIdOrderByVersionNumberDesc(updateId).stream()
                .map(v -> VersionDto.builder()
                        .id(v.getId())
                        .versionNumber(v.getVersionNumber())
                        .statusAtVersion(v.getStatusAtVersion())
                        .late(v.isLate())
                        .snapshotJson(v.getSnapshotJson())
                        .createdById(v.getCreatedBy().getId())
                        .createdByName(v.getCreatedBy().getFullName())
                        .changeSummary(v.getChangeSummary())
                        .createdAt(v.getCreatedAt())
                        .build())
                .toList();

        List<ReviewDto> reviews = reviewRepository.findByDailyUpdateIdWithReviewer(updateId).stream()
                .map(r -> ReviewDto.builder()
                        .id(r.getId())
                        .reviewerId(r.getReviewer().getId())
                        .reviewerName(r.getReviewer().getFullName())
                        .reviewerInitials(mapper.computeInitials(r.getReviewer().getFullName()))
                        .action(r.getAction())
                        .comment(r.getComment())
                        .versionNumber(r.getVersionNumber())
                        .createdAt(r.getCreatedAt())
                        .build())
                .toList();

        List<CommentDto> comments = commentRepository.findByDailyUpdateIdWithAuthor(updateId).stream()
                .map(c -> CommentDto.builder()
                        .id(c.getId())
                        .authorId(c.getAuthor().getId())
                        .authorName(c.getAuthor().getFullName())
                        .authorInitials(mapper.computeInitials(c.getAuthor().getFullName()))
                        .commentType(c.getCommentType())
                        .body(c.getBody())
                        .createdAt(c.getCreatedAt())
                        .build())
                .toList();

        return UpdateHistoryResponseDto.builder()
                .dailyUpdateId(updateId)
                .versions(versions)
                .reviews(reviews)
                .comments(comments)
                .build();
    }

    @Transactional(readOnly = true)
    public ProjectDailyUpdatesOverviewDto getProjectDailyUpdatesOverview(UUID projectId, LocalDate filterDate, String statusFilter) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Project project = projectRepository.findByOrganizationIdAndId(org.getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }

        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, projectId);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());

        List<DailyUpdate> allProjUpdates = dailyUpdateRepository.findByOrganizationIdAndProjectIdOrderByUpdateDateDesc(org.getId(), projectId);
        List<DailyUpdate> authorized = allProjUpdates.stream()
                .filter(du -> mapper.isSubmittedStatus(du.getStatus()))
                .filter(du -> permissionService.canViewDailyUpdate(ctx, du))
                .filter(du -> filterDate == null || filterDate.equals(du.getUpdateDate()))
                .filter(du -> {
                    if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)) return true;
                    if ("AWAITING_REVIEW".equalsIgnoreCase(statusFilter)) {
                        return (du.getStatus() == DailyUpdateStatus.SUBMITTED
                                || du.getStatus() == DailyUpdateStatus.LATE
                                || du.getStatus() == DailyUpdateStatus.RESUBMITTED)
                                && du.getReviewedAt() == null;
                    }
                    if ("BLOCKED".equalsIgnoreCase(statusFilter)) {
                        return du.isHasBlockers();
                    }
                    return du.getStatus().name().equalsIgnoreCase(statusFilter.trim());
                })
                .toList();

        List<DailyUpdateResponseDto> updateDtos = hydrateBatch(authorized, ctx, policy);

        List<DailyUpdateBlocker> allBlockersEntities = blockerRepository.findByOrganizationIdAndProjectIdOrderByCreatedAtDesc(org.getId(), projectId)
                .stream()
                .filter(b -> b.getDailyUpdate() != null && mapper.isSubmittedStatus(b.getDailyUpdate().getStatus()))
                .filter(b -> permissionService.canViewDailyUpdate(ctx, b.getDailyUpdate()))
                .toList();
        List<BlockerDto> allBlockers = allBlockersEntities.stream()
                .map(b -> mapper.toBlockerDto(b, ctx, permissionService))
                .toList();
        List<BlockerDto> openBlockers = allBlockers.stream()
                .filter(b -> b.getStatus() != BlockerStatus.RESOLVED && b.getStatus() != BlockerStatus.CLOSED)
                .toList();

        int submittedTodayCount = (int) authorized.stream()
                .filter(du -> today.equals(du.getUpdateDate()) && mapper.isSubmittedStatus(du.getStatus()))
                .count();
        int awaitingReviewCount = (int) authorized.stream()
                .filter(du -> (du.getStatus() == DailyUpdateStatus.SUBMITTED
                        || du.getStatus() == DailyUpdateStatus.LATE
                        || du.getStatus() == DailyUpdateStatus.RESUBMITTED)
                        && du.getReviewedAt() == null)
                .count();
        int needsClarificationCount = (int) authorized.stream()
                .filter(du -> du.getStatus() == DailyUpdateStatus.NEEDS_CLARIFICATION)
                .count();
        int lateTodayCount = (int) authorized.stream()
                .filter(du -> today.equals(du.getUpdateDate()) && du.isLate())
                .count();

        int expectedSubmitters = resolveExpectedProjectSubmitters(org.getId(), project);
        ProjectDeliverySummaryDto delivery = computeProjectDeliverySummary(org.getId(), project, allBlockersEntities, today);

        return ProjectDailyUpdatesOverviewDto.builder()
                .projectId(project.getId())
                .projectName(project.getName())
                .projectCode(project.getProjectCode())
                .expectedSubmitters(expectedSubmitters)
                .submittedTodayCount(submittedTodayCount)
                .awaitingReviewCount(awaitingReviewCount)
                .needsClarificationCount(needsClarificationCount)
                .lateTodayCount(lateTodayCount)
                .canSubmitUpdate(permissionService.canSubmitToProject(ctx, project))
                .canReviewProject(permissionService.canReviewProjectUpdates(ctx, project))
                .updates(updateDtos)
                .openBlockers(openBlockers)
                .allBlockers(allBlockers)
                .deliverySummary(delivery)
                .policy(policyService.toDto(policy, permissionService.canConfigurePolicy(ctx)))
                .build();
    }

    @Transactional(readOnly = true)
    public List<BlockerDto> getProjectBlockers(UUID projectId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Project project = projectRepository.findByOrganizationIdAndId(ctx.organization().getId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!accessService.canViewProject(ctx, project)) {
            throw new ForbiddenException("You do not have access to this project");
        }
        return blockerRepository.findByOrganizationIdAndProjectIdOrderByCreatedAtDesc(ctx.organization().getId(), projectId)
                .stream()
                .filter(b -> permissionService.canViewDailyUpdate(ctx, b.getDailyUpdate()))
                .map(b -> mapper.toBlockerDto(b, ctx, permissionService))
                .toList();
    }

    @Transactional
    public BlockerDto updateBlockerStatus(UUID blockerId, BlockerStatusUpdateRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdateBlocker blocker = blockerRepository.findById(blockerId)
                .filter(b -> b.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Blocker not found"));

        if (!permissionService.canManageBlocker(ctx, blocker)) {
            throw new ForbiddenException("You do not have permission to update this blocker");
        }
        if (request == null || request.getStatus() == null) {
            throw new BadRequestException("Target blocker status is required");
        }

        BlockerStatus next = request.getStatus();
        boolean isReporter = blocker.getReporter() != null && Objects.equals(blocker.getReporter().getId(), ctx.user().getId());
        boolean isLead = permissionService.canReviewDailyUpdate(ctx, blocker.getDailyUpdate());
        if (!isLead && !(isReporter && (next == BlockerStatus.RESOLVED || next == BlockerStatus.CLOSED))) {
            throw new ForbiddenException("Only authorized leads can transition blockers to " + next.name());
        }

        blocker.setStatus(next);
        if (request.getResolutionNotes() != null && !request.getResolutionNotes().isBlank()) {
            blocker.setResolutionNotes(request.getResolutionNotes().trim());
        }
        if (next == BlockerStatus.RESOLVED && blocker.getResolvedAt() == null) {
            blocker.setResolvedAt(Instant.now());
        } else if (next == BlockerStatus.CLOSED) {
            if (blocker.getResolvedAt() == null) blocker.setResolvedAt(Instant.now());
            blocker.setClosedAt(Instant.now());
        }

        DailyUpdateBlocker saved = blockerRepository.save(blocker);
        if (next == BlockerStatus.RESOLVED || next == BlockerStatus.CLOSED) {
            notificationHelper.notifyBlockerResolved(ctx.organization(), saved, ctx.user());
        }
        if (saved.getProject() != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(saved.getProject().getId(), "Blocker status changed to " + next.name()));
        }
        return mapper.toBlockerDto(saved, ctx, permissionService);
    }

    @Transactional
    public BlockerDto escalateBlocker(UUID blockerId, String note) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        DailyUpdateBlocker blocker = blockerRepository.findById(blockerId)
                .filter(b -> b.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Blocker not found"));

        if (!permissionService.canManageBlocker(ctx, blocker)) {
            throw new ForbiddenException("You do not have permission to escalate this blocker");
        }

        blocker.setEscalated(true);
        blocker.setEscalatedAt(Instant.now());
        blocker.setEscalatedBy(ctx.user());
        DailyUpdateBlocker saved = blockerRepository.save(blocker);

        reviewRepository.save(DailyUpdateReview.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .dailyUpdate(saved.getDailyUpdate())
                .reviewer(ctx.user())
                .action(DailyUpdateReviewAction.ESCALATE_BLOCKER)
                .comment(trimOrNull(note))
                .versionNumber(saved.getDailyUpdate().getRevisionNumber())
                .build());

        notificationHelper.notifyBlockerEscalated(ctx.organization(), saved, ctx.user(), note);
        return mapper.toBlockerDto(saved, ctx, permissionService);
    }

    @Transactional(readOnly = true)
    public TeamOrDeptSummaryDto getTeamSummary(UUID teamId, LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        if (!accessService.canViewTeam(ctx, team) && !accessService.isTeamLeader(ctx, team)) {
            throw new ForbiddenException("You do not have access to this team's daily updates");
        }

        LocalDate targetDate = date != null ? date : LocalDate.now(ZoneId.systemDefault());
        List<TeamMember> activeMembers = teamMemberRepository.findByTeamIdWithEmployee(teamId);
        List<User> expectedUsers = activeMembers.stream()
                .map(tm -> tm.getEmployee().getUser())
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        return buildScopeSummary(ctx, teamId, "TEAM", team.getName(), expectedUsers, targetDate);
    }

    @Transactional(readOnly = true)
    public TeamOrDeptSummaryDto getDepartmentSummary(UUID departmentId, LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Department dept = departmentRepository.findByIdAndOrganizationIdWithDetails(departmentId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        if (!accessService.canViewDepartment(ctx, dept)) {
            throw new ForbiddenException("You do not have access to this department's daily updates");
        }

        LocalDate targetDate = date != null ? date : LocalDate.now(ZoneId.systemDefault());
        List<Employee> deptEmployees = employeeRepository.findByOrganizationIdAndDepartmentIdOrderBySortOrderAsc(org.getId(), departmentId);
        List<User> expectedUsers = deptEmployees.stream()
                .filter(e -> "ACTIVE".equalsIgnoreCase(e.getStatus()) && e.getUser() != null)
                .map(Employee::getUser)
                .distinct()
                .toList();

        return buildScopeSummary(ctx, departmentId, "DEPARTMENT", dept.getName(), expectedUsers, targetDate);
    }

    @Transactional(readOnly = true)
    public PersonalHistoryResponseDto getPersonalHistory() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        User user = ctx.user();

        List<DailyUpdate> userUpdates = dailyUpdateRepository.findByOrganizationIdAndUserIdOrderByUpdateDateDesc(org.getId(), user.getId());
        List<DailyUpdate> submittedUpdates = userUpdates.stream()
                .filter(du -> mapper.isSubmittedStatus(du.getStatus()))
                .toList();
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, null);
        List<DailyUpdateResponseDto> dtos = hydrateBatch(submittedUpdates, ctx, policy);
        PersonalStatsDto stats = computePersonalStats(ctx, userUpdates);

        return PersonalHistoryResponseDto.builder()
                .stats(stats)
                .updates(dtos)
                .policy(policyService.toDto(policy, permissionService.canConfigurePolicy(ctx)))
                .build();
    }

    public Map<String, Object> storeAttachment(MultipartFile file) {
        accessService.requireAuthenticatedContext();
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Attachment cannot be empty");
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "attachment";
        String ext = extractExtension(originalName);
        if (ALLOWED_DOC_EXTENSIONS.contains(ext)) {
            if (file.getSize() > 10L * 1024L * 1024L) {
                throw new BadRequestException("Attachment size exceeds 10MB limit");
            }
            try {
                Path uploadDir = Paths.get("uploads", "daily-updates").toAbsolutePath().normalize();
                Files.createDirectories(uploadDir);
                String safeBase = originalName.replaceAll("[^A-Za-z0-9._-]", "_");
                String storedName = UUID.randomUUID() + "_" + safeBase;
                Path target = uploadDir.resolve(storedName).normalize();
                if (!target.startsWith(uploadDir)) {
                    throw new BadRequestException("Invalid upload path");
                }
                try (InputStream in = file.getInputStream()) {
                    Files.write(target, in.readAllBytes());
                }
                return Map.of(
                        "url", "/uploads/daily-updates/" + storedName,
                        "fileName", safeBase,
                        "contentType", file.getContentType() != null ? file.getContentType() : "application/octet-stream",
                        "fileSizeBytes", file.getSize()
                );
            } catch (IOException ex) {
                throw new IllegalStateException("Could not store daily update attachment", ex);
            }
        }
        Map<String, String> img = imageStorageService.storeImage(file, "daily-updates", 10L * 1024L * 1024L);
        return Map.of(
                "url", img.get("url"),
                "fileName", img.get("fileName"),
                "contentType", file.getContentType() != null ? file.getContentType() : "image/png",
                "fileSizeBytes", file.getSize()
        );
    }

    // -------------------------------------------------------------------------
    // Core Save / Submit / Versioning / Task Validation Helpers
    // -------------------------------------------------------------------------

    private DailyUpdateResponseDto applySaveOrSubmit(
            AccessContext ctx,
            DailyUpdate update,
            Project project,
            DailyUpdateRequestDto req,
            boolean isExplicitResubmit) {

        Organization org = ctx.organization();
        User user = ctx.user();
        UUID projectId = project != null ? project.getId() : null;
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, projectId);

        DailyUpdateStatus currentStatus = update.getStatus() != null ? update.getStatus() : DailyUpdateStatus.DRAFT;
        if (currentStatus == DailyUpdateStatus.REVIEWED) {
            throw new BadRequestException("Reviewed daily updates cannot be overwritten directly");
        }
        if ((currentStatus == DailyUpdateStatus.SUBMITTED
                || currentStatus == DailyUpdateStatus.LATE
                || currentStatus == DailyUpdateStatus.RESUBMITTED)
                && !isExplicitResubmit
                && !policy.isAllowEditAfterSubmit()) {
            throw new BadRequestException("Editing submitted daily updates is disabled by organization policy");
        }

        boolean isAutosave = Boolean.TRUE.equals(req.getAutosave());
        DailyUpdateStatus targetStatus = req.getStatus() != null ? req.getStatus() : DailyUpdateStatus.DRAFT;
        if (isAutosave && (currentStatus == DailyUpdateStatus.DRAFT || currentStatus == DailyUpdateStatus.NOT_STARTED)) {
            targetStatus = DailyUpdateStatus.DRAFT;
        }
        if (isExplicitResubmit) {
            targetStatus = DailyUpdateStatus.RESUBMITTED;
        }

        boolean willSubmit = mapper.isSubmittedStatus(targetStatus) && targetStatus != DailyUpdateStatus.NEEDS_CLARIFICATION;
        boolean wasAlreadySubmitted = mapper.isSubmittedStatus(currentStatus);

        // Apply text fields if supplied (supports partial payloads on /submit or /resubmit)
        String completedSummary = resolveUpdatedText(req.getCompletedSummary(), req.getWorkCompleted(), update.getCompletedSummary());
        String otherWork = resolveUpdatedText(req.getOtherWorkCompleted(), null, update.getOtherWorkCompleted());
        String progressSummary = resolveUpdatedText(req.getProgressSummary(), null, update.getProgressSummary());
        String tomorrowPlan = resolveUpdatedText(req.getTomorrowPlan(), req.getWorkPlanned(), update.getTomorrowPlan());
        String additionalNotes = resolveUpdatedText(req.getAdditionalNotes(), null, update.getAdditionalNotes());
        String legacyBlockers = resolveUpdatedText(req.getBlockers(), null, update.getBlockers());

        if (req.getWorkingHoursLabel() != null) {
            update.setWorkingHoursLabel(trimOrNull(req.getWorkingHoursLabel()));
        }
        if (req.getTotalWorkMinutes() != null) {
            update.setTotalWorkMinutes(Math.max(0, req.getTotalWorkMinutes()));
        }
        if (req.getMoodTag() != null) {
            update.setMoodTag(req.getMoodTag());
        }
        if (req.getReferenceImageUrl() != null) {
            String trimmedUrl = trimOrNull(req.getReferenceImageUrl());
            update.setReferenceImageUrl(trimmedUrl != null ? validateSafeAttachmentUrl(trimmedUrl) : null);
            update.setReferenceImageName(trimOrNull(req.getReferenceImageName()));
        }

        update.setCompletedSummary(completedSummary);
        update.setWorkCompleted(completedSummary != null ? completedSummary : "");
        update.setOtherWorkCompleted(otherWork);
        update.setProgressSummary(progressSummary);
        update.setTomorrowPlan(tomorrowPlan);
        update.setWorkPlanned(tomorrowPlan);
        update.setAdditionalNotes(additionalNotes);
        update.setBlockers(legacyBlockers);

        if (req.getHasBlockers() != null) {
            update.setHasBlockers(req.getHasBlockers());
        } else if (req.getBlockerItems() != null && !req.getBlockerItems().isEmpty()) {
            update.setHasBlockers(true);
        }

        // Validate submission rules when publishing/resubmitting
        if (willSubmit) {
            validateBeforeSubmission(ctx, update, req, policy);
        }

        Instant now = Instant.now(this.clock);
        ZoneId clockZone = this.clock.getZone() != null ? this.clock.getZone() : ZoneId.systemDefault();
        if (willSubmit) {
            if (targetStatus == DailyUpdateStatus.RESUBMITTED || currentStatus == DailyUpdateStatus.NEEDS_CLARIFICATION) {
                targetStatus = DailyUpdateStatus.RESUBMITTED;
                update.setResubmittedAt(now);
            } else {
                boolean late = update.isLate() || policyService.isSubmissionLate(policy, update.getUpdateDate(), now, clockZone);
                update.setLate(late);
                targetStatus = late ? DailyUpdateStatus.LATE : DailyUpdateStatus.SUBMITTED;
                if (update.getSubmittedAt() == null) {
                    update.setSubmittedAt(now);
                }
            }
            if (wasAlreadySubmitted) {
                update.setRevisionNumber(update.getRevisionNumber() + 1);
            }
        }
        update.setStatus(targetStatus);
        if (update.isHasBlockers() && update.getMoodTag() == DailyUpdateMood.ON_TRACK) {
            update.setMoodTag(DailyUpdateMood.BLOCKED);
        }

        DailyUpdate saved = dailyUpdateRepository.save(update);

        // Persist linked tasks (validating project ownership & task edit permissions for completions)
        List<DailyUpdateTask> persistedTasks = syncLinkedTasks(ctx, saved, project, req, willSubmit);
        // Persist blocker items if provided
        List<DailyUpdateBlocker> newBlockers = syncBlockerItems(ctx, saved, project, req, willSubmit);
        // Persist attachments if provided
        syncAttachments(ctx, saved, req);

        // If no completed summary text was provided but tasks were checked, derive summary safely
        if ((saved.getCompletedSummary() == null || saved.getCompletedSummary().isBlank()) && !persistedTasks.isEmpty()) {
            String derived = persistedTasks.stream()
                    .filter(t -> t.getRelationType() == DailyUpdateTaskRelation.COMPLETED)
                    .map(t -> "• " + (t.getTaskCode() != null ? t.getTaskCode() + " — " : "") + t.getTaskTitle())
                    .collect(Collectors.joining("\n"));
            if (!derived.isBlank()) {
                saved.setCompletedSummary(derived);
                saved.setWorkCompleted(derived);
                saved = dailyUpdateRepository.save(saved);
            }
        }

        if (willSubmit) {
            List<DailyUpdateBlocker> currentBlockers = blockerRepository.findByDailyUpdateIdWithDetails(saved.getId());
            boolean duplicateSnapshot = wasAlreadySubmitted && isSnapshotUnchanged(saved, persistedTasks, currentBlockers);
            if (!duplicateSnapshot) {
                versionRepository.save(DailyUpdateVersion.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .dailyUpdate(saved)
                        .versionNumber(saved.getRevisionNumber())
                        .statusAtVersion(saved.getStatus().name())
                        .isLate(saved.isLate())
                        .snapshotJson(mapper.serializeSnapshot(saved, persistedTasks, currentBlockers))
                        .createdBy(user)
                        .changeSummary(targetStatus == DailyUpdateStatus.RESUBMITTED
                                ? "Resubmitted after clarification"
                                : (wasAlreadySubmitted ? "Updated revision " + saved.getRevisionNumber() : "Initial submission"))
                        .build());

                stopRemindersOnSubmit(org, user, project, saved.getUpdateDate());
                notificationHelper.notifyAndRecordSubmission(org, saved, user, targetStatus == DailyUpdateStatus.RESUBMITTED);
                if (!newBlockers.isEmpty()) {
                    notificationHelper.notifyAndRecordBlockers(org, saved, newBlockers, user);
                }
            }
        }

        return hydrateResponse(saved, ctx, policy);
    }

    private void validateBeforeSubmission(
            AccessContext ctx,
            DailyUpdate update,
            DailyUpdateRequestDto req,
            DailyUpdatePolicy policy) {

        boolean hasCompletedTasks = req.getCompletedTasks() != null && !req.getCompletedTasks().isEmpty();
        boolean hasInProgressTasks = req.getInProgressTasks() != null && !req.getInProgressTasks().isEmpty();
        if (!hasCompletedTasks && !hasInProgressTasks && update.getId() != null) {
            List<DailyUpdateTask> existingLinks = linkedTaskRepository.findByDailyUpdateIdOrderByCreatedAtAsc(update.getId());
            hasCompletedTasks = existingLinks.stream().anyMatch(t -> t.getRelationType() == DailyUpdateTaskRelation.COMPLETED);
            hasInProgressTasks = existingLinks.stream().anyMatch(t -> t.getRelationType() == DailyUpdateTaskRelation.IN_PROGRESS);
        }

        boolean hasCompletedText = hasText(update.getCompletedSummary()) || hasText(update.getOtherWorkCompleted());
        boolean hasProgressText = hasText(update.getProgressSummary());

        if (policy.isRequireCompletedOrProgress() && !hasCompletedTasks && !hasCompletedText && !hasInProgressTasks && !hasProgressText) {
            throw new BadRequestException("Please record completed work or work currently in progress before submitting");
        }
        if (hasCompletedTasks && !hasCompletedText) {
            // allow derived summary if completed tasks selected
        }
        if (policy.isRequireTomorrowPlan() && !hasText(update.getTomorrowPlan())) {
            throw new BadRequestException("Tomorrow's plan is required by reporting policy");
        }

        if (Boolean.TRUE.equals(update.isHasBlockers())) {
            List<BlockerInputDto> items = req.getBlockerItems();
            boolean existingBlockers = update.getId() != null && !blockerRepository.findByDailyUpdateIdWithDetails(update.getId()).isEmpty();
            if ((items == null || items.isEmpty()) && !existingBlockers && !hasText(update.getBlockers())) {
                throw new BadRequestException("When reporting a blocker, please provide a blocker title, description, category, and severity");
            }
            if (items != null) {
                for (BlockerInputDto b : items) {
                    if (!hasText(b.getTitle()) || !hasText(b.getDescription())) {
                        throw new BadRequestException("Blocker title and description are mandatory");
                    }
                }
            }
        }
    }

    private List<DailyUpdateTask> syncLinkedTasks(
            AccessContext ctx,
            DailyUpdate saved,
            Project project,
            DailyUpdateRequestDto req,
            boolean willSubmit) {

        boolean anyTaskListProvided = req.getCompletedTasks() != null || req.getInProgressTasks() != null || req.getPlannedTasks() != null;
        if (!anyTaskListProvided) {
            List<DailyUpdateTask> existing = linkedTaskRepository.findByDailyUpdateIdOrderByCreatedAtAsc(saved.getId());
            if (willSubmit) {
                for (DailyUpdateTask link : existing) {
                    if (link.getRelationType() == DailyUpdateTaskRelation.COMPLETED && link.isMarkCompletedRequested()) {
                        applyAuthorizedTaskCompletion(ctx, link.getTask(), project);
                    }
                }
            }
            return existing;
        }

        linkedTaskRepository.deleteByDailyUpdateId(saved.getId());
        linkedTaskRepository.flush();

        List<DailyUpdateTask> created = new ArrayList<>();
        addTaskSelections(ctx, saved, project, req.getCompletedTasks(), DailyUpdateTaskRelation.COMPLETED, willSubmit, created);
        addTaskSelections(ctx, saved, project, req.getInProgressTasks(), DailyUpdateTaskRelation.IN_PROGRESS, false, created);
        addTaskSelections(ctx, saved, project, req.getPlannedTasks(), DailyUpdateTaskRelation.PLANNED, false, created);
        return created;
    }

    private void addTaskSelections(
            AccessContext ctx,
            DailyUpdate update,
            Project project,
            List<TaskSelectionDto> selections,
            DailyUpdateTaskRelation relation,
            boolean executeCompletion,
            List<DailyUpdateTask> out) {
        if (selections == null || selections.isEmpty()) return;

        for (TaskSelectionDto sel : selections) {
            if (sel == null || sel.getTaskId() == null) continue;
            Task task = taskRepository.findById(sel.getTaskId())
                    .orElseThrow(() -> new BadRequestException("Linked task not found: " + sel.getTaskId()));
            if (!task.getOrganization().getId().equals(ctx.organization().getId())) {
                throw new ForbiddenException("Task does not belong to this organization");
            }
            if (project != null && (task.getProject() == null || !task.getProject().getId().equals(project.getId()))) {
                throw new BadRequestException("Task '" + task.getTitle() + "' does not belong to the selected project");
            }
            if (!accessService.canViewTask(ctx, task)) {
                throw new ForbiddenException("You do not have access to task '" + task.getTitle() + "'");
            }

            if (relation == DailyUpdateTaskRelation.COMPLETED && Boolean.TRUE.equals(sel.getMarkCompleted())) {
                // Validate normal task completion permission immediately so drafts can't stage illegal completions either
                accessService.requireCanEditTask(ctx, task);
                if (executeCompletion) {
                    applyAuthorizedTaskCompletion(ctx, task, project);
                }
            }

            DailyUpdateTask link = linkedTaskRepository.save(DailyUpdateTask.builder()
                    .id(UUID.randomUUID())
                    .dailyUpdate(update)
                    .organization(ctx.organization())
                    .project(project)
                    .task(task)
                    .taskCode(task.getTaskCode() != null ? task.getTaskCode() : "TASK-" + task.getId().toString().substring(0, 4).toUpperCase(Locale.ROOT))
                    .taskTitle(task.getTitle())
                    .taskStatusSnapshot(task.getStatus() != null ? task.getStatus().name() : "TODO")
                    .relationType(relation)
                    .markCompletedRequested(Boolean.TRUE.equals(sel.getMarkCompleted()))
                    .notes(trimOrNull(sel.getNotes()))
                    .build());
            out.add(link);
        }
    }

    private void applyAuthorizedTaskCompletion(AccessContext ctx, Task task, Project project) {
        accessService.requireCanEditTask(ctx, task);
        if (task.getStatus() == TaskStatus.CANCELLED) {
            throw new BadRequestException("Cancelled task '" + task.getTitle() + "' cannot be marked completed from Daily Update");
        }
        if (task.getStatus() == TaskStatus.COMPLETED) {
            return;
        }
        TaskStatus prev = task.getStatus();
        task.setStatus(TaskStatus.COMPLETED);
        task.setBlocked(false);
        task.setBlockerReason(null);
        task.setCompletedAt(Instant.now());
        taskRepository.save(task);

        taskHistoryService.recordStatusTransition(task, prev, TaskStatus.COMPLETED, ctx.user(),
                "Completed via Daily Update");
        deadlineReminderService.syncTaskSchedule(task, task.getDueDate());
        eventPublisher.publishEvent(new CalendarSyncDomainEvent(ctx.organization().getId(), SyncEntityType.TASK, task.getId(), false));
        Project targetProj = project != null ? project : task.getProject();
        if (targetProj != null) {
            eventPublisher.publishEvent(new ProjectHealthRecalcEvent(targetProj.getId(), "Task completed via Daily Update"));
        }

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(ctx.organization())
                .project(project != null ? project : task.getProject())
                .actor(ctx.user())
                .eventType(ActivityEventType.TASK_COMPLETED)
                .category("TASK")
                .categoryKey("tasks")
                .entityType("TASK")
                .entityId(task.getId())
                .targetCode(task.getTaskCode())
                .title("Completed task via Daily Update")
                .description(task.getTitle())
                .actionText("completed task")
                .targetTitle(task.getTitle())
                .subMeta("Daily Update")
                .badgeType("COMPLETED")
                .dotColor("green")
                .actionType("task")
                .actionTargetId(task.getId().toString())
                .actionLabel("View task")
                .statusFrom(prev != null ? prev.name() : null)
                .statusTo(TaskStatus.COMPLETED.name())
                .importantOverride(false)
                .build());
    }

    private List<DailyUpdateBlocker> syncBlockerItems(
            AccessContext ctx,
            DailyUpdate saved,
            Project project,
            DailyUpdateRequestDto req,
            boolean willSubmit) {

        if (req.getBlockerItems() == null) {
            return List.of();
        }
        List<DailyUpdateBlocker> existing = blockerRepository.findByDailyUpdateIdWithDetails(saved.getId());
        Set<UUID> existingIds = existing.stream().map(DailyUpdateBlocker::getId).collect(Collectors.toSet());

        List<DailyUpdateBlocker> newlyCreated = new ArrayList<>();
        if (Boolean.FALSE.equals(saved.isHasBlockers()) || req.getBlockerItems().isEmpty()) {
            // Only remove unsubmitted draft blockers if user turned blockers off cleanly
            if (!mapper.isSubmittedStatus(saved.getStatus())) {
                blockerRepository.deleteByDailyUpdateId(saved.getId());
            }
            return List.of();
        }

        for (BlockerInputDto item : req.getBlockerItems()) {
            if (item == null || !hasText(item.getTitle()) || !hasText(item.getDescription())) continue;
            DailyUpdateBlocker blocker = (item.getId() != null && existingIds.contains(item.getId()))
                    ? existing.stream().filter(e -> e.getId().equals(item.getId())).findFirst().orElse(null)
                    : null;

            boolean isNew = (blocker == null);
            if (blocker == null) {
                blocker = DailyUpdateBlocker.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .project(project)
                        .dailyUpdate(saved)
                        .reporter(ctx.user())
                        .status(BlockerStatus.REPORTED)
                        .build();
            }

            if (item.getRelatedTaskId() != null) {
                taskRepository.findById(item.getRelatedTaskId())
                        .filter(t -> t.getOrganization() != null
                                && t.getOrganization().getId().equals(ctx.organization().getId())
                                && (project == null || (t.getProject() != null && Objects.equals(t.getProject().getId(), project.getId())))
                                && accessService.canViewTask(ctx, t))
                        .ifPresent(blocker::setRelatedTask);
            }
            blocker.setTitle(item.getTitle().trim());
            blocker.setDescription(item.getDescription().trim());
            blocker.setCategory(item.getCategory() != null ? item.getCategory() : BlockerCategory.TECHNICAL_ISSUE);
            blocker.setSeverity(item.getSeverity() != null ? item.getSeverity() : BlockerSeverity.MEDIUM);
            blocker.setAssistanceNeeded(trimOrNull(item.getAssistanceNeeded()));
            blocker.setExpectedResolutionDate(item.getExpectedResolutionDate());
            blocker.setAttachmentUrl(trimOrNull(item.getAttachmentUrl()));
            blocker.setAttachmentName(trimOrNull(item.getAttachmentName()));

            if (item.getAssistanceFromUserId() != null) {
                employeeRepository.findByOrganizationIdAndUserId(ctx.organization().getId(), item.getAssistanceFromUserId())
                        .filter(e -> e.getUser() != null && "ACTIVE".equalsIgnoreCase(e.getStatus()))
                        .map(Employee::getUser)
                        .ifPresent(blocker::setAssistanceFromUser);
            }
            if (item.getAssistanceFromTeamId() != null) {
                teamRepository.findByIdAndOrganizationId(item.getAssistanceFromTeamId(), ctx.organization().getId())
                        .ifPresent(blocker::setAssistanceFromTeam);
            }
            if (willSubmit && blocker.getSeverity() == BlockerSeverity.CRITICAL && !blocker.isEscalated()) {
                blocker.setEscalated(true);
                blocker.setEscalatedAt(Instant.now());
                blocker.setEscalatedBy(ctx.user());
            }

            DailyUpdateBlocker persisted = blockerRepository.save(blocker);
            if (isNew || willSubmit) {
                newlyCreated.add(persisted);
            }
        }
        return newlyCreated;
    }

    private void syncAttachments(AccessContext ctx, DailyUpdate saved, DailyUpdateRequestDto req) {
        if (req.getAttachments() == null) return;
        attachmentRepository.deleteByDailyUpdateId(saved.getId());
        for (AttachmentInputDto att : req.getAttachments()) {
            if (att == null || !hasText(att.getFileUrl()) || !hasText(att.getFileName())) continue;
            String safeUrl = validateSafeAttachmentUrl(att.getFileUrl().trim());
            attachmentRepository.save(DailyUpdateAttachment.builder()
                    .id(UUID.randomUUID())
                    .organization(ctx.organization())
                    .dailyUpdate(saved)
                    .fileName(att.getFileName().trim())
                    .fileUrl(safeUrl)
                    .contentType(trimOrNull(att.getContentType()))
                    .fileSizeBytes(att.getFileSizeBytes() != null ? Math.max(0L, att.getFileSizeBytes()) : 0L)
                    .uploadedBy(ctx.user())
                    .build());
        }
    }

    private String validateSafeAttachmentUrl(String rawUrl) {
        if (rawUrl.contains("..") || rawUrl.contains("\\")) {
            throw new BadRequestException("Invalid attachment URL path");
        }
        String lower = rawUrl.toLowerCase(Locale.ROOT);
        if (lower.startsWith("/uploads/") || lower.startsWith("https://")) {
            return rawUrl;
        }
        throw new BadRequestException("Attachment URL must start with https:// or /uploads/");
    }

    private void stopRemindersOnSubmit(Organization org, User user, Project project, LocalDate reportDate) {
        if (reportDate == null) return;
        List<DailyUpdateReminder> existing = reminderRepository.findByOrganizationIdAndUserIdAndReminderDate(org.getId(), user.getId(), reportDate);
        for (DailyUpdateReminder rem : existing) {
            if (project == null || rem.getProject() == null || Objects.equals(rem.getProject().getId(), project.getId())) {
                rem.setStatus("STOPPED_ON_SUBMIT");
                rem.setDismissedAt(Instant.now());
                reminderRepository.save(rem);
            }
        }
    }

    private boolean isSnapshotUnchanged(DailyUpdate saved, List<DailyUpdateTask> tasks, List<DailyUpdateBlocker> blockers) {
        List<DailyUpdateVersion> versions = versionRepository.findByDailyUpdateIdOrderByVersionNumberDesc(saved.getId());
        if (versions.isEmpty()) return false;
        DailyUpdateVersion latest = versions.get(0);
        String nextSnap = mapper.serializeSnapshot(saved, tasks, blockers);
        return Objects.equals(latest.getSnapshotJson(), nextSnap) && Objects.equals(latest.getStatusAtVersion(), saved.getStatus().name());
    }

    // -------------------------------------------------------------------------
    // Delivery Summary, Stats & Hydration Helpers
    // -------------------------------------------------------------------------

    private ProjectDeliverySummaryDto computeProjectDeliverySummary(
            UUID orgId,
            Project project,
            List<DailyUpdateBlocker> allBlockers,
            LocalDate today) {

        List<Task> projectTasks = taskRepository.findByProjectIdWithDetails(project.getId()).stream()
                .filter(t -> t != null && t.getStatus() != TaskStatus.CANCELLED)
                .toList();

        int tasksCompletedToday = (int) projectTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED)
                .filter(t -> t.getCompletedAt() != null
                        && t.getCompletedAt().atZone(ZoneId.systemDefault()).toLocalDate().equals(today))
                .count();
        int tasksInProgress = (int) projectTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS || t.getStatus() == TaskStatus.IN_REVIEW)
                .count();
        int openTasksRemaining = (int) projectTasks.stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED)
                .count();
        int overdueTasks = (int) projectTasks.stream()
                .filter(t -> t.getStatus() != TaskStatus.COMPLETED
                        && t.getDueDate() != null
                        && t.getDueDate().isBefore(today))
                .count();

        double totalWeight = 0;
        double completedWeight = 0;
        for (Task t : projectTasks) {
            double w = taskWeight(t.getPriority());
            totalWeight += w;
            if (t.getStatus() == TaskStatus.COMPLETED) {
                completedWeight += w;
            }
        }

        List<ProjectMilestone> milestones = milestoneRepository.findByOrganizationIdAndProjectIdOrderBySeqNumAsc(orgId, project.getId());
        int milestonesTotal = milestones.size();
        int milestonesCompleted = (int) milestones.stream().filter(m -> m.getStatus() == MilestoneStatus.COMPLETED).count();

        int weightedProgress;
        if (totalWeight > 0) {
            weightedProgress = (int) Math.round((completedWeight / totalWeight) * 100.0);
        } else if (milestonesTotal > 0) {
            weightedProgress = (int) Math.round(((double) milestonesCompleted / milestonesTotal) * 100.0);
        } else {
            weightedProgress = project.getProgress() != null ? project.getProgress() : 0;
        }

        int unresolvedBlockers = (int) allBlockers.stream()
                .filter(b -> OPEN_BLOCKER_STATUSES.contains(b.getStatus()))
                .count();
        int criticalBlockers = (int) allBlockers.stream()
                .filter(b -> OPEN_BLOCKER_STATUSES.contains(b.getStatus()) && b.getSeverity() == BlockerSeverity.CRITICAL)
                .count();

        int plannedForTomorrowCount = (int) dailyUpdateRepository.findByOrganizationIdAndProjectIdOrderByUpdateDateDesc(orgId, project.getId())
                .stream()
                .filter(du -> today.equals(du.getUpdateDate()) && mapper.isSubmittedStatus(du.getStatus()))
                .filter(du -> hasText(du.getTomorrowPlan()))
                .count();

        Long daysRemaining = project.getDueDate() != null ? ChronoUnit.DAYS.between(today, project.getDueDate()) : null;
        String deadlineRisk;
        if (project.getStatus() == ProjectStatus.COMPLETED) {
            deadlineRisk = "COMPLETED";
        } else if (project.getDueDate() != null && project.getDueDate().isBefore(today)) {
            deadlineRisk = "DELAYED";
        } else if (criticalBlockers > 0 || overdueTasks > 0 || unresolvedBlockers >= 2 || "AT_RISK".equalsIgnoreCase(project.getHealth())) {
            deadlineRisk = "AT_RISK";
        } else {
            deadlineRisk = "ON_TRACK";
        }

        return ProjectDeliverySummaryDto.builder()
                .tasksCompletedToday(tasksCompletedToday)
                .tasksInProgress(tasksInProgress)
                .openTasksRemaining(openTasksRemaining)
                .overdueTasks(overdueTasks)
                .unresolvedBlockersCount(unresolvedBlockers)
                .criticalBlockersCount(criticalBlockers)
                .plannedForTomorrowCount(plannedForTomorrowCount)
                .milestonesCompleted(milestonesCompleted)
                .milestonesTotal(milestonesTotal)
                .weightedTaskProgress(weightedProgress)
                .deadlineRisk(deadlineRisk)
                .projectDueDate(project.getDueDate())
                .daysRemaining(daysRemaining)
                .build();
    }

    private TeamOrDeptSummaryDto buildScopeSummary(
            AccessContext ctx,
            UUID scopeId,
            String scopeType,
            String scopeName,
            List<User> expectedUsers,
            LocalDate targetDate) {

        Organization org = ctx.organization();
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(org, null);
        boolean workingDay = policyService.isWorkingDay(policy, targetDate);

        Set<UUID> expectedIds = expectedUsers.stream().map(User::getId).collect(Collectors.toSet());
        List<DailyUpdate> rawUpdates = expectedIds.isEmpty()
                ? List.of()
                : dailyUpdateRepository.findByOrganizationIdAndUserIdInOrderByUpdateDateDesc(org.getId(), expectedIds);

        List<DailyUpdate> targetUpdates = rawUpdates.stream()
                .filter(du -> targetDate.equals(du.getUpdateDate()))
                .filter(du -> mapper.isSubmittedStatus(du.getStatus()))
                .filter(du -> permissionService.canViewDailyUpdate(ctx, du))
                .toList();

        Set<UUID> submittedUserIds = targetUpdates.stream()
                .filter(du -> mapper.isSubmittedStatus(du.getStatus()))
                .map(du -> du.getUser().getId())
                .collect(Collectors.toSet());

        int expectedObligated = 0;
        int missedUpdates = 0;
        boolean dateInPast = targetDate.isBefore(LocalDate.now(ZoneId.systemDefault()));
        if (workingDay) {
            for (User u : expectedUsers) {
                if (policyService.isUserOnLeave(org, u, targetDate)) {
                    continue;
                }
                expectedObligated++;
                if (dateInPast && !submittedUserIds.contains(u.getId())) {
                    missedUpdates++;
                }
            }
        }

        int submittedUpdates = (int) targetUpdates.stream().filter(du -> mapper.isSubmittedStatus(du.getStatus())).count();
        int pendingUpdates = Math.max(0, expectedObligated - submittedUserIds.size());
        int lateUpdates = (int) targetUpdates.stream().filter(DailyUpdate::isLate).count();
        int awaitingReviewCount = (int) targetUpdates.stream()
                .filter(du -> mapper.isSubmittedStatus(du.getStatus())
                        && du.getStatus() != DailyUpdateStatus.REVIEWED
                        && du.getStatus() != DailyUpdateStatus.NEEDS_CLARIFICATION)
                .count();
        int needsClarificationCount = (int) targetUpdates.stream()
                .filter(du -> du.getStatus() == DailyUpdateStatus.NEEDS_CLARIFICATION)
                .count();

        List<DailyUpdateResponseDto> hydrated = hydrateBatch(targetUpdates, ctx, policy);
        List<BlockerDto> unresolvedBlockers = new ArrayList<>();
        Set<UUID> blockedReporterIds = new HashSet<>();
        for (DailyUpdateResponseDto dto : hydrated) {
            if (dto.getBlockerItems() != null) {
                for (BlockerDto b : dto.getBlockerItems()) {
                    if (OPEN_BLOCKER_STATUSES.contains(b.getStatus())) {
                        unresolvedBlockers.add(b);
                        if (b.getReporterId() != null) blockedReporterIds.add(b.getReporterId());
                    }
                }
            }
        }

        Double avgReviewHours = computeAverageReviewHours(rawUpdates);

        return TeamOrDeptSummaryDto.builder()
                .scopeId(scopeId)
                .scopeType(scopeType)
                .scopeName(scopeName)
                .reportDate(targetDate)
                .expectedUpdates(expectedObligated)
                .submittedUpdates(submittedUpdates)
                .pendingUpdates(pendingUpdates)
                .lateUpdates(lateUpdates)
                .missedUpdates(missedUpdates)
                .awaitingReviewCount(awaitingReviewCount)
                .needsClarificationCount(needsClarificationCount)
                .membersWithUnresolvedBlockers(blockedReporterIds.size())
                .unresolvedBlockersCount(unresolvedBlockers.size())
                .avgReviewTimeHours(avgReviewHours)
                .updates(hydrated)
                .unresolvedBlockers(unresolvedBlockers)
                .build();
    }

    private PersonalStatsDto computePersonalStats(AccessContext ctx, List<DailyUpdate> userUpdates) {
        long totalSubmitted = userUpdates.stream().filter(du -> mapper.isSubmittedStatus(du.getStatus())).count();
        long lateSubmissions = userUpdates.stream().filter(du -> mapper.isSubmittedStatus(du.getStatus()) && du.isLate()).count();
        long onTimeSubmissions = Math.max(0L, totalSubmitted - lateSubmissions);

        // Count missed working days across recent 14 days (respecting working days and approved leave)
        DailyUpdatePolicy policy = policyService.resolveEffectivePolicy(ctx.organization(), null);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        LocalDate joinDate = ctx.employee() != null && ctx.employee().getJoiningDate() != null
                ? ctx.employee().getJoiningDate()
                : today.minusDays(7);
        LocalDate windowStart = joinDate.isAfter(today.minusDays(14)) ? joinDate : today.minusDays(14);
        Set<LocalDate> submittedDates = userUpdates.stream()
                .filter(du -> mapper.isSubmittedStatus(du.getStatus()) && du.getUpdateDate() != null)
                .map(DailyUpdate::getUpdateDate)
                .collect(Collectors.toSet());
        long missedUpdates = 0L;
        for (LocalDate d = windowStart; d.isBefore(today); d = d.plusDays(1)) {
            if (!policyService.isWorkingDay(policy, d)) continue;
            if (policyService.isUserOnLeave(ctx.organization(), ctx.user(), d)) continue;
            if (!submittedDates.contains(d)) missedUpdates++;
        }

        List<UUID> updateIds = userUpdates.stream().map(DailyUpdate::getId).toList();
        long reportedTasksCompleted = updateIds.isEmpty() ? 0L : linkedTaskRepository.findByDailyUpdateIdIn(updateIds).stream()
                .filter(t -> t.getRelationType() == DailyUpdateTaskRelation.COMPLETED)
                .map(t -> t.getTask().getId())
                .distinct()
                .count();

        long actualTasksCompleted = taskRepository.findByOrganizationIdAndAssigneeId(
                        ctx.organization().getId(), ctx.user().getId(), PageRequest.of(0, 200))
                .stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED)
                .count();

        List<DailyUpdateBlocker> userBlockers = blockerRepository.findByOrganizationIdAndReporterId(ctx.organization().getId(), ctx.user().getId());
        long blockersReported = userBlockers.size();
        long blockersResolved = userBlockers.stream()
                .filter(b -> b.getStatus() == BlockerStatus.RESOLVED || b.getStatus() == BlockerStatus.CLOSED)
                .count();

        return PersonalStatsDto.builder()
                .totalSubmitted(totalSubmitted)
                .onTimeSubmissions(onTimeSubmissions)
                .lateSubmissions(lateSubmissions)
                .missedUpdates(missedUpdates)
                .reportedTasksCompleted(reportedTasksCompleted)
                .actualTasksCompleted(actualTasksCompleted)
                .blockersReported(blockersReported)
                .blockersResolved(blockersResolved)
                .avgReviewTimeHours(computeAverageReviewHours(userUpdates))
                .build();
    }

    private Double computeAverageReviewHours(List<DailyUpdate> updates) {
        List<Long> minutes = new ArrayList<>();
        for (DailyUpdate du : updates) {
            if (du.getSubmittedAt() != null && du.getReviewedAt() != null && !du.getReviewedAt().isBefore(du.getSubmittedAt())) {
                minutes.add(Duration.between(du.getSubmittedAt(), du.getReviewedAt()).toMinutes());
            }
        }
        if (minutes.isEmpty()) return null;
        double avgHours = minutes.stream().mapToLong(Long::longValue).average().orElse(0.0) / 60.0;
        return Math.round(avgHours * 10.0) / 10.0;
    }

    private List<DailyUpdateResponseDto> hydrateBatch(List<DailyUpdate> updates, AccessContext ctx, DailyUpdatePolicy fallbackPolicy) {
        if (updates == null || updates.isEmpty()) return List.of();
        List<UUID> ids = updates.stream().map(DailyUpdate::getId).toList();

        Map<UUID, List<DailyUpdateTask>> tasksByUpdate = linkedTaskRepository.findByDailyUpdateIdIn(ids).stream()
                .collect(Collectors.groupingBy(t -> t.getDailyUpdate().getId()));
        Map<UUID, List<DailyUpdateBlocker>> blockersByUpdate = blockerRepository.findByDailyUpdateIdInWithDetails(ids).stream()
                .collect(Collectors.groupingBy(b -> b.getDailyUpdate().getId()));
        Map<UUID, List<DailyUpdateComment>> commentsByUpdate = commentRepository.findByDailyUpdateIdInWithAuthor(ids).stream()
                .collect(Collectors.groupingBy(c -> c.getDailyUpdate().getId()));
        Map<UUID, List<DailyUpdateReview>> reviewsByUpdate = reviewRepository.findByDailyUpdateIdInWithReviewer(ids).stream()
                .collect(Collectors.groupingBy(r -> r.getDailyUpdate().getId()));
        Map<UUID, List<DailyUpdateAttachment>> attachmentsByUpdate = attachmentRepository.findByDailyUpdateIdIn(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getDailyUpdate().getId()));

        Map<UUID, Employee> empByUser = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(ctx.organization().getId())
                .stream()
                .filter(e -> e.getUser() != null)
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));

        List<DailyUpdateResponseDto> result = new ArrayList<>(updates.size());
        for (DailyUpdate du : updates) {
            Employee emp = du.getUser() != null ? empByUser.get(du.getUser().getId()) : null;
            result.add(mapper.toResponseDto(
                    du,
                    ctx,
                    emp,
                    fallbackPolicy,
                    tasksByUpdate.getOrDefault(du.getId(), List.of()),
                    blockersByUpdate.getOrDefault(du.getId(), List.of()),
                    commentsByUpdate.getOrDefault(du.getId(), List.of()),
                    reviewsByUpdate.getOrDefault(du.getId(), List.of()),
                    attachmentsByUpdate.getOrDefault(du.getId(), List.of()),
                    permissionService));
        }
        return result;
    }

    private DailyUpdateResponseDto hydrateResponse(DailyUpdate du, AccessContext ctx, DailyUpdatePolicy policy) {
        Employee emp = du.getUser() != null
                ? employeeRepository.findByOrganizationIdAndUserId(ctx.organization().getId(), du.getUser().getId()).orElse(null)
                : null;
        return mapper.toResponseDto(
                du,
                ctx,
                emp,
                policy,
                linkedTaskRepository.findByDailyUpdateIdOrderByCreatedAtAsc(du.getId()),
                blockerRepository.findByDailyUpdateIdWithDetails(du.getId()),
                commentRepository.findByDailyUpdateIdWithAuthor(du.getId()),
                reviewRepository.findByDailyUpdateIdWithReviewer(du.getId()),
                attachmentRepository.findByDailyUpdateIdOrderByCreatedAtAsc(du.getId()),
                permissionService);
    }

    private DailyUpdateResponseDto buildNotStartedSkeleton(
            AccessContext ctx,
            Project project,
            LocalDate date,
            String workingHoursLabel,
            int trackedMinutes,
            DailyUpdatePolicy policy) {
        String leadName = project != null
                ? (project.getTeamLead() != null ? project.getTeamLead().getFullName()
                    : (project.getOwner() != null ? project.getOwner().getFullName() : null))
                : null;
        return DailyUpdateResponseDto.builder()
                .projectId(project != null ? project.getId() : null)
                .projectName(project != null ? project.getName() : null)
                .projectCode(project != null ? project.getProjectCode() : null)
                .teamName(project != null ? project.getTeamName() : null)
                .projectLeadName(leadName)
                .userId(ctx.user().getId())
                .authorName(ctx.user().getFullName())
                .authorInitials(mapper.computeInitials(ctx.user().getFullName()))
                .authorJobTitle(ctx.employee() != null ? ctx.employee().getJobTitle() : null)
                .authorDepartment(ctx.employee() != null ? ctx.employee().getDepartmentName() : null)
                .updateDate(date)
                .completedSummary("")
                .workCompleted("")
                .otherWorkCompleted("")
                .progressSummary("")
                .tomorrowPlan("")
                .workPlanned("")
                .additionalNotes("")
                .workingHoursLabel(workingHoursLabel)
                .totalWorkMinutes(trackedMinutes)
                .hasBlockers(false)
                .late(false)
                .status(DailyUpdateStatus.NOT_STARTED)
                .moodTag(DailyUpdateMood.ON_TRACK)
                .formattedDate(date.format(DATE_FMT))
                .submitted(false)
                .canEdit(true)
                .canResubmit(false)
                .canReview(false)
                .revisionNumber(1)
                .linkedTasks(List.of())
                .blockerItems(List.of())
                .comments(List.of())
                .reviews(List.of())
                .attachments(List.of())
                .build();
    }

    private List<TaskOptionDto> buildProjectTaskOptions(AccessContext ctx, Project project) {
        if (project == null) return List.of();
        UUID userId = ctx.user().getId();
        return taskRepository.findByProjectIdWithDetails(project.getId()).stream()
                .filter(t -> t != null && t.getStatus() != TaskStatus.CANCELLED)
                .filter(t -> t.getAssignee() != null && Objects.equals(t.getAssignee().getId(), userId))
                .filter(t -> accessService.canViewTask(ctx, t))
                .sorted(Comparator
                        .comparing((Task t) -> t.getStatus() == TaskStatus.COMPLETED ? 1 : 0)
                        .thenComparing(t -> t.getDueDate() != null ? t.getDueDate() : LocalDate.MAX))
                .map(t -> TaskOptionDto.builder()
                        .id(t.getId())
                        .taskCode(t.getTaskCode() != null ? t.getTaskCode() : "TASK-" + t.getId().toString().substring(0, 4).toUpperCase(Locale.ROOT))
                        .title(t.getTitle())
                        .status(t.getStatus() != null ? t.getStatus().name() : "TODO")
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .dueDate(t.getDueDate())
                        .blocked(t.isBlocked())
                        .canComplete(accessService.canEditTask(ctx, t))
                        .build())
                .toList();
    }

    private int resolveExpectedProjectSubmitters(UUID orgId, Project project) {
        Set<UUID> userIds = new HashSet<>();
        projectMemberRepository.findByOrganizationIdAndProjectId(orgId, project.getId()).stream()
                .map(pm -> pm.getUser() != null ? pm.getUser().getId() : null)
                .filter(Objects::nonNull)
                .forEach(userIds::add);
        if (project.getTeamId() != null) {
            teamMemberRepository.findByTeamIdWithEmployee(project.getTeamId()).stream()
                    .map(tm -> tm.getEmployee().getUser() != null ? tm.getEmployee().getUser().getId() : null)
                    .filter(Objects::nonNull)
                    .forEach(userIds::add);
        }
        projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId()).forEach(link -> {
            if (link.getTeam() != null) {
                teamMemberRepository.findByTeamIdWithEmployee(link.getTeam().getId()).stream()
                        .map(tm -> tm.getEmployee().getUser() != null ? tm.getEmployee().getUser().getId() : null)
                        .filter(Objects::nonNull)
                        .forEach(userIds::add);
            }
        });
        if (project.getOwner() != null) userIds.add(project.getOwner().getId());
        if (project.getTeamLead() != null) userIds.add(project.getTeamLead().getId());
        return userIds.size();
    }

    private DailyUpdate findAuthorizedUpdateForAuthorEdit(AccessContext ctx, UUID updateId) {
        DailyUpdate update = dailyUpdateRepository.findById(updateId)
                .filter(du -> du.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Daily update not found"));
        if (update.isPersonalCheckin()) {
            throw new ForbiddenException("Personal check-ins are read-only history after conversion");
        }
        if (update.getUser() == null || !Objects.equals(update.getUser().getId(), ctx.user().getId())) {
            throw new ForbiddenException("Only the author can modify their daily update");
        }
        return update;
    }

    private double taskWeight(TaskPriority priority) {
        if (priority == null) return 2.0;
        return switch (priority) {
            case URGENT -> 4.0;
            case HIGH -> 3.0;
            case MEDIUM -> 2.0;
            case LOW -> 1.0;
        };
    }

    private String formatWorkingHours(int trackedMinutes) {
        if (trackedMinutes <= 0) return "09:00 AM – 06:00 PM";
        int hrs = trackedMinutes / 60;
        int mins = trackedMinutes % 60;
        return hrs + "h " + mins + "m tracked today";
    }

    private String resolveUpdatedText(String primary, String fallback, String current) {
        if (primary != null) return primary.trim();
        if (fallback != null) return fallback.trim();
        return current;
    }

    private String trimOrNull(String v) {
        if (v == null || v.isBlank()) return null;
        return v.trim();
    }

    private boolean hasText(String v) {
        return v != null && !v.isBlank();
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) return "";
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
