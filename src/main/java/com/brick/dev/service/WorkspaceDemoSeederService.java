package com.brick.dev.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.entity.AuditLog;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.repository.AuditLogRepository;
import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.calendar.entity.CalendarCommitment;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.entity.CalendarNeedsScheduling;
import com.brick.calendar.repository.CalendarCommitmentRepository;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.calendar.repository.CalendarNeedsSchedulingRepository;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateMood;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.department.entity.DepartmentActivity;
import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentActivityRepository;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.*;
import com.brick.employee.repository.*;
import com.brick.inbox.entity.*;
import com.brick.inbox.repository.*;
import com.brick.meeting.entity.*;
import com.brick.meeting.enums.*;
import com.brick.meeting.repository.*;
import com.brick.notification.entity.Notification;
import com.brick.notification.repository.NotificationRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserLanguage;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.entity.UserSkill;
import com.brick.profile.overview.entity.TaskAssignment;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.entity.Timesheet;
import com.brick.profile.overview.repository.TaskAssignmentRepository;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.overview.repository.TimesheetRepository;
import com.brick.profile.repository.UserLanguageRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.profile.repository.UserSkillRepository;
import com.brick.project.entity.*;
import com.brick.project.repository.*;
import com.brick.task.entity.*;
import com.brick.task.repository.TaskRepository;
import com.brick.task.repository.TaskSubtaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamActivity;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.entity.TeamPermission;
import com.brick.team.repository.*;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service
@Profile({"dev", "local", "test"})
@RequiredArgsConstructor
public class WorkspaceDemoSeederService {

    public static final String DEFAULT_SEED_PASSWORD = "Password123!";
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");

    private final EntityManager entityManager;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final UserSkillRepository userSkillRepository;
    private final UserLanguageRepository userLanguageRepository;

    private final DepartmentRepository departmentRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final DepartmentActivityRepository departmentActivityRepository;

    private final TeamRepository teamRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamPermissionRepository teamPermissionRepository;
    private final TeamActivityRepository teamActivityRepository;

    private final EmployeeRepository employeeRepository;
    private final EmployeeResponsibilityRepository employeeResponsibilityRepository;
    private final EmployeeCollaborationRepository employeeCollaborationRepository;

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final ProjectMilestoneRepository projectMilestoneRepository;
    private final ProjectSpecificationRepository projectSpecificationRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final ProjectDocumentRepository projectDocumentRepository;
    private final UserPinnedProjectRepository userPinnedProjectRepository;

    private final TaskRepository taskRepository;
    private final TaskSubtaskRepository taskSubtaskRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final TaskStatusHistoryRepository taskStatusHistoryRepository;

    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository meetingParticipantRepository;
    private final MeetingAgendaItemRepository meetingAgendaItemRepository;
    private final MeetingCommentRepository meetingCommentRepository;
    private final MeetingActivityRepository meetingActivityRepository;

    private final CalendarEventRepository calendarEventRepository;
    private final CalendarCommitmentRepository calendarCommitmentRepository;
    private final CalendarNeedsSchedulingRepository calendarNeedsSchedulingRepository;

    private final TimesheetRepository timesheetRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final DailyUpdateRepository dailyUpdateRepository;

    private final InboxActionRepository inboxActionRepository;
    private final InboxItemRepository inboxItemRepository;
    private final NotificationRepository notificationRepository;
    private final DeadlineReminderRepository deadlineReminderRepository;
    private final PersonalConversationRepository personalConversationRepository;
    private final PersonalConversationMemberRepository personalConversationMemberRepository;
    private final PersonalMessageRepository personalMessageRepository;

    private final ActivityEventRepository activityEventRepository;
    private final AuditLogRepository auditLogRepository;

    private record DeptSpec(String code, String name, String category, String icon, String visibility, String desc) {}
    private record TeamSpec(int deptIdx, String code, String name, String category, String icon, String desc) {}
    private record EmpSpec(String first, String last, String title, MembershipRole role, int deptIdx, int teamIdx, String loc, String theme) {}
    private record ProjectSpec(String code, String name, String type, int teamIdx, ProjectStatus status, String health, String prio, int progress, int startDaysOffset, int dueDaysOffset, Integer completedDaysAgo) {}

    private static final List<DeptSpec> DEPT_SPECS = List.of(
            new DeptSpec("DEPT-ENGG-01", "Engineering", "Technical", "code", "ORGANIZATION_WIDE", "Core backend services, web architecture, API reliability, and platform systems."),
            new DeptSpec("DEPT-PROD-01", "Product & Design", "Design", "palette", "ORGANIZATION_WIDE", "Product roadmap discovery, design systems, UX research, and interface craft."),
            new DeptSpec("DEPT-CLOD-01", "Cloud & Infrastructure", "Operations", "cloud", "ORGANIZATION_WIDE", "Kubernetes clusters, CI/CD pipelines, observability, and uptime engineering."),
            new DeptSpec("DEPT-SECU-01", "Security & Compliance", "Security", "shield", "RESTRICTED", "Application security, IAM governance, vulnerability management, and SOC 2 compliance."),
            new DeptSpec("DEPT-DATA-01", "Data & AI Analytics", "Technical", "database", "ORGANIZATION_WIDE", "Telemetry pipelines, BI warehousing, experimentation metrics, and ML insights."),
            new DeptSpec("DEPT-QALT-01", "Quality Assurance", "Quality", "check-circle", "ORGANIZATION_WIDE", "Automated regression suites, end-to-end testing, and release certification."),
            new DeptSpec("DEPT-CUST-01", "Customer Success", "Customer", "users", "ORGANIZATION_WIDE", "Enterprise onboarding, technical support engineering, and adoption playbooks."),
            new DeptSpec("DEPT-SALE-01", "Sales & Partnerships", "Growth", "trending-up", "ORGANIZATION_WIDE", "Mid-market expansion, strategic alliances, and enterprise solution consulting."),
            new DeptSpec("DEPT-PEOP-01", "People & Operations", "Operations", "heart", "ORGANIZATION_WIDE", "Talent acquisition, employee onboarding, workplace programs, and culture."),
            new DeptSpec("DEPT-FINL-01", "Finance & Legal", "Finance", "briefcase", "RESTRICTED", "FP&A forecasting, commercial contracts, billing compliance, and procurement.")
    );

    private static final List<TeamSpec> TEAM_SPECS = List.of(
            new TeamSpec(0, "TEAM-01", "Backend Platform", "Development", "cpu", "Java services, PostgreSQL tuning, and API contracts."),
            new TeamSpec(0, "TEAM-02", "Frontend Studio", "Frontend", "layout", "Design tokens, dashboards, and accessible web components."),
            new TeamSpec(0, "TEAM-03", "Mobile Core", "Mobile", "smartphone", "Cross-platform mobile workflows and offline sync."),
            new TeamSpec(1, "TEAM-04", "Design Systems", "Design", "palette", "Component libraries, typography, and motion guidelines."),
            new TeamSpec(1, "TEAM-05", "Core Product", "Product", "compass", "Quarter planning, specifications, and feature telemetry."),
            new TeamSpec(1, "TEAM-06", "UX Research Lab", "Research", "sparkles", "Customer interviews, usability studies, and journey maps."),
            new TeamSpec(2, "TEAM-07", "Cloud & SRE", "Infrastructure", "server", "Multi-region uptime, incident response, and FinOps."),
            new TeamSpec(2, "TEAM-08", "Release Infra", "DevOps", "git-branch", "Build pipelines, container automation, and staging environments."),
            new TeamSpec(3, "TEAM-09", "AppSec & IAM", "Security", "lock", "Authentication hardening, pen testing, and RBAC policies."),
            new TeamSpec(3, "TEAM-10", "SOC2 Compliance", "Governance", "file-check", "Audit controls, vendor security, and data governance."),
            new TeamSpec(4, "TEAM-11", "Data Pipelines", "Data", "database", "Event streaming, warehouse ETL, and lineage monitoring."),
            new TeamSpec(4, "TEAM-12", "Applied ML", "AI", "zap", "Smart scheduling, forecasting models, and search relevance."),
            new TeamSpec(5, "TEAM-13", "Automation QA", "Quality", "check-square", "Integration test frameworks and CI quality gates."),
            new TeamSpec(5, "TEAM-14", "Load & Perf QA", "Performance", "activity", "Throughput benchmarks, chaos testing, and latency profiling."),
            new TeamSpec(6, "TEAM-15", "Enterprise Onboarding", "Success", "user-check", "Guided rollouts, customer training, and migration workshops."),
            new TeamSpec(6, "TEAM-16", "Technical Support", "Support", "life-buoy", "Tier-2 escalations, SLA tracking, and bug triage."),
            new TeamSpec(7, "TEAM-17", "Mid-Market Sales", "Sales", "briefcase", "Outbound pipeline, product demos, and deal closing."),
            new TeamSpec(7, "TEAM-18", "Strategic Alliances", "Partnerships", "globe", "Ecosystem integrations and co-marketing partners."),
            new TeamSpec(8, "TEAM-19", "Talent Acquisition", "Recruiting", "award", "Technical hiring pipelines and candidate experience."),
            new TeamSpec(8, "TEAM-20", "Workplace Ops", "Operations", "home", "Employee enablement, rituals, and hybrid logistics."),
            new TeamSpec(9, "TEAM-21", "Corporate Finance", "Finance", "dollar-sign", "Revenue operations, invoicing, and departmental budgets."),
            new TeamSpec(9, "TEAM-22", "Legal & Procurement", "Legal", "scale", "MSA reviews, privacy addenda, and vendor contracts.")
    );

