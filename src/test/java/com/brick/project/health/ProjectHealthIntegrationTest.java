package com.brick.project.health;

import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.health.repository.ProjectHealthHistoryRepository;
import com.brick.project.health.repository.ProjectHealthSnapshotRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class ProjectHealthIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ProjectHealthSnapshotRepository snapshotRepository;
    @Autowired private ProjectHealthHistoryRepository historyRepository;
    @Autowired private ProjectHealthScheduler scheduler;

    private MockMvc mockMvc;
    private Organization org;
    private User ownerUser;
    private User otherTeamUser;
    private Project project;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Health Test Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .fullName("Owner User")
                .email("owner-" + suffix + "@test.app")
                .passwordHash(passwordEncoder.encode("Test@1234"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID()).organization(org).user(ownerUser).role(MembershipRole.OWNER).build());

        otherTeamUser = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .fullName("Other User")
                .email("other-" + suffix + "@test.app")
                .passwordHash(passwordEncoder.encode("Test@1234"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID()).organization(org).user(otherTeamUser).role(MembershipRole.MEMBER).build());

        Department dept = departmentRepository.save(Department.builder()
                .id(UUID.randomUUID()).organization(org).name("Dept " + suffix).departmentCode("D-" + suffix)
                .description("Test dept").category("Technical")
                .status("ACTIVE").visibility("ORGANIZATION_WIDE").build());

        Employee ownerEmp = employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID()).organization(org).user(ownerUser).employeeIdNumber("E-" + suffix)
                .firstName("Owner").lastName("User").fullName("Owner User").initials("OU").email(ownerUser.getEmail())
                .jobTitle("Team Lead").roleTitle("Team Lead")
                .department(dept).departmentName(dept.getName()).status("ACTIVE")
                .build());

        Team teamA = teamRepository.save(Team.builder()
                .id(UUID.randomUUID()).organization(org).department(dept).name("Team A " + suffix).code("TA-" + suffix)
                .description("Test team").category("Technical")
                .teamLead(ownerEmp).status("ACTIVE").visibility("RESTRICTED").build());

        project = projectRepository.save(Project.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .name("Health Integration Project")
                .status(ProjectStatus.ACTIVE)
                .teamId(teamA.getId())
                .teamName(teamA.getName())
                .owner(ownerUser)
                .createdBy(ownerUser)
                .startDate(LocalDate.now().minusDays(5))
                .dueDate(LocalDate.now().plusDays(15))
                .visibilityScope("TEAM_RESTRICTED")
                .build());

        taskRepository.save(Task.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .title("Initial Task")
                .status(TaskStatus.IN_PROGRESS)
                .priority(TaskPriority.MEDIUM)
                .dueDate(LocalDate.now().plusDays(5))
                .creator(ownerUser)
                .assignee(ownerUser)
                .build());
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Test@1234\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    void test20_21_unauthorizedAndCrossTeamAccessDenied() throws Exception {
        // 20. Unauthenticated user
        mockMvc.perform(get("/api/projects/" + project.getId() + "/health"))
                .andExpect(status().isUnauthorized());

        // 21. User from another team / no access
        MockHttpSession otherSession = login(otherTeamUser.getEmail());
        mockMvc.perform(get("/api/projects/" + project.getId() + "/health").session(otherSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/projects/" + project.getId() + "/health/recalculate")
                        .with(csrf()).session(otherSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void test19_22_23_healthApisSnapshotsHistoryAndScheduledRecalc() throws Exception {
        MockHttpSession ownerSession = login(ownerUser.getEmail());

        // GET health -> persists snapshot & history
        mockMvc.perform(get("/api/projects/" + project.getId() + "/health").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthScore", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.factors", hasSize(6)));

        assertFalse(snapshotRepository.findTop30ByProjectIdOrderByCalculatedAtDesc(project.getId()).isEmpty());
        assertFalse(historyRepository.findTop50ByProjectIdOrderByCalculatedAtDesc(project.getId()).isEmpty());

        // Add overdue urgent task & run scheduled recalculation (test 22)
        taskRepository.save(Task.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .title("Overdue Urgent Task")
                .status(TaskStatus.TODO)
                .priority(TaskPriority.URGENT)
                .dueDate(LocalDate.now().minusDays(2))
                .creator(ownerUser)
                .assignee(ownerUser)
                .build());

        scheduler.recalculateActiveProjects("Scheduled overdue check");

        mockMvc.perform(get("/api/projects/" + project.getId() + "/health").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdueTasksCount", is(1)))
                .andExpect(jsonPath("$.healthStatus", anyOf(is("AT_RISK"), is("CRITICAL"))));

        mockMvc.perform(get("/api/projects/" + project.getId() + "/health/history").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));

        mockMvc.perform(get("/api/projects/" + project.getId() + "/health/risks").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].riskType", notNullValue()));

        mockMvc.perform(get("/api/projects/" + project.getId() + "/health/factors").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));

        // Manual recalculate + rate-limit check
        mockMvc.perform(post("/api/projects/" + project.getId() + "/health/recalculate")
                        .with(csrf()).session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Manual verify\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/projects/" + project.getId() + "/health/recalculate")
                        .with(csrf()).session(ownerSession))
                .andExpect(status().isTooManyRequests());
    }
}
