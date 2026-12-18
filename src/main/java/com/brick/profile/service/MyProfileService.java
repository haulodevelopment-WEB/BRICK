package com.brick.profile.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.common.exception.ForbiddenException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.entity.EmployeeSharedDocument;
import com.brick.employee.repository.EmployeeSharedDocumentRepository;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingParticipant;
import com.brick.meeting.enums.MeetingStatus;
import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.enums.ParticipantRole;
import com.brick.meeting.repository.MeetingParticipantRepository;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.profile.dto.EmployeePrivacyDto;
import com.brick.profile.dto.MyProfileDto;
import com.brick.profile.dto.MyProfileDto.*;
import com.brick.profile.dto.ProfessionalInfoDto;
import com.brick.profile.dto.ProfessionalInfoDto.*;
import com.brick.profile.dto.ProfileOverviewDto;
import com.brick.profile.dto.ProfileOverviewDto.*;
import com.brick.profile.dto.ProfileWorkDto.*;
import com.brick.profile.entity.*;
import com.brick.profile.overview.dto.PersonalOverviewDTO;
import com.brick.profile.overview.dto.ProjectStatisticsDTO;
import com.brick.profile.overview.dto.TaskStatisticsDTO;
import com.brick.profile.overview.service.PersonalOverviewService;
import com.brick.profile.repository.*;
import com.brick.project.entity.*;
import com.brick.project.repository.ProjectDocumentCollaboratorRepository;
import com.brick.project.repository.ProjectDocumentRepository;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MyProfileService {

    private final OrganizationAccessService accessService;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserAddressRepository userAddressRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final UserSkillRepository userSkillRepository;
    private final UserCertificationRepository userCertificationRepository;
    private final UserEducationRepository userEducationRepository;
    private final UserWorkExperienceRepository userWorkExperienceRepository;
    private final UserLanguageRepository userLanguageRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final TaskRepository taskRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository meetingParticipantRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final ActivityEventRepository activityEventRepository;
    private final ProjectDocumentRepository projectDocumentRepository;
    private final ProjectDocumentCollaboratorRepository documentCollaboratorRepository;
    private final EmployeeSharedDocumentRepository employeeSharedDocumentRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final ProfilePrivacyService profilePrivacyService;
    private final PersonalOverviewService personalOverviewService;
    private final RoleProfileContextService roleProfileContextService;

    @Transactional
    public MyProfileDto getMyProfile() {
        AccessContext ctx = requireActiveProfileContext();
        User user = ctx.user();
        Organization org = ctx.organization();
        Employee employee = ensureEmployee(ctx);

        UserProfile profile = userProfileRepository.findByUserId(user.getId()).orElse(null);
        UserAddress address = userAddressRepository.findByUserId(user.getId()).orElse(null);
        EmergencyContact ec = emergencyContactRepository.findByUserId(user.getId()).orElse(null);
        List<TeamMembershipSummaryDto> teams = loadActiveTeams(org.getId(), employee);

        String avatarUrl = firstNonBlank(
                profile != null ? profile.getAvatarUrl() : null,
                employee != null ? employee.getAvatarUrl() : null
        );
        String phone = firstNonBlank(
                profile != null ? profile.getPhoneNumber() : null,
                employee != null ? employee.getPhone() : null
        );
        String bio = firstNonBlank(
                profile != null ? profile.getBio() : null,
                employee != null ? employee.getDetailedBio() : null,
                employee != null ? employee.getShortBio() : null
        );
        String firstName = firstNonBlank(
                profile != null ? profile.getFirstName() : null,
                employee != null ? employee.getFirstName() : null,
                extractNamePart(user.getFullName(), true)
        );
        String lastName = firstNonBlank(
                profile != null ? profile.getLastName() : null,
                employee != null ? employee.getLastName() : null,
                extractNamePart(user.getFullName(), false)
        );
        String displayName = firstNonBlank(
                profile != null ? profile.getDisplayName() : null,
                user.getFullName()
        );
        String departmentName = resolveDepartmentName(employee);
        String primaryTeamName = !teams.isEmpty() ? teams.get(0).getTeamName() : "Unassigned";
        String managerName = resolveReportingManagerName(employee);
        String jobTitle = firstNonBlank(
                employee != null ? employee.getJobTitle() : null,
                profile != null ? profile.getJobTitle() : null,
                ctx.role().name()
        );

        boolean isAdmin = accessService.canManageOrganizationAdmin(ctx);
        boolean isSuspended = employee != null && "SUSPENDED".equalsIgnoreCase(employee.getStatus());
        OrganizationAccessService.OperationalRoleInfo opRole = accessService.resolveOperationalRole(ctx);
        String timezone = userPreferenceRepository.findByUserId(user.getId())
                .map(UserPreference::getTimezone)
                .orElse("UTC");

        EmployeePrivacyDto privacyDto = profilePrivacyService.getPrivacySettings(ctx);
        WorkSummaryDto workSummary = buildWorkSummary();

        boolean isTeamLead = accessService.isAnyTeamLead(ctx);
        boolean showMyDeptTab = roleProfileContextService.canAccessDepartmentContext(ctx);
        boolean showOrgTab = roleProfileContextService.canAccessOrganizationContext(ctx);
        boolean showHrTab = ctx.role() == MembershipRole.OWNER || accessService.isHrOrOperations(ctx);

        String myTeamTabLabel = switch (opRole.code()) {
            case "OWNER" -> "All Unit Teams";
            case "DEPARTMENT_HEAD" -> "Department Teams";
            case "MANAGER" -> "Assigned Teams";
            case "TEAM_LEAD" -> "Manage My Team";
            default -> "My Team";
        };

        List<String> missingFields = new ArrayList<>();
        if (phone == null || phone.isBlank()) missingFields.add("Phone number");
        if (bio == null || bio.isBlank()) missingFields.add("Bio");
        if (profile == null || profile.getDateOfBirth() == null) missingFields.add("Date of birth");
        if (address == null || isBlankAddress(address)) missingFields.add("Address");
        if (ec == null || ec.getContactName() == null || ec.getContactName().isBlank()) missingFields.add("Emergency contact");
        int totalTrackedFields = 5;
        int completionPercent = (int) Math.round(((totalTrackedFields - missingFields.size()) * 100.0) / totalTrackedFields);
        if (missingFields.isEmpty() && user.isOnboardingProfileRequired()) {
            user.setOnboardingProfileRequired(false);
            userRepository.save(user);
        }

        return MyProfileDto.builder()
                .userId(user.getId())
                .employeeId(employee != null ? employee.getId() : null)
                .employeeCode(employee != null ? employee.getEmployeeIdNumber() : null)
                .fullName(user.getFullName())
                .firstName(firstName)
                .middleName(profile != null ? profile.getMiddleName() : null)
                .lastName(lastName)
                .displayName(displayName)
                .workEmail(user.getEmail())
                .personalEmail(profile != null ? profile.getPersonalEmail() : null)
                .phoneNumber(phone)
                .alternatePhone(profile != null ? profile.getAlternatePhone() : null)
                .avatarUrl(avatarUrl)
                .initials(OrganizationAccessService.computeInitials(user.getFullName()))
                .jobTitle(jobTitle)
                .roleTitle(employee != null ? employee.getRoleTitle() : ctx.role().name())
                .organizationId(org.getId())
                .organizationName(org.getName())
                .organizationRole(ctx.role().name())
                .operationalRole(opRole.code())
                .operationalRoleLabel(opRole.label())
                .accountStatus(employee != null ? employee.getStatus() : user.getStatus().name())
                .departmentId(employee != null && employee.getDepartment() != null ? employee.getDepartment().getId() : null)
                .departmentName(departmentName)
                .department(employee != null && employee.getDepartment() != null
                        ? DepartmentSummaryDto.builder().id(employee.getDepartment().getId()).name(employee.getDepartment().getName()).build()
                        : DepartmentSummaryDto.builder().name(departmentName).build())
                .teamName(primaryTeamName)
                .teams(teams)
                .bio(bio)
                .dateOfBirth(profile != null ? profile.getDateOfBirth() : null)
                .gender(profile != null ? profile.getGender() : null)
                .joiningDate(employee != null ? employee.getJoiningDate() : null)
                .employmentType(employee != null ? employee.getEmploymentType() : "Full-time")
                .reportingManagerName(managerName)
                .workLocation(employee != null ? employee.getWorkLocation() : null)
                .timezone(timezone)
                .shareProfileUrl(employee != null ? "/workspace/employees/" + employee.getId() : "/pages/workspace/employees/employees.html")
                .profileCompletionPercent(completionPercent)
                .missingProfileFields(missingFields)
                .mustCompleteProfile(user.isOnboardingProfileRequired())
                .address(address != null ? AddressDto.builder()
                        .streetAddress(address.getStreetAddress())
                        .city(address.getCity())
                        .state(address.getState())
                        .country(address.getCountry())
                        .postalCode(address.getPostalCode())
                        .build() : new AddressDto())
                .emergencyContact(ec != null ? EmergencyContactDto.builder()
                        .contactName(ec.getContactName())
                        .relationship(ec.getRelationship())
                        .phoneNumber(ec.getPhoneNumber())
                        .alternatePhone(ec.getAlternatePhone())
                        .build() : null)
                .privacy(privacyDto)
                .workSummary(workSummary)
                .tabs(ProfileTabsDto.builder()
                        .showMyTeamTab(true)
                        .canManageMyTeam(isTeamLead || showMyDeptTab || showOrgTab)
                        .myTeamTabLabel(myTeamTabLabel)
                        .showMyDepartmentTab(showMyDeptTab)
                        .showOrganizationPerformanceTab(showOrgTab)
                        .showHrTab(showHrTab)
                        .build())
                .permissions(ProfilePermissionsDto.builder()
                        .canEditName(isAdmin && !isSuspended)
                        .canEditPersonalDetails(!isSuspended)
                        .canEditWorkEmail(false)
                        .canEditEmploymentFields(isAdmin && !isSuspended)
                        .canEditAvatar(!isSuspended)
                        .canEditCredentials(!isSuspended)
                        .canViewPerformance(true)
                        .canManageTeam(isTeamLead || showMyDeptTab || showOrgTab)
                        .canManageDepartment(showMyDeptTab)
                        .canManageOrganization(isAdmin)
                        .canViewHrRecords(showHrTab)
                        .build())
                .build();
    }

    private WorkSummaryDto buildWorkSummary() {
        try {
            PersonalOverviewDTO po = personalOverviewService.getPersonalOverview("ALL_TIME", null, null, null, null, null, null);
            PersonalOverviewDTO.SummaryCardsDto cards = po.getCards();
            ProjectStatisticsDTO ps = po.getProjectStats();
            TaskStatisticsDTO ts = po.getTaskStats();

            long pendingTasks = (ts != null)
                    ? (ts.getPendingTasks() + ts.getTasksInProgress() + ts.getTasksAwaitingReview() + ts.getBlockedTasks())
                    : 0L;
            Double avgTaskHrs = cards != null ? cards.getAverageTaskCompletionHours() : null;
            Double avgProjDays = cards != null ? cards.getAverageProjectCompletionDays() : null;
            long trackedMins = cards != null ? cards.getTotalTrackedMinutes() : 0L;
            long totalProj = ps != null ? ps.getTotalProjectsAssigned() : 0L;
            long totalTasks = ts != null ? ts.getTotalAssignedTasks() : 0L;

            return WorkSummaryDto.builder()
                    .totalProjects(totalProj)
                    .completedProjects(ps != null ? ps.getProjectsCompleted() : 0L)
                    .activeProjects(ps != null ? ps.getProjectsInProgress() : 0L)
                    .totalTasks(totalTasks)
                    .completedTasks(ts != null ? ts.getTasksCompleted() : 0L)
                    .pendingTasks(pendingTasks)
                    .overdueTasks(ts != null ? ts.getOverdueTasks() : 0L)
                    .onTimeCompletionRate(cards != null ? cards.getOnTimeCompletionRate() : null)
                    .totalTrackedMinutes(trackedMins)
                    .trackedHours(Math.round((trackedMins / 60.0) * 10.0) / 10.0)
                    .averageTaskCompletionHours(avgTaskHrs)
                    .averageTaskCompletionLabel(avgTaskHrs != null ? avgTaskHrs + "h" : "Insufficient data")
                    .averageProjectCompletionDays(avgProjDays)
                    .averageProjectCompletionLabel(avgProjDays != null ? avgProjDays + "d" : "Insufficient data")
                    .hasPerformanceData(totalTasks > 0 || totalProj > 0 || trackedMins > 0)
                    .build();
        } catch (Exception ignored) {
            return WorkSummaryDto.builder()
                    .averageTaskCompletionLabel("Insufficient data")
                    .averageProjectCompletionLabel("Insufficient data")
                    .hasPerformanceData(false)
                    .build();
        }
    }

    private boolean isBlankAddress(UserAddress addr) {
        return (addr.getStreetAddress() == null || addr.getStreetAddress().isBlank())
                && (addr.getCity() == null || addr.getCity().isBlank())
                && (addr.getCountry() == null || addr.getCountry().isBlank());
    }

    @Transactional(readOnly = true)
    public ProfileOverviewDto getOverview() {
        AccessContext ctx = requireActiveProfileContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Employee employee = ctx.employee();
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<ProfileProjectItemDto> allMyProjects = loadMyProjectsInternal(ctx);
        List<Task> myTasks = loadMyTasksInternal(orgId, userId);
        List<Meeting> myMeetings = meetingRepository.findAccessibleMeetings(orgId, userId);

        long completedTasks = myTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long upcomingMeetings = myMeetings.stream()
                .filter(m -> m.getStatus() == MeetingStatus.SCHEDULED && m.getEndAt() != null && !m.getEndAt().isBefore(now))
                .count();

        List<ProfileScheduleItemDto> schedule = buildUpcomingSchedule(ctx, employee, myMeetings, myTasks, today);
        List<ProfileActivityItemDto> recentActivity = loadPermittedActivity(ctx, null, null, 10);

        return ProfileOverviewDto.builder()
                .stats(WorkStatsDto.builder()
                        .assignedProjects(allMyProjects.size())
                        .assignedTasks(myTasks.size())
                        .completedTasks(completedTasks)
                        .upcomingMeetings(upcomingMeetings)
                        .build())
                .currentProjects(allMyProjects.stream().limit(6).toList())
                .upcomingSchedule(schedule.stream().limit(10).toList())
                .recentActivity(recentActivity)
                .build();
    }

    @Transactional
    public ProfessionalInfoDto getProfessionalInfo() {
        AccessContext ctx = requireActiveProfileContext();
        Organization org = ctx.organization();
        Employee employee = ensureEmployee(ctx);
        UUID userId = ctx.user().getId();

        List<TeamMembershipSummaryDto> teams = loadActiveTeams(org.getId(), employee);
        Department dept = employee != null ? employee.getDepartment() : null;
        String deptName = resolveDepartmentName(employee);
        String deptHeadName = resolveDepartmentHeadName(dept);
        String managerName = resolveReportingManagerName(employee);

        TeamMembershipSummaryDto primaryTeam = !teams.isEmpty() ? teams.get(0) : null;

        List<SkillDto> skills = userSkillRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(s -> SkillDto.builder()
                        .id(s.getId())
                        .skillName(s.getSkillName())
                        .proficiencyLevel(s.getProficiencyLevel())
                        .yearsOfExperience(s.getYearsOfExperience())
                        .build())
                .toList();

        List<CertificationDto> certs = userCertificationRepository.findByUserIdOrderByIssuedDateDescCreatedAtDesc(userId).stream()
                .map(c -> CertificationDto.builder()
                        .id(c.getId())
                        .name(c.getName())
                        .issuingOrganization(c.getIssuingOrganization())
                        .credentialId(c.getCredentialId())
                        .credentialUrl(c.getCredentialUrl())
                        .issuedDate(c.getIssuedDate())
                        .expiryDate(c.getExpiryDate())
                        .verificationStatus(c.getVerificationStatus())
                        .build())
                .toList();

        List<EducationDto> edu = userEducationRepository.findByUserIdOrderByEndYearDescStartYearDescCreatedAtDesc(userId).stream()
                .map(e -> EducationDto.builder()
                        .id(e.getId())
                        .institution(e.getInstitution())
                        .degree(e.getDegree())
                        .fieldOfStudy(e.getFieldOfStudy())
                        .startYear(e.getStartYear())
                        .endYear(e.getEndYear())
                        .description(e.getDescription())
                        .build())
                .toList();

        List<WorkExperienceDto> exp = userWorkExperienceRepository.findByUserIdOrderByIsCurrentDescStartDateDescCreatedAtDesc(userId).stream()
                .map(w -> WorkExperienceDto.builder()
                        .id(w.getId())
                        .companyName(w.getCompanyName())
                        .jobTitle(w.getJobTitle())
                        .location(w.getLocation())
                        .startDate(w.getStartDate())
                        .endDate(w.getEndDate())
                        .current(Boolean.TRUE.equals(w.getIsCurrent()))
                        .summary(w.getSummary())
                        .build())
                .toList();

        List<LanguageDto> langs = userLanguageRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(l -> LanguageDto.builder()
                        .id(l.getId())
                        .languageName(l.getLanguageName())
                        .proficiency(l.getProficiency())
                        .build())
                .toList();

        String jobTitle = employee != null ? employee.getJobTitle() : ctx.role().name();

        return ProfessionalInfoDto.builder()
                .employeeId(employee != null ? employee.getId() : null)
                .employeeCode(employee != null ? employee.getEmployeeIdNumber() : null)
                .jobTitle(jobTitle)
                .employmentType(employee != null ? employee.getEmploymentType() : "Full-time")
                .workLocation(employee != null ? employee.getWorkLocation() : null)
                .joiningDate(employee != null ? employee.getJoiningDate() : null)
                .departmentId(dept != null ? dept.getId() : null)
                .departmentName(deptName)
                .departmentHeadName(deptHeadName)
                .reportingManagerName(managerName)
                .organizationId(org.getId())
                .organizationName(org.getName())
                .organizationRole(ctx.role().name())
                .teams(teams)
                .hierarchy(OrganizationHierarchyDto.builder()
                        .organizationName(org.getName())
                        .departmentName(deptName)
                        .departmentHeadName(deptHeadName)
                        .primaryTeamName(primaryTeam != null ? primaryTeam.getTeamName() : "No Team Assigned")
                        .primaryTeamLeadName(primaryTeam != null ? primaryTeam.getTeamLeadName() : "—")
                        .employeeName(ctx.user().getFullName())
                        .employeeJobTitle(jobTitle)
                        .build())
                .skills(skills)
                .certifications(certs)
                .education(edu)
                .workExperience(exp)
                .languages(langs)
                .build();
    }

    @Transactional(readOnly = true)
    public List<ProfileProjectItemDto> getMyProjects() {
        AccessContext ctx = requireActiveProfileContext();
        return loadMyProjectsInternal(ctx);
    }

    @Transactional(readOnly = true)
    public ProfileTasksResponse getMyTasks(String filter) {
        AccessContext ctx = requireActiveProfileContext();
        List<Task> tasks = loadMyTasksInternal(ctx.organization().getId(), ctx.user().getId());
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long inProgress = tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        long awaitingReview = tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_REVIEW).count();
        long overdue = tasks.stream().filter(t -> isOverdue(t, today)).count();

        String f = filter != null ? filter.trim().toUpperCase(Locale.ROOT) : "ALL";
        List<TaskItem> items = tasks.stream()
                .filter(t -> switch (f) {
                    case "COMPLETED" -> t.getStatus() == TaskStatus.COMPLETED;
                    case "IN_PROGRESS" -> t.getStatus() == TaskStatus.IN_PROGRESS;
                    case "AWAITING_REVIEW", "IN_REVIEW" -> t.getStatus() == TaskStatus.IN_REVIEW;
                    case "OVERDUE" -> isOverdue(t, today);
                    case "OPEN" -> t.getStatus().isOpen();
                    default -> true;
                })
                .map(t -> TaskItem.builder()
                        .id(t.getId())
                        .taskCode(t.getTaskCode())
                        .title(t.getTitle())
                        .projectName(t.getProject() != null ? t.getProject().getName() : "General")
                        .projectId(t.getProject() != null ? t.getProject().getId() : null)
                        .status(t.getStatus().name())
                        .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                        .dueDate(t.getDueDate())
                        .overdue(isOverdue(t, today))
                        .build())
                .toList();

        return ProfileTasksResponse.builder()
                .totalAssigned(tasks.size())
                .completed(completed)
                .inProgress(inProgress)
                .overdue(overdue)
                .awaitingReview(awaitingReview)
                .items(items)
                .build();
    }

    @Transactional(readOnly = true)
    public ProfileMeetingsResponse getMyMeetings(String filter) {
        AccessContext ctx = requireActiveProfileContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant now = Instant.now();

        List<Meeting> meetings = meetingRepository.findAccessibleMeetings(orgId, userId);
        List<MeetingItem> mapped = new ArrayList<>();

        long upcoming = 0;
        long organized = 0;
        long attended = 0;
        long pending = 0;
        long rejected = 0;

        for (Meeting m : meetings) {
            MeetingParticipant mp = meetingParticipantRepository.findActiveByMeetingIdAndUserId(m.getId(), userId).orElse(null);
            boolean isOrg = m.getOrganizer() != null && Objects.equals(m.getOrganizer().getId(), userId);
            ParticipantRole role = mp != null ? mp.getParticipantRole() : (isOrg ? ParticipantRole.ORGANIZER : ParticipantRole.REQUIRED);
            ParticipantResponseStatus resp = mp != null ? mp.getResponseStatus() : ParticipantResponseStatus.ACCEPTED;

            if (isOrg) organized++;
            if (resp == ParticipantResponseStatus.PENDING) pending++;
            if (resp == ParticipantResponseStatus.REJECTED) rejected++;

            boolean isUpcoming = m.getStatus() == MeetingStatus.SCHEDULED && m.getEndAt() != null && !m.getEndAt().isBefore(now);
            boolean isAttended = (m.getStatus() == MeetingStatus.COMPLETED || (m.getStatus() == MeetingStatus.SCHEDULED && m.getEndAt() != null && m.getEndAt().isBefore(now)))
                    && (isOrg || resp == ParticipantResponseStatus.ACCEPTED);

            if (isUpcoming) upcoming++;
            if (isAttended) attended++;

            String bucket = resp == ParticipantResponseStatus.PENDING ? "PENDING"
                    : resp == ParticipantResponseStatus.REJECTED ? "REJECTED"
                    : isUpcoming ? "UPCOMING"
                    : isOrg ? "ORGANIZED" : "ATTENDED";

            mapped.add(MeetingItem.builder()
                    .id(m.getId())
                    .title(m.getTitle())
                    .meetingType(firstNonBlank(m.getMeetingType(), "TEAM_SYNC"))
                    .meetingDate(m.getMeetingDate())
                    .startTime(m.getStartTime())
                    .endTime(m.getEndTime())
                    .organizerName(m.getOrganizer() != null ? m.getOrganizer().getFullName() : "Organizer")
                    .myRole(role.name())
                    .myResponseStatus(resp.name())
                    .status(m.getStatus().name())
                    .bucket(bucket)
                    .build());
        }

        String f = filter != null ? filter.trim().toUpperCase(Locale.ROOT) : "ALL";
        List<MeetingItem> filtered = mapped.stream()
                .filter(item -> switch (f) {
                    case "UPCOMING" -> "UPCOMING".equals(item.getBucket());
                    case "ORGANIZED" -> "ORGANIZER".equals(item.getMyRole());
                    case "ATTENDED" -> "ATTENDED".equals(item.getBucket());
                    case "PENDING" -> "PENDING".equals(item.getMyResponseStatus());
                    case "REJECTED" -> "REJECTED".equals(item.getMyResponseStatus());
                    default -> true;
                })
                .toList();

        return ProfileMeetingsResponse.builder()
                .upcoming(upcoming)
                .organized(organized)
                .attended(attended)
                .pendingInvitations(pending)
                .rejectedInvitations(rejected)
                .actionItemsCount(pending)
                .items(filtered)
                .build();
    }

    @Transactional(readOnly = true)
    public ProfileDocumentsResponse getMyDocuments() {
        AccessContext ctx = requireActiveProfileContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        List<ProjectDocument> allOrgDocs = projectDocumentRepository.findByOrganizationId(orgId);
        List<DocumentItem> uploaded = new ArrayList<>();
        List<DocumentItem> sharedWithMe = new ArrayList<>();
        List<DocumentItem> recent = new ArrayList<>();

        for (ProjectDocument doc : allOrgDocs) {
            if (doc.getProject() != null && !accessService.canViewProject(ctx, doc.getProject())) {
                continue;
            }
            boolean isAuthor = doc.getAuthor() != null && Objects.equals(doc.getAuthor().getId(), userId);
            boolean isCollaborator = documentCollaboratorRepository.findByDocumentId(doc.getId()).stream()
                    .anyMatch(c -> c.getUser() != null && Objects.equals(c.getUser().getId(), userId));

            DocumentItem dto = DocumentItem.builder()
                    .id(doc.getId())
                    .docNumber(doc.getDocNumber())
                    .title(doc.getTitle())
                    .category(doc.getCategory())
                    .projectName(doc.getProject() != null ? doc.getProject().getName() : "Workspace")
                    .projectId(doc.getProject() != null ? doc.getProject().getId() : null)
                    .authorName(doc.getAuthor() != null ? doc.getAuthor().getFullName() : "Team Member")
                    .fileType(doc.getFileType())
                    .fileUrl(doc.getFileUrl())
                    .updatedAt(doc.getUpdatedAt() != null ? doc.getUpdatedAt() : doc.getCreatedAt())
                    .build();

            if (isAuthor) {
                uploaded.add(dto);
                recent.add(dto);
            } else if (isCollaborator || doc.getProject() != null) {
                sharedWithMe.add(dto);
                if (recent.size() < 12) recent.add(dto);
            }
        }

        if (ctx.employee() != null) {
            for (EmployeeSharedDocument sd : employeeSharedDocumentRepository.findByEmployeeIdOrderBySortOrderAsc(ctx.employee().getId())) {
                sharedWithMe.add(DocumentItem.builder()
                        .id(sd.getId())
                        .title(sd.getDocumentTitle())
                        .category("Employee Shared")
                        .projectName("Organization")
                        .authorName(sd.getMaintainedByLabel())
                        .fileType("LINK")
                        .fileUrl(sd.getDocumentUrl())
                        .updatedAt(sd.getCreatedAt())
                        .build());
            }
        }

        return ProfileDocumentsResponse.builder()
                .uploaded(uploaded)
                .sharedWithMe(sharedWithMe)
                .recentlyAccessed(recent.stream().limit(12).toList())
                .build();
    }

    @Transactional(readOnly = true)
    public List<ProfileActivityItemDto> getMyActivity(String dateRange, String category) {
        AccessContext ctx = requireActiveProfileContext();
        return loadPermittedActivity(ctx, dateRange, category, 60);
    }

    private AccessContext requireActiveProfileContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.employee() != null && "DEACTIVATED".equalsIgnoreCase(ctx.employee().getStatus())) {
            throw new ForbiddenException("Deactivated employees cannot access My Profile");
        }
        return ctx;
    }

    private Employee ensureEmployee(AccessContext ctx) {
        return ctx.employee() != null
                ? ctx.employee()
                : accessService.ensureEmployeeForUser(ctx.organization(), ctx.user(), ctx.role());
    }

    private List<TeamMembershipSummaryDto> loadActiveTeams(UUID orgId, Employee employee) {
        if (employee == null) return List.of();
        return teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, employee.getId()).stream()
                .map(tm -> {
                    Team team = tm.getTeam();
                    String leadName = team.getTeamLead() != null ? team.getTeamLead().getFullName() : "—";
                    boolean isLead = team.getTeamLead() != null && Objects.equals(team.getTeamLead().getId(), employee.getId());
                    String deptName = team.getDepartment() != null ? team.getDepartment().getName()
                            : (employee.getDepartment() != null ? employee.getDepartment().getName() : "Unassigned");
                    return TeamMembershipSummaryDto.builder()
                            .teamId(team.getId())
                            .teamName(team.getName())
                            .departmentName(deptName)
                            .teamLeadName(leadName)
                            .teamLead(isLead)
                            .joinedDate(tm.getJoinedDate())
                            .build();
                })
                .toList();
    }

    private List<ProfileProjectItemDto> loadMyProjectsInternal(AccessContext ctx) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> myTeamIds = ctx.employee() != null
                ? teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, ctx.employee().getId()).stream()
                    .map(tm -> tm.getTeam().getId())
                    .collect(java.util.stream.Collectors.toSet())
                : Set.of();

        return projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(p -> accessService.canViewProject(ctx, p))
                .filter(p -> {
                    boolean isOwner = p.getOwner() != null && Objects.equals(p.getOwner().getId(), userId);
                    boolean isLead = p.getTeamLead() != null && Objects.equals(p.getTeamLead().getId(), userId);
                    boolean isMember = projectMemberRepository.existsByProjectIdAndUserId(p.getId(), userId);
                    boolean isTeamMember = p.getTeamId() != null && myTeamIds.contains(p.getTeamId());
                    return isOwner || isLead || isMember || isTeamMember;
                })
                .map(p -> {
                    String role = (p.getOwner() != null && Objects.equals(p.getOwner().getId(), userId)) ? "Project Owner"
                            : (p.getTeamLead() != null && Objects.equals(p.getTeamLead().getId(), userId)) ? "Team Lead"
                            : "Member";
                    return ProfileProjectItemDto.builder()
                            .id(p.getId())
                            .projectCode(p.getProjectCode())
                            .name(p.getName())
                            .ownerName(p.getOwner() != null ? p.getOwner().getFullName() : "Unassigned")
                            .teamName(firstNonBlank(p.getTeamName(), "General"))
                            .role(role)
                            .status(p.getStatus().name())
                            .progress(p.getProgress() != null ? p.getProgress() : 0)
                            .dueDate(p.getDueDate())
                            .build();
                })
                .toList();
    }

    private List<Task> loadMyTasksInternal(UUID orgId, UUID userId) {
        return taskRepository.findByOrganizationIdAndAssigneeId(orgId, userId, PageRequest.of(0, 200));
    }

    private List<ProfileScheduleItemDto> buildUpcomingSchedule(
            AccessContext ctx, Employee employee, List<Meeting> myMeetings, List<Task> myTasks, LocalDate today) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        List<ProfileScheduleItemDto> items = new ArrayList<>();

        for (Meeting m : myMeetings) {
            if (m.getStatus() == MeetingStatus.SCHEDULED && m.getMeetingDate() != null && !m.getMeetingDate().isBefore(today)) {
                items.add(ProfileScheduleItemDto.builder()
                        .id(m.getId())
                        .itemType("MEETING")
                        .title(m.getTitle())
                        .date(m.getMeetingDate())
                        .timeRange(m.getStartTime() + " – " + m.getEndTime())
                        .subtitle("Organizer: " + (m.getOrganizer() != null ? m.getOrganizer().getFullName() : "Team"))
                        .url("/pages/calendar/meeting-detail/meeting-detail.html?id=" + m.getId())
                        .build());
            }
        }

        for (Task t : myTasks) {
            if (t.getStatus().isOpen() && t.getDueDate() != null && !t.getDueDate().isBefore(today)) {
                items.add(ProfileScheduleItemDto.builder()
                        .id(t.getId())
                        .itemType("TASK")
                        .title(t.getTitle())
                        .date(t.getDueDate())
                        .timeRange("Due date")
                        .subtitle(t.getProject() != null ? t.getProject().getName() : "Task")
                        .url(t.getProject() != null ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + t.getProject().getId() : "/pages/dashboard/dashboard.html")
                        .build());
            }
        }

        Set<UUID> accessibleProjectIds = new HashSet<>();
        for (ProfileProjectItemDto p : loadMyProjectsInternal(ctx)) {
            accessibleProjectIds.add(p.getId());
        }
        for (ProjectMilestone ms : projectMilestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId)) {
            if (ms.getDueDate() != null && !ms.getDueDate().isBefore(today)
                    && ms.getStatus() != MilestoneStatus.COMPLETED
                    && ms.getProject() != null && accessibleProjectIds.contains(ms.getProject().getId())) {
                items.add(ProfileScheduleItemDto.builder()
                        .id(ms.getId())
                        .itemType("MILESTONE")
                        .title(ms.getName())
                        .date(ms.getDueDate())
                        .timeRange("Milestone")
                        .subtitle(ms.getProject().getName())
                        .url("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + ms.getProject().getId())
                        .build());
            }
        }

        if (employee != null) {
            for (AttendanceRecord leave : attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndStatus(orgId, employee.getId(), AttendanceStatus.ON_LEAVE)) {
                if (leave.getAttendanceDate() != null && !leave.getAttendanceDate().isBefore(today)) {
                    items.add(ProfileScheduleItemDto.builder()
                            .id(leave.getId())
                            .itemType("LEAVE")
                            .title("Approved Leave")
                            .date(leave.getAttendanceDate())
                            .timeRange("All day")
                            .subtitle("On approved leave")
                            .url("/pages/calendar/calendar-page/calendar.html")
                            .build());
                }
            }
        }

        for (CalendarEvent ce : calendarEventRepository.findByOrganizationIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(orgId, today, today.plusDays(30))) {
            boolean isPersonalOwner = ce.getUser() != null && Objects.equals(ce.getUser().getId(), userId);
            if (isPersonalOwner && ce.getMeetingId() == null) {
                items.add(ProfileScheduleItemDto.builder()
                        .id(ce.getId())
                        .itemType("EVENT")
                        .title(ce.getTitle())
                        .date(ce.getEventDate())
                        .timeRange(ce.isAllDay() ? "All day" : firstNonBlank(ce.getStartTime(), "") + " – " + firstNonBlank(ce.getEndTime(), ""))
                        .subtitle(firstNonBlank(ce.getCategory(), "Personal Calendar"))
                        .url("/pages/calendar/calendar-page/calendar.html")
                        .build());
            }
        }

        items.sort(Comparator.comparing(ProfileScheduleItemDto::getDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ProfileScheduleItemDto::getTimeRange, Comparator.nullsLast(Comparator.naturalOrder())));
        return items;
    }

    private List<ProfileActivityItemDto> loadPermittedActivity(AccessContext ctx, String dateRange, String category, int limit) {
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Instant cutoff = resolveCutoff(dateRange);
        String normCat = category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)
                ? category.trim().toUpperCase(Locale.ROOT)
                : null;

        List<ActivityEvent> events = activityEventRepository.findAllByOrganizationIdWithDetails(orgId);
        List<ProfileActivityItemDto> result = new ArrayList<>();

        for (ActivityEvent ev : events) {
            if (cutoff != null && ev.getEventTimestamp() != null && ev.getEventTimestamp().isBefore(cutoff)) {
                continue;
            }
            if (normCat != null && (ev.getCategoryKey() == null || !ev.getCategoryKey().toUpperCase(Locale.ROOT).contains(normCat))) {
                continue;
            }
            if (ev.getProject() != null && !accessService.canViewProject(ctx, ev.getProject())) {
                continue;
            }
            boolean isActor = ev.getActor() != null && Objects.equals(ev.getActor().getId(), userId);
            boolean isMyEmployeeEvent = ctx.employee() != null && Objects.equals(ev.getEntityId(), ctx.employee().getId());
            boolean isProjectOrTeamWork = ev.getProject() != null;
            if (!isActor && !isMyEmployeeEvent && !isProjectOrTeamWork) {
                continue;
            }

            String targetUrl = ev.getProject() != null
                    ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + ev.getProject().getId()
                    : "/pages/activity/activity.html";

            result.add(ProfileActivityItemDto.builder()
                    .id(ev.getId())
                    .title(ev.getTitle())
                    .description(ev.getDescription())
                    .category(ev.getCategoryKey())
                    .projectName(ev.getProject() != null ? ev.getProject().getName() : null)
                    .timestamp(ev.getEventTimestamp())
                    .url(targetUrl)
                    .build());
            if (result.size() >= limit) break;
        }
        return result;
    }

    private Instant resolveCutoff(String dateRange) {
        if (dateRange == null || dateRange.isBlank() || "ALL".equalsIgnoreCase(dateRange)) return null;
        Instant now = Instant.now();
        return switch (dateRange.trim().toLowerCase(Locale.ROOT)) {
            case "today" -> LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
            case "7d", "week" -> now.minus(7, ChronoUnit.DAYS);
            case "30d", "month" -> now.minus(30, ChronoUnit.DAYS);
            default -> null;
        };
    }

    private boolean isOverdue(Task t, LocalDate today) {
        return t.getStatus().isOpen() && t.getDueDate() != null && t.getDueDate().isBefore(today);
    }

    private String resolveDepartmentName(Employee employee) {
        if (employee == null) return "Unassigned";
        if (employee.getDepartment() != null) return employee.getDepartment().getName();
        return firstNonBlank(employee.getDepartmentName(), "Unassigned");
    }

    private String resolveDepartmentHeadName(Department dept) {
        if (dept == null) return "Unassigned";
        if (dept.getHeadEmployee() != null) return dept.getHeadEmployee().getFullName();
        if (dept.getDepartmentHead() != null) return dept.getDepartmentHead().getFullName();
        return "Unassigned";
    }

    private String resolveReportingManagerName(Employee employee) {
        if (employee == null) return "Not Assigned";
        if (employee.getReportingManager() != null) return employee.getReportingManager().getFullName();
        return firstNonBlank(employee.getReportingManagerName(), "Not Assigned");
    }

    private static String extractNamePart(String fullName, boolean first) {
        if (fullName == null || fullName.isBlank()) return null;
        String[] parts = fullName.trim().split("\\s+");
        if (first) return parts[0];
        return parts.length > 1 ? parts[parts.length - 1] : null;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }
}