    private static final List<EmpSpec> GENERATED_EMP_SPECS = List.of(
            // Dept 0: Engineering (7 generated + Owner #0 = 8 total in Engg)
            new EmpSpec("Aarav", "Mehta", "VP of Engineering", MembershipRole.ADMIN, 0, 0, "Bengaluru / Hybrid", "lime"),
            new EmpSpec("Maya", "Lin", "Principal Backend Engineer", MembershipRole.MANAGER, 0, 0, "San Francisco", "lavender"),
            new EmpSpec("Lucas", "Vance", "Senior Java Engineer", MembershipRole.MEMBER, 0, 0, "Remote", "mint"),
            new EmpSpec("Priya", "Nair", "Staff Frontend Architect", MembershipRole.MANAGER, 0, 1, "Bengaluru / Hybrid", "peach"),
            new EmpSpec("Ethan", "Brooks", "Senior UI Engineer", MembershipRole.MEMBER, 0, 1, "London / Hybrid", "lavender"),
            new EmpSpec("Zara", "Khan", "Mobile Engineering Lead", MembershipRole.MANAGER, 0, 2, "Remote", "lime"),
            new EmpSpec("Noah", "Patel", "iOS & Android Engineer", MembershipRole.MEMBER, 0, 2, "Bengaluru", "mint"),
            // Dept 1: Product & Design (6)
            new EmpSpec("Ananya", "Rao", "Head of Product & Design", MembershipRole.ADMIN, 1, 4, "Bengaluru / Hybrid", "peach"),
            new EmpSpec("Liam", "OConnor", "Lead Design Systems", MembershipRole.MANAGER, 1, 3, "Dublin / Remote", "lavender"),
            new EmpSpec("Sophia", "Chen", "Senior UI/UX Designer", MembershipRole.MEMBER, 1, 3, "San Francisco", "lime"),
            new EmpSpec("Rohan", "Kapoor", "Principal Product Manager", MembershipRole.MANAGER, 1, 4, "Mumbai / Hybrid", "mint"),
            new EmpSpec("Chloe", "Moreau", "UX Research Lead", MembershipRole.MANAGER, 1, 5, "Paris / Remote", "peach"),
            new EmpSpec("Mateo", "Silva", "Product Researcher", MembershipRole.MEMBER, 1, 5, "Remote", "lavender"),
            // Dept 2: Cloud & Infrastructure (5)
            new EmpSpec("Nadia", "Hassan", "Head of Cloud & SRE", MembershipRole.ADMIN, 2, 6, "London / Hybrid", "mint"),
            new EmpSpec("Oliver", "Grant", "Staff Site Reliability Eng", MembershipRole.MANAGER, 2, 6, "Remote", "peach"),
            new EmpSpec("Kavya", "Iyer", "Kubernetes Platform Dev", MembershipRole.MEMBER, 2, 6, "Bengaluru", "lime"),
            new EmpSpec("Elena", "Rostova", "Release Infra Lead", MembershipRole.MANAGER, 2, 7, "Berlin / Hybrid", "lavender"),
            new EmpSpec("Daniel", "Park", "CI/CD Systems Engineer", MembershipRole.MEMBER, 2, 7, "Remote", "mint"),
            // Dept 3: Security & Compliance (5)
            new EmpSpec("Meera", "Joshi", "CISO & Head of Security", MembershipRole.MANAGER, 3, 8, "Bengaluru / Hybrid", "peach"),
            new EmpSpec("Julian", "Mercer", "Principal AppSec Engineer", MembershipRole.MEMBER, 3, 8, "New York / Hybrid", "lavender"),
            new EmpSpec("Aria", "Bennett", "IAM Security Specialist", MembershipRole.MEMBER, 3, 8, "Remote", "lime"),
            new EmpSpec("Vikram", "Desai", "SOC2 Compliance Lead", MembershipRole.MANAGER, 3, 9, "Pune / Hybrid", "mint"),
            new EmpSpec("Hannah", "Keller", "Risk & Governance Analyst", MembershipRole.MEMBER, 3, 9, "London", "peach"),
            // Dept 4: Data & AI Analytics (5)
            new EmpSpec("Leo", "Wright", "Head of Data & AI", MembershipRole.MANAGER, 4, 10, "San Francisco", "lavender"),
            new EmpSpec("Tessa", "Alvarez", "Staff Data Engineer", MembershipRole.MEMBER, 4, 10, "Remote", "mint"),
            new EmpSpec("Soren", "Lindqvist", "Analytics Engineer", MembershipRole.MEMBER, 4, 10, "Stockholm / Remote", "lime"),
            new EmpSpec("Nora", "Hayes", "Lead ML Engineer", MembershipRole.MANAGER, 4, 11, "London / Hybrid", "peach"),
            new EmpSpec("Arjun", "Verma", "Applied AI Scientist", MembershipRole.MEMBER, 4, 11, "Bengaluru", "lavender"),
            // Dept 5: Quality Assurance (4)
            new EmpSpec("Clara", "Dubois", "Head of Quality Assurance", MembershipRole.MANAGER, 5, 12, "Paris / Hybrid", "mint"),
            new EmpSpec("Marcus", "Stone", "Senior SDET", MembershipRole.MEMBER, 5, 12, "Remote", "peach"),
            new EmpSpec("Diya", "Sen", "Lead Performance QA", MembershipRole.MANAGER, 5, 13, "Hyderabad / Hybrid", "lime"),
            new EmpSpec("Nathan", "Cole", "Chaos & Load Engineer", MembershipRole.MEMBER, 5, 13, "Remote", "lavender"),
            // Dept 6: Customer Success (5)
            new EmpSpec("Isla", "Murray", "VP of Customer Success", MembershipRole.MANAGER, 6, 14, "London / Hybrid", "peach"),
            new EmpSpec("Kabir", "Sharma", "Enterprise Onboarding Lead", MembershipRole.MEMBER, 6, 14, "Delhi NCR / Hybrid", "mint"),
            new EmpSpec("Freya", "Nielsen", "Customer Solutions Spec", MembershipRole.MEMBER, 6, 14, "Remote", "lime"),
            new EmpSpec("Owen", "Foster", "Support Engineering Lead", MembershipRole.MANAGER, 6, 15, "Toronto / Remote", "lavender"),
            new EmpSpec("Sana", "Malik", "Escalations Engineer", MembershipRole.MEMBER, 6, 15, "Bengaluru", "peach"),
            // Dept 7: Sales & Partnerships (4)
            new EmpSpec("Felix", "Weber", "Head of Sales & Alliances", MembershipRole.MANAGER, 7, 16, "Munich / Hybrid", "mint"),
            new EmpSpec("Rachel", "Kim", "Enterprise Account Exec", MembershipRole.MEMBER, 7, 16, "New York", "lime"),
            new EmpSpec("Siddharth", "Banerjee", "Strategic Partnerships Lead", MembershipRole.MANAGER, 7, 17, "Mumbai / Hybrid", "lavender"),
            new EmpSpec("Camille", "Laurent", "Partner Solutions Manager", MembershipRole.MEMBER, 7, 17, "Paris", "peach"),
            // Dept 8: People & Operations (4)
            new EmpSpec("Victor", "Cross", "Head of People & Ops", MembershipRole.MANAGER, 8, 18, "London / Hybrid", "mint"),
            new EmpSpec("Leah", "Gold", "Technical Recruiter Lead", MembershipRole.MEMBER, 8, 18, "Remote", "lavender"),
            new EmpSpec("Dev", "Menon", "Workplace Ops Lead", MembershipRole.MANAGER, 8, 19, "Bengaluru", "lime"),
            new EmpSpec("Grace", "Howard", "People Experience Coord", MembershipRole.MEMBER, 8, 19, "Remote", "peach"),
            // Dept 9: Finance & Legal (4)
            new EmpSpec("Henrik", "Solberg", "VP of Finance & Legal", MembershipRole.MANAGER, 9, 20, "London / Hybrid", "lavender"),
            new EmpSpec("Tara", "Bhat", "Senior FP&A Analyst", MembershipRole.MEMBER, 9, 20, "Bengaluru", "mint"),
            new EmpSpec("Jordan", "Ellis", "Lead Corporate Counsel", MembershipRole.MEMBER, 9, 21, "New York / Remote", "lime"),
            new EmpSpec("Samira", "Khoury", "Procurement Operations", MembershipRole.MEMBER, 9, 21, "Remote", "peach")
    );

    private static final List<ProjectSpec> PROJECT_SPECS = List.of(
            new ProjectSpec("PRJ-101", "Multi-Tenant API Gateway v3", "Platform", 0, ProjectStatus.ACTIVE, "ON_TRACK", "HIGH", 72, -35, 18, null),
            new ProjectSpec("PRJ-102", "BRICK Web Design System 2.0", "Design", 3, ProjectStatus.ACTIVE, "ON_TRACK", "HIGH", 64, -28, 14, null),
            new ProjectSpec("PRJ-103", "Mobile Offline Sync Engine", "Mobile", 2, ProjectStatus.ACTIVE, "AT_RISK", "URGENT", 48, -24, 9, null),
            new ProjectSpec("PRJ-104", "Zero-Downtime Postgres Upgrade", "Infra", 6, ProjectStatus.ACTIVE, "ON_TRACK", "HIGH", 80, -21, 10, null),
            new ProjectSpec("PRJ-105", "SOC 2 Type II Evidence Hub", "Security", 9, ProjectStatus.ACTIVE, "AT_RISK", "URGENT", 56, -30, 12, null),
            new ProjectSpec("PRJ-106", "Real-Time Telemetry Warehouse", "Data", 10, ProjectStatus.ACTIVE, "ON_TRACK", "MEDIUM", 52, -18, 25, null),
            new ProjectSpec("PRJ-107", "Smart Priority & Workload ML", "AI", 11, ProjectStatus.ACTIVE, "ON_TRACK", "MEDIUM", 38, -14, 34, null),
            new ProjectSpec("PRJ-108", "Playwright E2E Release Gate", "Quality", 12, ProjectStatus.ACTIVE, "ON_TRACK", "HIGH", 76, -20, 7, null),
            new ProjectSpec("PRJ-109", "Enterprise Customer Playbook", "Customer", 14, ProjectStatus.ACTIVE, "ON_TRACK", "MEDIUM", 60, -16, 20, null),
            new ProjectSpec("PRJ-110", "Automated Renewal CRM Sync", "Sales", 16, ProjectStatus.ACTIVE, "NEEDS_ATTENTION", "HIGH", 42, -25, 6, null),
            new ProjectSpec("PRJ-111", "Hybrid Onboarding Experience", "People", 18, ProjectStatus.ACTIVE, "ON_TRACK", "LOW", 55, -15, 28, null),
            new ProjectSpec("PRJ-112", "Usage-Based Billing Engine", "Finance", 20, ProjectStatus.ACTIVE, "ON_TRACK", "HIGH", 68, -22, 16, null),
            new ProjectSpec("PRJ-113", "Frontend Accessibility Audit", "Frontend", 1, ProjectStatus.ACTIVE, "ON_TRACK", "MEDIUM", 84, -19, 4, null),
            // 6 Completed projects (spanning trailing 15..140 days; mix of on-time & delayed)
            new ProjectSpec("PRJ-114", "My Profile & Security Center", "Frontend", 1, ProjectStatus.COMPLETED, "ON_TRACK", "HIGH", 100, -32, -2, 3),
            new ProjectSpec("PRJ-115", "SSO & Hardware Passkey Beta", "Security", 8, ProjectStatus.COMPLETED, "ON_TRACK", "URGENT", 100, -48, -10, 12),
            new ProjectSpec("PRJ-116", "CI Container Layer Caching", "Infra", 7, ProjectStatus.COMPLETED, "ON_TRACK", "MEDIUM", 100, -68, -42, 38),
            new ProjectSpec("PRJ-117", "Customer Sentiment Surveys", "Research", 5, ProjectStatus.COMPLETED, "ON_TRACK", "MEDIUM", 100, -90, -55, 58),
            new ProjectSpec("PRJ-118", "Core Analytics Metric API", "Data", 10, ProjectStatus.COMPLETED, "ON_TRACK", "HIGH", 100, -115, -80, 76),
            new ProjectSpec("PRJ-119", "Q3 SLA Triage Workflow", "Support", 15, ProjectStatus.COMPLETED, "ON_TRACK", "HIGH", 100, -142, -105, 110),
            // 2 Active, 2 On Hold, 1 Cancelled
            new ProjectSpec("PRJ-120", "Next-Gen Partner Portal", "Partnerships", 17, ProjectStatus.ACTIVE, "ON_TRACK", "MEDIUM", 10, -4, 52, null),
            new ProjectSpec("PRJ-121", "Chaos Latency Benchmarks", "Quality", 13, ProjectStatus.ACTIVE, "ON_TRACK", "LOW", 15, -3, 45, null),
            new ProjectSpec("PRJ-122", "Global Office Directory Sync", "Operations", 19, ProjectStatus.ON_HOLD, "AT_RISK", "LOW", 30, -35, 30, null),
            new ProjectSpec("PRJ-123", "Vendor Procurement Revamp", "Legal", 21, ProjectStatus.ON_HOLD, "NEEDS_ATTENTION", "MEDIUM", 25, -40, 22, null),
            new ProjectSpec("PRJ-124", "Legacy SOAP Bridge Retirement", "Platform", 4, ProjectStatus.CANCELLED, "AT_RISK", "LOW", 20, -28, -5, null)
    );

    @Transactional
    public SeedResult seedEnterpriseWorkspace(boolean forceReset) {
        Organization org = resolveTargetOrganization();
        OrganizationMembership ownerMembership = resolveOwnerMembership(org.getId());
        User ownerUser = ownerMembership.getUser();
        Employee ownerEmp = ensureOwnerEmployee(org, ownerUser);

        if (forceReset) {
            cleanupOrganizationOperationalData(org.getId(), ownerUser.getId(), ownerEmp.getId());
        }

        String defaultHash = passwordEncoder.encode(DEFAULT_SEED_PASSWORD);
        LocalDate today = LocalDate.now(DEFAULT_ZONE);
        Instant now = Instant.now();

        // 1. Create 10 Departments
        List<Department> departments = new ArrayList<>();
        for (int i = 0; i < DEPT_SPECS.size(); i++) {
            DeptSpec d = DEPT_SPECS.get(i);
            Department dept = departmentRepository.save(Department.builder()
                    .organization(org)
                    .departmentCode(d.code())
                    .name(d.name())
                    .subtitle(d.category() + " Division")
                    .description(d.desc())
                    .category(d.category())
                    .icon(d.icon())
                    .visibility(d.visibility())
                    .status("ACTIVE")
                    .allowTeamCreation(true)
                    .sortOrder(i + 1)
                    .createdBy(ownerUser)
                    .build());
            departments.add(dept);
        }
        entityManager.flush();

        // 2. Preserve Owner as Employee #0 + Create 49 Employees (Total = 50)
        List<Employee> employees = new ArrayList<>();
        List<User> users = new ArrayList<>();

        ownerEmp.setDepartment(departments.get(0));
        ownerEmp.setDepartmentName(departments.get(0).getName());
        if (ownerEmp.getCompanyName() == null || ownerEmp.getCompanyName().isBlank()) {
            ownerEmp.setCompanyName(org.getName());
        }
        ownerEmp = employeeRepository.save(ownerEmp);
        employees.add(ownerEmp);
        users.add(ownerUser);

        ensureOwnerProfileAndPrefs(ownerUser, org, departments.get(0));

        // 10 Dept head indices into employees list (1..49)
        int[] deptHeadEmpIndices = {1, 8, 14, 19, 24, 29, 33, 38, 42, 46};
        int[] deptAsstEmpIndices = {2, 9, 15, 22, 27, 31, 36, 40, 44, 48};

        for (int i = 0; i < GENERATED_EMP_SPECS.size(); i++) {
            int empNum = i + 2; // 2..50
            EmpSpec es = GENERATED_EMP_SPECS.get(i);
            String fullName = es.first() + " " + es.last();
            String initials = ("" + es.first().charAt(0) + es.last().charAt(0)).toUpperCase(Locale.ROOT);
            String email = (es.first() + "." + es.last() + "@halulo.brick.app").toLowerCase(Locale.ROOT);

            User u = userRepository.save(User.builder()
                    .email(email)
                    .fullName(fullName)
                    .passwordHash(defaultHash)
                    .status(UserStatus.ACTIVE)
                    .lastLoginAt(now.minus(empNum % 5, ChronoUnit.DAYS))
                    .build());
            membershipRepository.save(OrganizationMembership.builder()
                    .organization(org)
                    .user(u)
                    .role(es.role())
                    .status(MembershipStatus.ACTIVE)
                    .build());

            userProfileRepository.save(UserProfile.builder()
                    .user(u)
                    .firstName(es.first())
                    .lastName(es.last())
                    .displayName(fullName)
                    .jobTitle(es.title())
                    .phoneNumber("+1-555-02" + String.format("%02d", empNum))
                    .bio(fullName + " works as " + es.title() + " inside " + departments.get(es.deptIdx()).getName() + ".")
                    .build());
            userPreferenceRepository.save(UserPreference.builder()
                    .user(u)
                    .timezone("Asia/Kolkata")
                    .language("English")
                    .theme(i % 7 == 0 ? "dark" : "light")
                    .build());
            userSkillRepository.save(UserSkill.builder()
                    .user(u)
                    .skillName(departments.get(es.deptIdx()).getCategory() + " Delivery")
                    .proficiencyLevel(es.role() == MembershipRole.MEMBER ? "ADVANCED" : "EXPERT")
                    .yearsOfExperience(3 + (i % 7))
                    .build());
            userLanguageRepository.save(UserLanguage.builder()
                    .user(u)
                    .languageName("English")
                    .proficiency("Native / Bilingual")
                    .build());

            String empStatus = (empNum == 49) ? "SUSPENDED" : (empNum == 50 ? "PENDING_VERIFICATION" : "ACTIVE");
            Department empDept = departments.get(es.deptIdx());
            Employee emp = employeeRepository.save(Employee.builder()
                    .organization(org)
                    .user(u)
                    .employeeIdNumber("EMP-" + String.format("%03d", empNum))
                    .firstName(es.first())
                    .lastName(es.last())
                    .fullName(fullName)
                    .initials(initials)
                    .email(email)
                    .phone("+1 (555) 020-" + String.format("%04d", 1000 + empNum))
                    .jobTitle(es.title())
                    .department(empDept)
                    .departmentName(empDept.getName())
                    .companyName(org.getName())
                    .shortBio(es.title() + " in " + empDept.getName() + ".")
                    .detailedBio(fullName + " leads initiatives in " + TEAM_SPECS.get(es.teamIdx()).name() + " at " + org.getName() + ".")
                    .cardTheme(es.theme())
                    .roleTitle(switch (es.role()) {
                        case ADMIN -> "Admin";
                        case MANAGER -> "Manager";
                        default -> "Employee";
                    })
                    .employmentType(empNum % 12 == 0 ? "Contractor" : "Full-time")
                    .workLocation(es.loc())
                    .joiningDate(today.minusDays(320L - (empNum * 4L)))
                    .status(empStatus)
                    .sortOrder(empNum)
                    .build());

            employees.add(emp);
            users.add(u);
        }
        entityManager.flush();

        // 3. Link Department Heads, Reporting Managers & Department Memberships (50 members)
        for (int d = 0; d < departments.size(); d++) {
            Department dept = departments.get(d);
            Employee headEmp = employees.get(deptHeadEmpIndices[d]);
            User headUser = users.get(deptHeadEmpIndices[d]);
            Employee asstEmp = employees.get(deptAsstEmpIndices[d]);

            dept.setHeadEmployee(headEmp);
            dept.setDepartmentHead(headUser);
            dept.setAssistantDepartmentHead(asstEmp);
            dept.setReportingManager(ownerEmp);
            departmentRepository.save(dept);

            departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                    .organization(org).department(dept).employee(headEmp)
                    .roleType("DEPARTMENT_HEAD").active(true).assignedBy(ownerUser)
                    .changeReason("Initial organizational chart head assignment")
                    .build());
            departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                    .organization(org).department(dept).employee(asstEmp)
                    .roleType("ASSISTANT_HEAD").active(true).assignedBy(ownerUser)
                    .changeReason("Department backup leadership")
                    .build());
            departmentActivityRepository.save(DepartmentActivity.builder()
                    .organization(org).department(dept).actorUser(ownerUser).actorName(ownerUser.getFullName())
                    .actionType("DEPARTMENT_CREATED")
                    .summary("Initialized " + dept.getName() + " led by " + headEmp.getFullName() + ".")
                    .build());
        }

        // Reporting lines + primary department_members + responsibilities
        departmentMemberRepository.save(DepartmentMember.builder()
                .organization(org).department(departments.get(0)).employee(ownerEmp)
                .departmentRole("Executive Sponsor").responsibility("Workspace Architecture & Governance")
                .membershipStatus("ACTIVE").primary(true).addedBy(ownerUser)
                .build());
        employeeResponsibilityRepository.save(EmployeeResponsibility.builder()
                .organization(org).employee(ownerEmp).title("Organization & Strategic Roadmap").primary(true).sortOrder(1)
                .build());

        for (int i = 0; i < GENERATED_EMP_SPECS.size(); i++) {
            EmpSpec es = GENERATED_EMP_SPECS.get(i);
            Employee emp = employees.get(i + 1);
            Department dept = departments.get(es.deptIdx());
            Employee deptHead = employees.get(deptHeadEmpIndices[es.deptIdx()]);
            boolean isDeptHead = (i + 1) == deptHeadEmpIndices[es.deptIdx()];

            Employee manager = isDeptHead ? ownerEmp : deptHead;
            emp.setReportingManager(manager);
            emp.setReportingManagerName(manager.getFullName());
            employeeRepository.save(emp);

            String deptRole = isDeptHead ? "Department Head"
                    : ((i + 1) == deptAsstEmpIndices[es.deptIdx()] ? "Assistant Department Head" : "Member");
            departmentMemberRepository.save(DepartmentMember.builder()
                    .organization(org).department(dept).employee(emp)
                    .departmentRole(deptRole).responsibility(es.title())
                    .membershipStatus("ACTIVE").primary(true).addedBy(ownerUser)
                    .build());
            employeeResponsibilityRepository.save(EmployeeResponsibility.builder()
                    .organization(org).employee(emp).title(es.title() + " deliverables").primary(true).sortOrder(1)
                    .build());
            employeeCollaborationRepository.save(EmployeeCollaboration.builder()
                    .organization(org).employee(emp).partnerName(manager.getFullName()).partnerInitials(manager.getInitials())
                    .projectTitle(dept.getName() + " Quarter Sync").statusLabel("Active")
                    .cardTheme(es.theme()).sortOrder(1)
                    .build());
        }
        entityManager.flush();

        // 4. Create 22 Teams & Assign Memberships / Leads
        Map<Integer, List<Integer>> teamToEmpIndices = new LinkedHashMap<>();
        for (int t = 0; t < TEAM_SPECS.size(); t++) {
            teamToEmpIndices.put(t, new ArrayList<>());
        }
        for (int i = 0; i < GENERATED_EMP_SPECS.size(); i++) {
            teamToEmpIndices.get(GENERATED_EMP_SPECS.get(i).teamIdx()).add(i + 1);
        }

        List<Team> teams = new ArrayList<>();
        for (int t = 0; t < TEAM_SPECS.size(); t++) {
            TeamSpec ts = TEAM_SPECS.get(t);
            Department dept = departments.get(ts.deptIdx());
            List<Integer> memberIndices = teamToEmpIndices.get(t);
            int leadIdx = memberIndices.isEmpty() ? deptHeadEmpIndices[ts.deptIdx()] : memberIndices.get(0);
            Employee leadEmp = employees.get(leadIdx);
            Employee asstEmp = memberIndices.size() > 1 ? employees.get(memberIndices.get(1)) : null;

            Team team = teamRepository.save(Team.builder()
                    .organization(org)
                    .department(dept)
                    .name(ts.name())
                    .code(ts.code())
                    .description(ts.desc())
                    .category(ts.category())
                    .icon(ts.icon())
                    .status("ACTIVE")
                    .visibility(dept.getVisibility())
                    .teamLead(leadEmp)
                    .assistantTeamLead(asstEmp)
                    .reportingManager(employees.get(deptHeadEmpIndices[ts.deptIdx()]))
                    .createdBy(ownerUser)
                    .build());
            teams.add(team);

            teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                    .organization(org).team(team).leadEmployee(leadEmp)
                    .roleType("TEAM_LEAD").active(true).assignedBy(ownerUser)
                    .changeReason("Initial team formation")
                    .build());
            if (asstEmp != null) {
                teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                        .organization(org).team(team).leadEmployee(asstEmp)
                        .roleType("ASSISTANT_LEAD").active(true).assignedBy(ownerUser)
                        .changeReason("Team co-lead assignment")
                        .build());
            }
            for (String pKey : List.of("VIEW_PROJECTS", "MANAGE_TASKS", "CHRONICLE_UPDATES")) {
                teamPermissionRepository.save(TeamPermission.builder()
                        .organization(org).team(team).permissionKey(pKey).permissionValue("ENABLED")
                        .build());
            }

            // Add owner to first 2 teams so owner belongs to multi-team engineering initiatives
            if (t == 0 || t == 4) {
                teamMemberRepository.save(TeamMember.builder()
                        .organization(org).team(team).employee(ownerEmp)
                        .memberRole("Sponsor").status("ACTIVE").joinedDate(today.minusDays(90)).addedBy(ownerUser)
                        .build());
            }
            for (int mPos = 0; mPos < memberIndices.size(); mPos++) {
                Employee mem = employees.get(memberIndices.get(mPos));
                String role = (mPos == 0) ? "Team Lead" : (mPos == 1 && asstEmp != null ? "Assistant Lead" : "Member");
                teamMemberRepository.save(TeamMember.builder()
                        .organization(org).team(team).employee(mem)
                        .memberRole(role).status("ACTIVE").joinedDate(today.minusDays(60L - mPos)).addedBy(ownerUser)
                        .build());
            }
            teamActivityRepository.save(TeamActivity.builder()
                    .organization(org).team(team).actorUser(ownerUser).actorName(ownerUser.getFullName())
                    .actionType("TEAM_CREATED").summary("Formed " + team.getName() + " under " + dept.getName() + ".")
                    .build());
        }
        entityManager.flush();

        // 5. Create 24 Projects, Team Assignments, Members, Milestones, Specs, Decisions & Docs
        List<Project> projects = new ArrayList<>();
        int milestoneCount = 0;
        for (int pIdx = 0; pIdx < PROJECT_SPECS.size(); pIdx++) {
            ProjectSpec ps = PROJECT_SPECS.get(pIdx);
            Team team = teams.get(ps.teamIdx());
            Department dept = team.getDepartment();
            Employee leadEmp = team.getTeamLead();
            User leadUser = leadEmp.getUser() != null ? leadEmp.getUser() : ownerUser;
            boolean assignToOwner = (pIdx < 5 || pIdx == 13 || pIdx == 14 || pIdx == 19);

            User projectOwner = assignToOwner ? ownerUser : leadUser;
            Instant completedAt = ps.completedDaysAgo() != null
                    ? now.minus(ps.completedDaysAgo(), ChronoUnit.DAYS)
                    : null;

            Project proj = projectRepository.save(Project.builder()
                    .organization(org)
                    .projectCode(ps.code())
                    .name(ps.name())
                    .description(team.getName() + " initiative delivering " + ps.name() + " across " + dept.getName() + ".")
                    .status(ps.status())
                    .health(ps.health())
                    .priority(ps.prio())
                    .projectType(ps.type())
                    .departmentId(dept.getId())
                    .teamId(team.getId())
                    .teamName(team.getName())
                    .teamLead(leadUser)
                    .owner(projectOwner)
                    .createdBy(ownerUser)
                    .progress(ps.progress())
                    .startDate(today.plusDays(ps.startDaysOffset()))
                    .dueDate(today.plusDays(ps.dueDaysOffset()))
                    .completedAt(completedAt)
                    .clientName("halulo Internal")
                    .goals("Ship measurable milestone quality and SLA stability for " + ps.name() + ".")
                    .deliverables("Architecture spec, reviewed rollout, and production monitoring.")
                    .build());
            projects.add(proj);

            projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                    .organization(org).project(proj).team(team).primary(true).assignedBy(ownerUser)
                    .build());

            Set<UUID> addedUsers = new HashSet<>();
            addProjectMember(org, proj, projectOwner, "OWNER", addedUsers);
            addProjectMember(org, proj, leadUser, "LEAD", addedUsers);
            if (assignToOwner) {
                addProjectMember(org, proj, ownerUser, "LEAD", addedUsers);
            }
            for (Integer idx : teamToEmpIndices.get(ps.teamIdx())) {
                addProjectMember(org, proj, users.get(idx), "CONTRIBUTOR", addedUsers);
            }

            // 3-4 milestones per project (24 * 3 + 12 = 84)
            int msTotal = (pIdx % 2 == 0) ? 4 : 3;
            for (int m = 1; m <= msTotal; m++) {
                MilestoneStatus mStatus;
                Instant mCompAt = null;
                if (ps.status() == ProjectStatus.COMPLETED || m == 1) {
                    mStatus = MilestoneStatus.COMPLETED;
                    mCompAt = completedAt != null ? completedAt.minus(2L * (msTotal - m), ChronoUnit.DAYS)
                            : now.minus(12L - m, ChronoUnit.DAYS);
                } else if (m == 2 && ps.status() == ProjectStatus.ACTIVE) {
                    mStatus = MilestoneStatus.CURRENT;
                } else {
                    mStatus = MilestoneStatus.UPCOMING;
                }
                projectMilestoneRepository.save(ProjectMilestone.builder()
                        .organization(org).project(proj).seqNum(m)
                        .code("M" + m)
                        .name(switch (m) {
                            case 1 -> "Discovery & Architecture Spec";
                            case 2 -> "Core Implementation & Peer Review";
                            case 3 -> "Integration QA & Verification";
                            default -> "Production Rollout & Handover";
                        })
                        .description("Phase " + m + " deliverable for " + proj.getName())
                        .status(mStatus)
                        .statusLabel(mStatus.name())
                        .dueDate(today.plusDays(ps.dueDaysOffset() - (long) (msTotal - m) * 5))
                        .completedAt(mCompAt)
                        .build());
                milestoneCount++;
            }

            projectSpecificationRepository.save(ProjectSpecification.builder()
                    .organization(org).project(proj)
                    .title(proj.getName() + " Specification")
                    .objectives("Deliver scalable " + ps.type().toLowerCase(Locale.ROOT) + " capabilities for halulo.")
                    .deliverables("Production release, automated test suite, and runbook documentation.")
                    .successCriteria("Zero P0 regressions and < 200ms p95 API latency.")
                    .clientName("halulo Workspace")
                    .focusArea(dept.getName())
                    .build());

            DecisionStatus dStatus = (pIdx % 3 == 0) ? DecisionStatus.PENDING
                    : (pIdx % 3 == 1 ? DecisionStatus.APPROVED : DecisionStatus.IN_REVIEW);
            projectDecisionRepository.save(ProjectDecision.builder()
                    .organization(org).project(proj)
                    .decisionCode("DEC-" + (101 + pIdx))
                    .title("Rollout approval gate for " + proj.getName())
                    .subTitle(team.getName() + " sign-off")
                    .description("Confirm staging validation, security sign-off, and customer rollout plan.")
                    .status(dStatus)
                    .dueDate(today.plusDays(3 + (pIdx % 10)))
                    .decider(ownerUser)
                    .decidedAt(dStatus == DecisionStatus.APPROVED ? now.minus(4, ChronoUnit.DAYS) : null)
                    .indicatorColor(dStatus == DecisionStatus.APPROVED ? "lime" : "amber")
                    .actionLabel("Review Decision")
                    .actionUrl("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + proj.getId())
                    .build());

            projectDocumentRepository.save(ProjectDocument.builder()
                    .organization(org).project(proj)
                    .docNumber("DOC-" + (101 + pIdx))
                    .title(proj.getName() + " Design & Runbook")
                    .category("Architecture Spec")
                    .categoryKey("Specs")
                    .fileType("DOC")
                    .fileSize("42 KB")
                    .content("Technical design notes, dependencies, and rollout verification steps for " + proj.getName() + ".")
                    .author(leadUser)
                    .isPinned(pIdx < 4)
                    .build());

            if (pIdx < 4) {
                userPinnedProjectRepository.save(UserPinnedProject.builder()
                        .organization(org).user(ownerUser).project(proj).sortOrder(pIdx + 1)
                        .build());
            }
        }
        entityManager.flush();

        // 6. Create 150 Tasks + Subtasks + Assignments + Status History
        List<Task> tasks = new ArrayList<>();
        Map<UUID, List<ProjectMilestone>> projMilestonesMap = new HashMap<>();
        for (Project p : projects) {
            projMilestonesMap.put(p.getId(), projectMilestoneRepository.findByProjectIdOrderBySeqNumAsc(p.getId()));
        }

        for (int t = 1; t <= 150; t++) {
            Project proj = projects.get((t - 1) % projects.size());
            List<ProjectMilestone> pMs = projMilestonesMap.get(proj.getId());
            ProjectMilestone ms = pMs.isEmpty() ? null : pMs.get(Math.min(1, pMs.size() - 1));

            // First 24 tasks actively assigned to Owner SIVASURYA S so dashboards & Personal Overview are richly populated
            int assigneeUserIdx = (t <= 24) ? 0 : (((t - 25) % (users.size() - 1)) + 1);
            User assignee = users.get(assigneeUserIdx);
            User creator = proj.getOwner() != null ? proj.getOwner() : ownerUser;

            TaskStatus st;
            if (proj.getStatus() == ProjectStatus.COMPLETED) {
                st = TaskStatus.COMPLETED;
            } else if (proj.getStatus() == ProjectStatus.CANCELLED) {
                st = TaskStatus.CANCELLED;
            } else {
                int mod = t % 10;
                if (mod == 0 || mod == 3 || mod == 6) st = TaskStatus.COMPLETED;
                else if (mod == 1 || mod == 4 || mod == 8) st = TaskStatus.IN_PROGRESS;
                else if (mod == 2) st = TaskStatus.IN_REVIEW;
                else if (mod == 5 || mod == 7) st = TaskStatus.TODO;
                else st = (t % 20 == 9) ? TaskStatus.CANCELLED : TaskStatus.BLOCKED;
            }

            TaskPriority prio = switch (t % 4) {
                case 0 -> TaskPriority.URGENT;
                case 1 -> TaskPriority.HIGH;
                case 2 -> TaskPriority.MEDIUM;
                default -> TaskPriority.LOW;
            };
            KanbanColumn col = (st == TaskStatus.IN_PROGRESS || st == TaskStatus.IN_REVIEW || st == TaskStatus.BLOCKED)
                    ? KanbanColumn.NOW
                    : (st == TaskStatus.TODO ? (t % 2 == 0 ? KanbanColumn.NEXT : KanbanColumn.LATER) : KanbanColumn.LATER);

            LocalDate startDate = today.minusDays(8 + (t % 45));
            Instant startedAt = (st != TaskStatus.TODO)
                    ? startDate.atTime(9, 30).atZone(DEFAULT_ZONE).toInstant()
                    : null;

            LocalDate dueDate;
            Instant completedAt = null;
            if (st == TaskStatus.COMPLETED) {
                int compAgo = (t <= 24) ? (2 + (t * 5) % 135) : (1 + (t * 7) % 140);
                completedAt = now.minus(compAgo, ChronoUnit.DAYS);
                if (startedAt == null || completedAt.isBefore(startedAt)) {
                    startedAt = completedAt.minus(2 + (t % 5), ChronoUnit.DAYS);
                    startDate = LocalDate.ofInstant(startedAt, DEFAULT_ZONE);
                }
                LocalDate compLocal = LocalDate.ofInstant(completedAt, DEFAULT_ZONE);
                dueDate = (t % 5 == 0) ? compLocal.minusDays(2) : compLocal.plusDays(2);
            } else if (t <= 24) {
                dueDate = (t % 7 == 0) ? today.minusDays(2) : today.plusDays(1 + (t % 21));
            } else {
                dueDate = today.plusDays((t % 25) - 5);
            }

            boolean reopenedCycle = (t == 8 || t == 14 || t == 42 || t == 65 || t == 91 || t == 118);
            if (reopenedCycle && st == TaskStatus.COMPLETED) {
                st = TaskStatus.IN_PROGRESS;
                completedAt = null;
                col = KanbanColumn.NOW;
            }

            Task task = taskRepository.save(Task.builder()
                    .organization(org)
                    .project(proj)
                    .milestone(ms)
                    .taskCode("TSK-" + String.format("%03d", t))
                    .title(buildTaskTitle(t, proj.getName()))
                    .description("Scoped deliverable for " + assignee.getFullName() + " under " + proj.getTeamName() + ".")
                    .assignee(assignee)
                    .creator(creator)
                    .priority(prio)
                    .status(st)
                    .kanbanColumn(col)
                    .columnOrder(t)
                    .isBlocked(st == TaskStatus.BLOCKED)
                    .blockerReason(st == TaskStatus.BLOCKED ? "Awaiting security & dependency sign-off" : null)
                    .subtasksCount(t <= 30 ? 2 : 0)
                    .startDate(startDate)
                    .startedAt(startedAt)
                    .dueDate(dueDate)
                    .completedAt(completedAt)
                    .build());
            tasks.add(task);

            taskAssignmentRepository.save(TaskAssignment.builder()
                    .organization(org).task(task).user(assignee).assignedBy(creator).isActive(true)
                    .build());

            if (st != TaskStatus.TODO) {
                taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                        .organization(org).task(task).changedByUser(assignee)
                        .fromStatus("TODO").toStatus("IN_PROGRESS").isReopen(false)
                        .changedAt(startedAt != null ? startedAt : now.minus(3, ChronoUnit.DAYS))
                        .note("Started active implementation")
                        .build());
            }
            if (reopenedCycle) {
                Instant firstDone = now.minus(12, ChronoUnit.DAYS);
                taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                        .organization(org).task(task).changedByUser(assignee)
                        .fromStatus("IN_PROGRESS").toStatus("COMPLETED").isReopen(false)
                        .changedAt(firstDone).note("Initial completion")
                        .build());
                taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                        .organization(org).task(task).changedByUser(creator)
                        .fromStatus("COMPLETED").toStatus("IN_PROGRESS").isReopen(true)
                        .changedAt(now.minus(5, ChronoUnit.DAYS)).note("Reopened during QA edge-case verification")
                        .build());
            } else if (st == TaskStatus.COMPLETED && completedAt != null) {
                taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                        .organization(org).task(task).changedByUser(assignee)
                        .fromStatus("IN_PROGRESS").toStatus("COMPLETED").isReopen(false)
                        .changedAt(completedAt).note("Verified & completed")
                        .build());
            }

            if (t <= 30) {
                taskSubtaskRepository.save(TaskSubtask.builder()
                        .organization(org).task(task).title("Implementation & unit coverage")
                        .isCompleted(st == TaskStatus.COMPLETED || st == TaskStatus.IN_REVIEW).seqNum(1).build());
                taskSubtaskRepository.save(TaskSubtask.builder()
                        .organization(org).task(task).title("Peer review & rollout notes")
                        .isCompleted(st == TaskStatus.COMPLETED).seqNum(2).build());
            }
        }
        entityManager.flush();

        // 7. Create 36 Meetings + Participants + Agenda Items + Comments + 48 Calendar Events
        List<Meeting> meetings = new ArrayList<>();
        int calEventsCount = 0;
        String[] meetingTopics = {
                "Engineering Architecture Review", "Sprint Planning & Capacity Sync", "Design System Critique",
                "Cloud SRE Reliability Review", "SOC 2 Security Readiness", "Telemetry & AI Forecasting Sync",
                "QA Automation Triage", "Enterprise Onboarding Check-in", "Sales Pipeline & Partnerships Review",
                "All-Hands Leadership Standup", "API Latency Optimization", "Quarterly OKR Alignment"
        };
        String[] themes = {"lime", "lavender", "mint", "peach"};

        for (int m = 0; m < 36; m++) {
            MeetingStatus mStatus = (m < 18) ? MeetingStatus.COMPLETED
                    : (m < 34 ? MeetingStatus.SCHEDULED : MeetingStatus.CANCELLED);
            LocalDate mDate = (m < 18)
                    ? today.minusDays(2L + (m * 2L))
                    : (m < 34 ? today.plusDays(m - 18) : today.plusDays(4));
            int hour = 9 + (m % 7);
            String stStr = String.format("%02d:00", hour);
            String enStr = String.format("%02d:00", hour + 1);
            Instant mStart = mDate.atTime(hour, 0).atZone(DEFAULT_ZONE).toInstant();
            Instant mEnd = mStart.plus(1, ChronoUnit.HOURS);

            Project relProj = projects.get(m % projects.size());
            boolean ownerInvolved = (m % 3 == 0 || m < 6);
            User organizer = (m % 6 == 0) ? ownerUser : users.get(1 + ((m * 3) % (users.size() - 1)));
            String title = meetingTopics[m % meetingTopics.length] + " #" + (m + 1);

            CalendarEvent calEv = calendarEventRepository.save(CalendarEvent.builder()
                    .organization(org)
                    .user(ownerInvolved ? ownerUser : organizer)
                    .title(title)
                    .description("Workspace coordination session for " + relProj.getName() + ".")
                    .eventDate(mDate)
                    .startTime(stStr)
                    .endTime(enStr)
                    .startMinutes(hour * 60)
                    .endMinutes((hour + 1) * 60)
                    .dayOfWeek(mDate.getDayOfWeek().getValue() % 7)
                    .project(relProj.getName())
                    .subtitle(relProj.getTeamName())
                    .category("meeting")
                    .colorTheme(themes[m % themes.length])
                    .icon("video")
                    .location("BRICK Meet Room " + ((m % 8) + 1))
                    .organizerName(organizer.getFullName())
                    .organizerRole("Host")
                    .rsvpStatus("Accepted")
                    .build());
            calEventsCount++;

            Meeting meeting = meetingRepository.save(Meeting.builder()
                    .organization(org)
                    .calendarEventId(calEv.getId())
                    .title(title)
                    .description("Structured agenda and action-item review for " + relProj.getName() + ".")
                    .agendaSummary("1. Milestone progress · 2. Blockers · 3. Next steps")
                    .meetingType(m % 4 == 0 ? "ARCHITECTURE_REVIEW" : (m % 4 == 1 ? "SPRINT_SYNC" : "DEPARTMENT_REVIEW"))
                    .organizer(organizer)
                    .startAt(mStart)
                    .endAt(mEnd)
                    .meetingDate(mDate)
                    .startTime(stStr)
                    .endTime(enStr)
                    .timezone("Asia/Kolkata")
                    .location("BRICK Meet Room " + ((m % 8) + 1))
                    .meetingUrl("https://meet.halulo.brick.app/room-" + (100 + m))
                    .status(mStatus)
                    .relatedEntityType("PROJECT")
                    .relatedEntityId(relProj.getId())
                    .relatedEntityTitle(relProj.getName())
                    .decisionSummary(mStatus == MeetingStatus.COMPLETED ? "Approved next sprint milestone deliverables." : null)
                    .build());

            calEv.setMeetingId(meeting.getId());
            calEv.setSourceEntityType("MEETING");
            calEv.setSourceEntityId(meeting.getId());
            calendarEventRepository.save(calEv);
            meetings.add(meeting);

            // Participants (Organizer + 4 members)
            Set<UUID> mPartUsers = new HashSet<>();
            addMeetingParticipant(org, meeting, organizer, organizer, ParticipantRole.ORGANIZER, ParticipantResponseStatus.ACCEPTED, mPartUsers);
            if (ownerInvolved) {
                ParticipantResponseStatus ownerResp = (mStatus == MeetingStatus.COMPLETED)
                        ? (m % 9 == 0 ? ParticipantResponseStatus.TENTATIVE : ParticipantResponseStatus.ACCEPTED)
                        : ParticipantResponseStatus.ACCEPTED;
                addMeetingParticipant(org, meeting, ownerUser, organizer, ParticipantRole.REQUIRED, ownerResp, mPartUsers);
            }
            for (int p = 1; p <= 4; p++) {
                User guest = users.get(1 + ((m * 5 + p) % (users.size() - 1)));
                ParticipantResponseStatus resp = (mStatus == MeetingStatus.COMPLETED)
                        ? (p == 4 && m % 3 == 0 ? ParticipantResponseStatus.REJECTED : ParticipantResponseStatus.ACCEPTED)
                        : (p <= 2 ? ParticipantResponseStatus.ACCEPTED : ParticipantResponseStatus.PENDING);
                addMeetingParticipant(org, meeting, guest, organizer, p <= 3 ? ParticipantRole.REQUIRED : ParticipantRole.OPTIONAL, resp, mPartUsers);
            }

            // 3 Agenda items per meeting (linked to tasks)
            for (int a = 0; a < 3; a++) {
                Task linkedTask = tasks.get((m * 3 + a) % tasks.size());
                meetingAgendaItemRepository.save(MeetingAgendaItem.builder()
                        .organization(org).meeting(meeting)
                        .title("Review: " + linkedTask.getTitle())
                        .description("Check blockers and delivery timeline.")
                        .sortOrder(a + 1)
                        .completed(mStatus == MeetingStatus.COMPLETED)
                        .decisionText(mStatus == MeetingStatus.COMPLETED ? "On track for sprint release." : null)
                        .linkedTask(linkedTask)
                        .owner(organizer)
                        .build());
            }

            meetingCommentRepository.save(MeetingComment.builder()
                    .organization(org).meeting(meeting).author(organizer)
                    .commentType(MeetingCommentType.PUBLIC)
                    .content("Agenda shared ahead of time. Please review linked tasks for " + relProj.getName() + ".")
                    .build());
            meetingActivityRepository.save(MeetingActivity.builder()
                    .organization(org).meeting(meeting).actor(organizer)
                    .activityType("MEETING_CREATED").description(organizer.getFullName() + " scheduled " + title)
                    .build());
        }

        // 12 Extra Calendar focus / deadline / review blocks (Total = 48 calendar events)
        for (int c = 0; c < 12; c++) {
            LocalDate cDate = today.plusDays(c % 7);
            calendarEventRepository.save(CalendarEvent.builder()
                    .organization(org).user(ownerUser)
                    .title(c % 2 == 0 ? "Deep Work: Architecture Focus Block" : "Milestone Deadline Checkpoint #" + (c + 1))
                    .description("Focus block / milestone tracking")
                    .eventDate(cDate)
                    .startTime("14:00").endTime("15:30")
                    .startMinutes(14 * 60).endMinutes(15 * 60 + 30)
                    .dayOfWeek(cDate.getDayOfWeek().getValue() % 7)
                    .project(projects.get(c % 6).getName())
                    .category(c % 2 == 0 ? "focus" : "milestone")
                    .colorTheme(themes[c % themes.length])
                    .icon(c % 2 == 0 ? "clock" : "flag")
                    .rsvpStatus("Accepted")
                    .build());
            calEventsCount++;
        }

        // Commitments & Needs Scheduling
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH);
        for (int c = 0; c < 6; c++) {
            LocalDate d = today.plusDays(c);
            calendarCommitmentRepository.save(CalendarCommitment.builder()
                    .organization(org).dayText(d.format(dayFmt))
                    .title(projects.get(c).getName() + " Review")
                    .subtitle(projects.get(c).getProjectCode() + " · " + projects.get(c).getTeamName())
                    .theme(themes[c % themes.length]).icon("flag").commitmentDate(d).displayOrder(c + 1)
                    .build());
        }
        for (int ns = 1; ns <= 4; ns++) {
            calendarNeedsSchedulingRepository.save(CalendarNeedsScheduling.builder()
                    .organization(org).title("Post-Mortem & Sprint Retro #" + ns)
                    .description("Find a shared 45-minute slot with department leads.")
                    .project(projects.get(ns).getName()).actionLabel("Find a time").isResolved(false)
                    .build());
        }
        entityManager.flush();

        // 8. Seed Weekly Timesheets & 220+ Time Entries (V31 Personal Overview & Trends)
        int timesheetsCount = 0;
        int timeEntriesCount = 0;
        LocalDate thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        // Seed 14 contributors including Owner (#0) across trailing 10 weeks
        for (int uIdx = 0; uIdx < 14; uIdx++) {
            User contributor = users.get(uIdx);
            List<Task> userTasks = tasks.stream()
                    .filter(tk -> tk.getAssignee() != null && tk.getAssignee().getId().equals(contributor.getId()))
                    .toList();

            int weeksToSeed = (uIdx == 0) ? 10 : 5;
            for (int w = 0; w < weeksToSeed; w++) {
                LocalDate wkStart = thisMonday.minusWeeks(w);
                LocalDate wkEnd = wkStart.plusDays(6);
                String status = (w == 0) ? "PENDING" : "APPROVED";

                Timesheet sheet = timesheetRepository.save(Timesheet.builder()
                        .organization(org).user(contributor)
                        .periodStart(wkStart).periodEnd(wkEnd).status(status)
                        .submittedAt(wkEnd.atTime(17, 0).atZone(DEFAULT_ZONE).toInstant())
                        .reviewedAt("APPROVED".equals(status) ? wkEnd.plusDays(1).atTime(10, 0).atZone(DEFAULT_ZONE).toInstant() : null)
                        .reviewedByUser("APPROVED".equals(status) ? ownerUser : null)
                        .notes(status.equals("APPROVED") ? "Verified weekly engineering/operations hours" : "Current week pending manager approval")
                        .build());
                timesheetsCount++;

                int entriesThisWeek = (uIdx == 0) ? 4 : 3;
                int totalMins = 0;
                int billableMins = 0;
                for (int e = 0; e < entriesThisWeek; e++) {
                    LocalDate entryDate = wkStart.plusDays(e);
                    if (entryDate.isAfter(today)) entryDate = today;

                    Task linkedTask = userTasks.isEmpty() ? tasks.get((uIdx + e) % tasks.size())
                            : userTasks.get((w + e) % userTasks.size());
                    Project linkedProj = linkedTask.getProject();
                    Meeting linkedMeeting = (e == 2 && !meetings.isEmpty()) ? meetings.get((w + uIdx) % meetings.size()) : null;

                    String cat = switch (e % 4) {
                        case 0 -> "TASK";
                        case 1 -> "PROJECT";
                        case 2 -> "MEETING";
                        default -> "OTHER";
                    };
                    int mins = 90 + ((w + e + uIdx) % 4) * 30;
                    boolean billable = (e != 3);

                    timeEntryRepository.save(TimeEntry.builder()
                            .organization(org).user(contributor).timesheet(sheet)
                            .project(linkedProj).task("TASK".equals(cat) || "PROJECT".equals(cat) ? linkedTask : null)
                            .meeting("MEETING".equals(cat) ? linkedMeeting : null)
                            .activityCategory(cat).entryDate(entryDate).durationMinutes(mins)
                            .billable(billable).approvalStatus(status)
                            .description(cat + " execution for " + (linkedProj != null ? linkedProj.getName() : "workspace ops"))
                            .build());
                    timeEntriesCount++;
                    totalMins += mins;
                    if (billable) billableMins += mins;
                }
                sheet.setTotalMinutes(totalMins);
                sheet.setBillableMinutes(billableMins);
                timesheetRepository.save(sheet);
            }
        }
        entityManager.flush();

        // 9. Attendance (10 workdays x 24 users = 240 records)
        int attendanceCount = 0;
        for (int uIdx = 1; uIdx <= 24; uIdx++) {
            User attUser = users.get(uIdx);
            for (int dayOff = 0; dayOff < 10; dayOff++) {
                LocalDate aDate = today.minusDays(dayOff);
                AttendanceStatus aStatus = (uIdx % 11 == 0 && dayOff == 0) ? AttendanceStatus.ON_LEAVE
                        : (uIdx % 9 == 0 && dayOff == 2 ? AttendanceStatus.HALF_DAY : AttendanceStatus.PRESENT);
                attendanceRecordRepository.save(AttendanceRecord.builder()
                        .organization(org).employee(attUser).attendanceDate(aDate)
                        .status(aStatus)
                        .build());
                attendanceCount++;
            }
        }

        // 10. Daily Updates (today across owner + 10 dept heads, plus yesterday standups)
        for (int i = 0; i < 12; i++) {
            User duUser = (i == 0 || i == 11) ? ownerUser : users.get(deptHeadEmpIndices[i - 1]);
            LocalDate duDate = (i == 11) ? today.minusDays(1) : today;
            int deptIdx = (i == 0 || i == 11) ? 0 : (i - 1);
            dailyUpdateRepository.save(DailyUpdate.builder()
                    .organization(org).user(duUser).updateDate(duDate)
                    .workCompleted("Progressed sprint deliverables for " + departments.get(deptIdx).getName() + ".")
                    .workPlanned("Coordinate milestone reviews and unblock QA verification.")
                    .blockers(i == 2 ? "Waiting on external staging certificate provisioning" : null)
                    .status(DailyUpdateStatus.SUBMITTED)
                    .moodTag(i == 2 ? DailyUpdateMood.NEEDS_REVIEW : DailyUpdateMood.ON_TRACK)
                    .build());
        }

        int inboxActionCount = 0;
        for (int a = 0; a < 10; a++) {
            Task targetTask = tasks.get(a);
            Project targetProj = targetTask.getProject();
            User reqUser = users.get(1 + (a % 15));
            String actionStatus = (a < 6) ? "PENDING" : (a < 9 ? "APPROVED" : "REJECTED");

            InboxAction action = inboxActionRepository.save(InboxAction.builder()
                    .organization(org)
                    .actionType(a % 2 == 0 ? "REVIEW" : "APPROVAL")
                    .status(actionStatus)
                    .title((a % 2 == 0 ? "Review task deliverable: " : "Approve rollout milestone: ") + targetTask.getTitle())
                    .description("Submitted by " + reqUser.getFullName() + " for " + (targetProj != null ? targetProj.getName() : "workspace") + ".")
                    .assignedToUser(ownerUser)
                    .requestedByUser(reqUser)
                    .relatedEntityType("TASK")
                    .relatedEntityId(targetTask.getId())
                    .dueAt(now.plus(2L + a, ChronoUnit.DAYS))
                    .completedAt("PENDING".equals(actionStatus) ? null : now.minus(a, ChronoUnit.DAYS))
                    .completedByUser("PENDING".equals(actionStatus) ? null : ownerUser)
                    .decisionComment("APPROVED".equals(actionStatus) ? "Looks solid, approved." : ("REJECTED".equals(actionStatus) ? "Needs edge-case test coverage." : null))
                    .build());
            inboxActionCount++;

            inboxItemRepository.save(InboxItem.builder()
                    .organization(org).user(ownerUser)
                    .notificationType("APPROVAL_REQUEST")
                    .structuredCategory("APPROVALS")
                    .inboxSection("PENDING".equals(actionStatus) ? "NEEDS_ACTION" : "UPDATES")
                    .section("PENDING".equals(actionStatus) ? "ATTENTION_QUEUE" : "REGISTER_TODAY")
                    .category("PENDING".equals(actionStatus) ? "NEEDS_ACTION" : "UPDATES")
                    .filterType("ALL").itemType("REVIEW")
                    .title(action.getTitle()).subtitle(targetProj != null ? targetProj.getName() : "Tasks")
                    .description(action.getDescription())
                    .project(targetProj).projectTitle(targetProj != null ? targetProj.getName() : null)
                    .requesterName(reqUser.getFullName())
                    .requesterInitials(employees.get(1 + (a % 15)).getInitials())
                    .actorUser(reqUser).entityType("TASK").entityId(targetTask.getId())
                    .inboxAction(action)
                    .actionLabel("Review").actionUrl("/pages/tasks/tasks.html")
                    .isRead(!"PENDING".equals(actionStatus)).sortOrder(a + 1)
                    .build());

            notificationRepository.save(Notification.builder()
                    .organization(org).recipient(ownerUser)
                    .section("REGISTER_TODAY").category("UPDATES").filterType("ALL").itemType("PROJECT_UPDATE")
                    .title(targetProj != null ? targetProj.getName() + " status check-in" : "Task update")
                    .subtitle(departments.get(a % 10).getName())
                    .description("Updated progress tracking and milestone deliverables.")
                    .projectId(targetProj != null ? targetProj.getId() : null)
                    .projectTitle(targetProj != null ? targetProj.getName() : null)
                    .requesterName(reqUser.getFullName())
                    .requesterInitials(employees.get(1 + (a % 15)).getInitials())
                    .actionLabel("Open").actionUrl("/pages/projects/projects.html")
                    .isRead(a > 3).sortOrder(a + 1)
                    .build());
        }

        // Deadline reminders for next few due tasks
        for (int r = 0; r < 6; r++) {
            Task dueTask = tasks.get(r);
            if (dueTask.getDueDate() != null) {
                deadlineReminderRepository.save(DeadlineReminder.builder()
                        .organization(org).entityType("TASK").entityId(dueTask.getId())
                        .recipientUser(ownerUser).reminderType("DUE_SOON")
                        .dueDateSnapshot(dueTask.getDueDate())
                        .scheduledAt(now.plus(4L + r, ChronoUnit.HOURS))
                        .status("PENDING")
                        .build());
            }
        }

        // Personal Conversations & Messages (6 threads with Owner & department heads)
        int convCount = 0;
        for (int c = 0; c < 6; c++) {
            Employee partnerEmp = employees.get(deptHeadEmpIndices[c]);
            User partnerUser = users.get(deptHeadEmpIndices[c]);
            Project relProj = projects.get(c);
            Instant msgTs = now.minus(1L + c * 3L, ChronoUnit.HOURS);

            PersonalConversation conv = personalConversationRepository.save(PersonalConversation.builder()
                    .organization(org).createdByUser(partnerUser)
                    .subject(relProj.getName() + " Sync")
                    .conversationType("DIRECT")
                    .relatedEntityType("PROJECT").relatedEntityId(relProj.getId()).relatedEntityTitle(relProj.getName())
                    .lastMessagePreview("Staging validation looks green — ready for tomorrow's checkpoint.")
                    .lastSenderUser(partnerUser)
                    .lastActivityAt(msgTs)
                    .build());
            personalConversationMemberRepository.save(PersonalConversationMember.builder()
                    .organization(org).conversation(conv).user(ownerUser).unreadMarked(c < 2).joinedAt(msgTs.minus(2, ChronoUnit.DAYS))
                    .build());
            personalConversationMemberRepository.save(PersonalConversationMember.builder()
                    .organization(org).conversation(conv).user(partnerUser).lastReadAt(msgTs).joinedAt(msgTs.minus(2, ChronoUnit.DAYS))
                    .build());
            personalMessageRepository.save(PersonalMessage.builder()
                    .organization(org).conversation(conv).senderUser(ownerUser)
                    .subject(conv.getSubject())
                    .messageBody("Hi " + partnerEmp.getFirstName() + ", how are deliverables trending for " + relProj.getName() + "?")
                    .createdAt(msgTs.minus(45, ChronoUnit.MINUTES))
                    .build());
            personalMessageRepository.save(PersonalMessage.builder()
                    .organization(org).conversation(conv).senderUser(partnerUser)
                    .subject(conv.getSubject())
                    .messageBody("Staging validation looks green — ready for tomorrow's checkpoint.")
                    .createdAt(msgTs)
                    .build());
            convCount++;
        }

        // Workspace Activity & Audit Logs
        for (int i = 0; i < departments.size(); i++) {
            Department dept = departments.get(i);
            activityEventRepository.save(ActivityEvent.builder()
                    .organization(org).actor(ownerUser)
                    .eventType(ActivityEventType.DEPARTMENT_CREATED)
                    .entityType("DEPARTMENT").entityId(dept.getId())
                    .title("Provisioned department " + dept.getName())
                    .description(dept.getDescription())
                    .badgeType("ORG").dotColor("lime").categoryKey("Organization")
                    .build());
        }
        for (int i = 0; i < projects.size(); i++) {
            Project proj = projects.get(i);
            activityEventRepository.save(ActivityEvent.builder()
                    .organization(org).actor(proj.getOwner()).project(proj)
                    .eventType(ActivityEventType.PROJECT_CREATED)
                    .entityType("PROJECT").entityId(proj.getId())
                    .title("Launched " + proj.getName())
                    .description("Assigned team " + proj.getTeamName())
                    .badgeType("PROJECT").dotColor("blue").categoryKey("Projects")
                    .build());
        }
        auditLogRepository.save(AuditLog.builder()
                .organization(org).actorUser(ownerUser).actorEmail(ownerUser.getEmail())
                .actorRole("OWNER").action("WORKSPACE_SEEDED").entityType("ORGANIZATION").entityId(org.getId())
                .reason("Seeded 10 departments, 22 teams, 50 employees, 24 projects, 150 tasks, 36 meetings, time tracking, and workspace activity.")
                .build());

        return SeedResult.builder()
                .organizationId(org.getId())
                .organizationName(org.getName())
                .ownerEmail(ownerUser.getEmail())
                .departmentsCreated(departments.size())
                .teamsCreated(teams.size())
                .employeesCreated(employees.size())
                .usersCreated(users.size())
                .projectsCreated(projects.size())
                .milestonesCreated(milestoneCount)
                .tasksCreated(tasks.size())
                .meetingsCreated(meetings.size())
                .calendarEventsCreated(calEventsCount)
                .timeEntriesCreated(timeEntriesCount)
                .timesheetsCreated(timesheetsCount)
                .attendanceRecordsCreated(attendanceCount)
                .inboxActionsCreated(inboxActionCount)
                .conversationsCreated(convCount)
                .defaultPassword(DEFAULT_SEED_PASSWORD)
                .build();
    }

    private Organization resolveTargetOrganization() {
        List<Organization> all = organizationRepository.findAll();
        return all.stream()
                .filter(o -> "halulo".equalsIgnoreCase(o.getName()))
                .findFirst()
                .orElseGet(() -> all.stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No organization found in database to seed.")));
    }

    private OrganizationMembership resolveOwnerMembership(UUID orgId) {
        List<OrganizationMembership> active =
                membershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE);
        return active.stream()
                .filter(m -> m.getRole() == MembershipRole.OWNER)
                .findFirst()
                .orElseGet(() -> active.stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No owner or member account exists in target organization.")));
    }

    private Employee ensureOwnerEmployee(Organization org, User ownerUser) {
        return employeeRepository.findByOrganizationIdAndUserId(org.getId(), ownerUser.getId())
                .orElseGet(() -> {
                    String[] parts = ownerUser.getFullName().split("\\s+");
                    String first = parts.length > 0 ? parts[0] : "Workspace";
                    String last = parts.length > 1 ? parts[parts.length - 1] : "Owner";
                    return employeeRepository.save(Employee.builder()
                            .organization(org)
                            .user(ownerUser)
                            .employeeIdNumber("EMP-001")
                            .firstName(first)
                            .lastName(last)
                            .fullName(ownerUser.getFullName())
                            .initials((first.substring(0, 1) + last.substring(0, 1)).toUpperCase(Locale.ROOT))
                            .email(ownerUser.getEmail())
                            .jobTitle("Organization Owner")
                            .companyName(org.getName())
                            .roleTitle("Owner")
                            .status("ACTIVE")
                            .sortOrder(1)
                            .build());
                });
    }

    private void ensureOwnerProfileAndPrefs(User ownerUser, Organization org, Department dept) {
        if (userProfileRepository.findByUserId(ownerUser.getId()).isEmpty()) {
            userProfileRepository.save(UserProfile.builder()
                    .user(ownerUser)
                    .displayName(ownerUser.getFullName())
                    .jobTitle("Organization Owner")
                    .bio("Workspace owner & product engineering sponsor at " + org.getName() + " (" + dept.getName() + ").")
                    .build());
        }
        if (userPreferenceRepository.findByUserId(ownerUser.getId()).isEmpty()) {
            userPreferenceRepository.save(UserPreference.builder()
                    .user(ownerUser)
                    .timezone("Asia/Kolkata")
                    .language("English")
                    .theme("light")
                    .build());
        }
    }

    private void addProjectMember(Organization org, Project proj, User user, String role, Set<UUID> seen) {
        if (user == null || !seen.add(user.getId())) return;
        projectMemberRepository.save(ProjectMember.builder()
                .organization(org).project(proj).user(user).role(role)
                .build());
    }

    private void addMeetingParticipant(Organization org, Meeting meeting, User user, User inviter,
                                       ParticipantRole role, ParticipantResponseStatus status, Set<UUID> seen) {
        if (user == null || !seen.add(user.getId())) return;
        meetingParticipantRepository.save(MeetingParticipant.builder()
                .organization(org).meeting(meeting).user(user).invitedBy(inviter)
                .participantRole(role).responseStatus(status)
                .respondedAt(status == ParticipantResponseStatus.PENDING ? null : Instant.now().minus(1, ChronoUnit.DAYS))
                .build());
    }

    private static String buildTaskTitle(int t, String projectName) {
        String verb = switch (t % 6) {
            case 0 -> "Implement";
            case 1 -> "Verify";
            case 2 -> "Review";
            case 3 -> "Optimize";
            case 4 -> "Document";
            default -> "Finalize";
        };
        return verb + " workstream item #" + String.format("%03d", t) + " (" + projectName + ")";
    }

    private void cleanupOrganizationOperationalData(UUID orgId, UUID ownerUserId, UUID ownerEmpId) {
        entityManager.flush();

        // Break nullable circular references before topological deletes
        jdbcTemplate.update("UPDATE inbox_actions SET inbox_item_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE inbox_items SET inbox_action_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE meetings SET calendar_event_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE calendar_events SET meeting_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE calendar_commitments SET target_event_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update(
                "UPDATE departments SET parent_department_id = NULL, head_employee_id = NULL, " +
                "assistant_department_head_id = NULL, reporting_manager_id = NULL, department_head_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE employees SET department_id = NULL, reporting_manager_id = NULL WHERE organization_id = ?", orgId);

        jdbcTemplate.update(
                "DELETE FROM meeting_comment_recipients WHERE comment_id IN (SELECT id FROM meeting_comments WHERE organization_id = ?)",
                orgId);

        String[] orgScopedDeletes = {
                "project_activity_comments",
                "project_activity_reads",
                "project_activity_mentions",
                "user_project_activity_cursors",
                "profile_share_history",
                "profile_share_links",
                "profile_share_cards",
                "profile_share_documents",
                "profile_share_preferences",
                "role_change_history",
                "user_role_assignments",
                "org_roles",
                "user_login_events",
                "user_login_failures",
                "personal_message_attachments",
                "personal_message_requests",
                "personal_messages",
                "personal_conversation_members",
                "personal_conversations",
                "deadline_reminders",
                "inbox_items",
                "inbox_actions",
                "notifications",
                "meeting_reschedule_requests",
                "meeting_invitation_history",
                "meeting_reminders",
                "meeting_mentions",
                "meeting_comments",
                "meeting_attachments",
                "meeting_agenda_items",
                "meeting_activity",
                "meeting_participants",
                "time_entries",
                "timesheets",
                "task_status_history",
                "task_assignments",
                "task_linked_documents",
                "task_subtasks",
                "calendar_commitments",
                "calendar_needs_scheduling",
                "calendar_events",
                "meetings",
                "activity_events",
                "audit_logs",
                "daily_updates",
                "attendance_records",
                "tasks",
                "project_milestones",
                "project_specifications",
                "project_decisions",
                "project_document_collaborators",
                "project_documents",
                "project_members",
                "project_team_assignments",
                "user_pinned_projects",
                "projects",
                "employee_shared_documents",
                "employee_collaborations",
                "employee_responsibilities",
                "reporting_relationships",
                "employee_transfers",
                "team_transfers",
                "invitations",
                "team_activity",
                "team_permissions",
                "team_lead_assignments",
                "team_members",
                "department_activity",
                "department_head_assignments",
                "department_members",
                "teams"
        };
        for (String table : orgScopedDeletes) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE organization_id = ?", orgId);
        }

        jdbcTemplate.update("DELETE FROM employees WHERE organization_id = ? AND id <> ?", orgId, ownerEmpId);
        jdbcTemplate.update("DELETE FROM departments WHERE organization_id = ?", orgId);
        jdbcTemplate.update("DELETE FROM organization_memberships WHERE organization_id = ? AND user_id <> ?", orgId, ownerUserId);

        // Clean seeded users safely (strictly @halulo.brick.app or @brick.app excl. owner)
        jdbcTemplate.update(
                "DELETE FROM user_skills WHERE user_id <> ? AND user_id IN (SELECT id FROM users WHERE email LIKE '%@halulo.brick.app')",
                ownerUserId);
        jdbcTemplate.update(
                "DELETE FROM user_languages WHERE user_id <> ? AND user_id IN (SELECT id FROM users WHERE email LIKE '%@halulo.brick.app')",
                ownerUserId);
        jdbcTemplate.update(
                "DELETE FROM user_preferences WHERE user_id <> ? AND user_id IN (SELECT id FROM users WHERE email LIKE '%@halulo.brick.app')",
                ownerUserId);
        jdbcTemplate.update(
                "DELETE FROM user_profiles WHERE user_id <> ? AND user_id IN (SELECT id FROM users WHERE email LIKE '%@halulo.brick.app')",
                ownerUserId);
        jdbcTemplate.update("DELETE FROM users WHERE id <> ? AND email LIKE '%@halulo.brick.app'", ownerUserId);

        entityManager.flush();
        entityManager.clear();
    }

    @Value
    @Builder
    public static class SeedResult {
        UUID organizationId;
        String organizationName;
        String ownerEmail;
        int departmentsCreated;
        int teamsCreated;
        int employeesCreated;
        int usersCreated;
        int projectsCreated;
        int milestonesCreated;
        int tasksCreated;
        int meetingsCreated;
        int calendarEventsCreated;
        int timeEntriesCreated;
        int timesheetsCreated;
        int attendanceRecordsCreated;
        int inboxActionsCreated;
        int conversationsCreated;
        String defaultPassword;
    }
}
