package com.brick.project;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class ProjectIntegrationTest {

        @Autowired
        private WebApplicationContext context;

        private MockMvc mockMvc;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private OrganizationRepository organizationRepository;

        @Autowired
        private OrganizationMembershipRepository membershipRepository;

        @Autowired
        private ProjectRepository projectRepository;

        @Autowired
        private ActivityEventRepository activityEventRepository;

        @Autowired
        private DepartmentRepository departmentRepository;

        @Autowired
        private EmployeeRepository employeeRepository;

        @Autowired
        private TeamRepository teamRepository;

        @Autowired
        private TeamMemberRepository teamMemberRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private Organization orgAlpha;
        private Organization orgBeta;
        private User userAlpha;
        private User userBeta;
        private Department deptAlpha;
        private Team teamAlpha;
        private MockHttpSession sessionAlpha;
        private MockHttpSession sessionBeta;

        @BeforeEach
        public void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .build();
                jdbcTemplate.execute("DELETE FROM inbox_action_history");
                jdbcTemplate.execute("DELETE FROM meeting_reschedule_requests");
                jdbcTemplate.execute("DELETE FROM meeting_reminders");
                jdbcTemplate.execute("DELETE FROM meeting_agenda_items");
                jdbcTemplate.execute("DELETE FROM meeting_attachments");
                jdbcTemplate.execute("DELETE FROM meeting_activity");
                jdbcTemplate.execute("DELETE FROM meeting_invitation_history");
                jdbcTemplate.execute("DELETE FROM meeting_comment_recipients");
                jdbcTemplate.execute("DELETE FROM meeting_comments");
                jdbcTemplate.execute("DELETE FROM meeting_mentions");
                jdbcTemplate.execute("DELETE FROM meeting_participants");
                jdbcTemplate.execute("DELETE FROM meetings");
                jdbcTemplate.execute("DELETE FROM inbox_items");
                jdbcTemplate.execute("DELETE FROM inbox_actions");
                jdbcTemplate.execute("DELETE FROM inbox_mutes");
                jdbcTemplate.execute("DELETE FROM inbox_follows");
                jdbcTemplate.execute("DELETE FROM inbox_preferences");
                jdbcTemplate.execute("DELETE FROM deadline_reminders");
                jdbcTemplate.execute("DELETE FROM user_pinned_projects");
                jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
                jdbcTemplate.execute("DELETE FROM workspace_security_policies");
                jdbcTemplate.execute("DELETE FROM workspace_integrations");
                jdbcTemplate.execute("DELETE FROM workspace_settings");
                jdbcTemplate.execute("DELETE FROM employee_shared_documents");
                jdbcTemplate.execute("DELETE FROM employee_collaborations");
                jdbcTemplate.execute("DELETE FROM employee_responsibilities");
                jdbcTemplate.execute("DELETE FROM workspace_roles");
                jdbcTemplate.execute("DELETE FROM task_linked_documents");
                jdbcTemplate.execute("DELETE FROM project_document_collaborators");
                jdbcTemplate.execute("DELETE FROM project_documents");
                jdbcTemplate.execute("DELETE FROM project_decisions");
                jdbcTemplate.execute("DELETE FROM project_specifications");
                jdbcTemplate.execute("DELETE FROM project_members");
                jdbcTemplate.execute("DELETE FROM task_subtasks");
                jdbcTemplate.execute("DELETE FROM activity_events");
                jdbcTemplate.execute("DELETE FROM tasks");
                jdbcTemplate.execute("DELETE FROM project_milestones");
                jdbcTemplate.execute("DELETE FROM attendance_records");
                jdbcTemplate.execute("DELETE FROM calendar_commitments");
                jdbcTemplate.execute("DELETE FROM calendar_needs_scheduling");
                jdbcTemplate.execute("DELETE FROM calendar_sources");
                jdbcTemplate.execute("DELETE FROM calendar_team_availability");
                jdbcTemplate.execute("DELETE FROM calendar_events");
                jdbcTemplate.execute("DELETE FROM project_team_assignments");
                jdbcTemplate.execute("DELETE FROM projects");
                jdbcTemplate.execute("DELETE FROM team_activity");
                jdbcTemplate.execute("DELETE FROM department_activity");
                jdbcTemplate.execute("DELETE FROM team_permissions");
                jdbcTemplate.execute("DELETE FROM team_lead_assignments");
                jdbcTemplate.execute("DELETE FROM team_members");
                jdbcTemplate.execute("DELETE FROM department_head_assignments");
                jdbcTemplate.execute("DELETE FROM department_members");
                jdbcTemplate.execute("DELETE FROM audit_logs");
                jdbcTemplate.execute(
                                "UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
                jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
                jdbcTemplate.execute("DELETE FROM employee_transfers");
                jdbcTemplate.execute("DELETE FROM team_transfers");
                jdbcTemplate.execute("DELETE FROM teams");
                jdbcTemplate.execute("DELETE FROM employees");
                jdbcTemplate.execute("DELETE FROM departments");
                jdbcTemplate.execute("DELETE FROM organization_memberships");
                jdbcTemplate.execute("DELETE FROM daily_updates");
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                String sA = UUID.randomUUID().toString().substring(0, 8);
                String sB = UUID.randomUUID().toString().substring(0, 8);

                orgAlpha = organizationRepository.save(Organization.builder()
                                .name("Project Org Alpha " + sA)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .email("proj_alpha_" + sA + "@brick.org")
                                .fullName("Alex Lead")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                deptAlpha = departmentRepository.save(Department.builder()
                                .organization(orgAlpha)
                                .name("Engineering")
                                .departmentCode("ENG")
                                .departmentHead(userAlpha)
                                .status("ACTIVE")
                                .build());

                Employee empAlpha = employeeRepository.save(Employee.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .employeeIdNumber("EMP-A1")
                                .initials("AL")
                                .fullName("Alex Lead")
                                .email(userAlpha.getEmail())
                                .jobTitle("Engineering Lead")
                                .department(deptAlpha)
                                .departmentName("Engineering")
                                .status("ACTIVE")
                                .build());

                teamAlpha = teamRepository.save(Team.builder()
                                .organization(orgAlpha)
                                .department(deptAlpha)
                                .code("CORE-ENG")
                                .name("Core Engineering")
                                .description("Core engineering delivery team")
                                .teamLead(empAlpha)
                                .status("ACTIVE")
                                .build());

                teamMemberRepository.save(TeamMember.builder()
                                .organization(orgAlpha)
                                .team(teamAlpha)
                                .employee(empAlpha)
                                .memberRole("Team Lead")
                                .status("ACTIVE")
                                .build());

                orgBeta = organizationRepository.save(Organization.builder()
                                .name("Project Org Beta " + sB)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userBeta = userRepository.save(User.builder()
                                .email("proj_beta_" + sB + "@brick.org")
                                .fullName("Bethany Lead")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgBeta)
                                .user(userBeta)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                MvcResult loginResultA = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                userAlpha.getEmail(), orgAlpha.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionAlpha = (MockHttpSession) loginResultA.getRequest().getSession(false);

                MvcResult loginResultB = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                userBeta.getEmail(), orgBeta.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionBeta = (MockHttpSession) loginResultB.getRequest().getSession(false);
        }

        @Test
        @DisplayName("GET /api/projects/options returns organization members as owners without cross-tenant leakage")
        void testGetProjectOptions() throws Exception {
                mockMvc.perform(get("/api/projects/options").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.owners", hasSize(1)))
                                .andExpect(jsonPath("$.owners[0].name", is("Alex Lead")))
                                .andExpect(jsonPath("$.owners[0].initials", is("AL")))
                                .andExpect(jsonPath("$.statuses", hasItem("ACTIVE")))
                                .andExpect(jsonPath("$.priorities", hasItem("HIGH")))
                                .andExpect(jsonPath("$.healthOptions", hasItem("ON_TRACK")))
                                .andExpect(jsonPath("$.projectTypes", hasItem("Engineering")));

                mockMvc.perform(get("/api/projects/options").session(sessionBeta))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.owners", hasSize(1)))
                                .andExpect(jsonPath("$.owners[0].name", is("Bethany Lead")))
                                .andExpect(jsonPath("$.owners[0].initials", is("BL")));
        }

        @Test
        @DisplayName("POST /api/projects creates project in DB, returns 201 Created, and logs PROJECT_CREATED activity")
        void testCreateProjectSuccess() throws Exception {
                String payload = String.format("""
                                {
                                    "name": "Design System 2.0",
                                    "description": "Unified Neo-Editorial token standard and components",
                                    "departmentId": "%s",
                                    "teamId": "%s",
                                    "ownerId": "%s",
                                    "projectType": "Design & UX",
                                    "status": "ACTIVE",
                                    "priority": "HIGH",
                                    "health": "ON_TRACK",
                                    "startDate": "2026-11-10",
                                    "dueDate": "2026-12-15"
                                }
                                """, deptAlpha.getId(), teamAlpha.getId(), userAlpha.getId());

                mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name", is("Design System 2.0")))
                                .andExpect(jsonPath("$.status", is("ACTIVE")))
                                .andExpect(jsonPath("$.health", is("ON_TRACK")))
                                .andExpect(jsonPath("$.priority", containsString("High")))
                                .andExpect(jsonPath("$.team", is("Core Engineering")));

                List<Project> projects = projectRepository.findAll();
                assertThat(projects).hasSize(1);
                Project saved = projects.get(0);
                assertThat(saved.getName()).isEqualTo("Design System 2.0");
                assertThat(saved.getOrganization().getId()).isEqualTo(orgAlpha.getId());
                assertThat(saved.getOwner().getId()).isEqualTo(userAlpha.getId());
                assertThat(saved.getProjectType()).isEqualTo("Design & UX");
                assertThat(saved.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 10));
                assertThat(saved.getDueDate()).isEqualTo(LocalDate.of(2026, 12, 15));

                List<ActivityEvent> events = activityEventRepository.findAll();
                assertThat(events).hasSize(1);
                ActivityEvent event = events.get(0);
                assertThat(event.getEventType()).isEqualTo(ActivityEventType.PROJECT_CREATED);
                assertThat(event.getTargetTitle()).isEqualTo("Design System 2.0");
                assertThat(event.getOrganization().getId()).isEqualTo(orgAlpha.getId());
                assertThat(event.getActor().getId()).isEqualTo(userAlpha.getId());
        }

        @Test
        @DisplayName("POST /api/projects fails with 400 Bad Request if project name is missing")
        void testCreateProjectValidationFails() throws Exception {
                String payload = """
                                {
                                    "name": "   ",
                                    "description": "No name project"
                                }
                                """;

                mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Projects are strictly tenant-isolated in dashboard view")
        void testProjectTenantIsolation() throws Exception {
                projectRepository.save(Project.builder()
                                .name("Alpha Secret Project")
                                .organization(orgAlpha)
                                .owner(userAlpha)
                                .status(ProjectStatus.ACTIVE)
                                .health("ON_TRACK")
                                .priority("HIGH")
                                .build());

                projectRepository.save(Project.builder()
                                .name("Beta Secret Project")
                                .organization(orgBeta)
                                .owner(userBeta)
                                .status(ProjectStatus.ACTIVE)
                                .health("ON_TRACK")
                                .priority("MEDIUM")
                                .build());

                mockMvc.perform(get("/api/projects/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalProjects", is(1)))
                                .andExpect(jsonPath("$.projects[0].name", is("Alpha Secret Project")));

                mockMvc.perform(get("/api/projects/data").session(sessionBeta))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalProjects", is(1)))
                                .andExpect(jsonPath("$.projects[0].name", is("Beta Secret Project")));
        }

        @Test
        @DisplayName("POST /api/projects allows creating a project without assigning a team")
        void testCreateProjectAllowedWithoutTeam() throws Exception {
                String payload = """
                                {
                                    "name": "Unassigned Infrastructure Project",
                                    "description": "Needs a team assigned",
                                    "projectType": "Engineering",
                                    "status": "PLANNING"
                                }
                                """;

                mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name", is("Unassigned Infrastructure Project")));
        }

        @Test
        @DisplayName("Should retrieve only unassigned projects for active organization")
        void testGetUnassignedProjects() throws Exception {
                // Create 1 unassigned in Alpha
                projectRepository.save(Project.builder()
                                .name("Alpha Unassigned")
                                .organization(orgAlpha)
                                .owner(null)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                // Create 1 assigned in Alpha
                projectRepository.save(Project.builder()
                                .name("Alpha Assigned")
                                .organization(orgAlpha)
                                .owner(userAlpha)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                // Create 1 unassigned in Beta (cross-tenant)
                projectRepository.save(Project.builder()
                                .name("Beta Unassigned")
                                .organization(orgBeta)
                                .owner(null)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                mockMvc.perform(get("/api/projects/unassigned").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(1)))
                                .andExpect(jsonPath("$[0].name", is("Alpha Unassigned")))
                                .andExpect(jsonPath("$[0].team", is("Unassigned")));
        }

        @Test
        @DisplayName("Should successfully assign project lead to unassigned project")
        void testAssignProjectLead() throws Exception {
                Project p = projectRepository.save(Project.builder()
                                .name("Unassigned Migration")
                                .organization(orgAlpha)
                                .owner(null)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                String assignPayload = String.format("{\"ownerId\":\"%s\"}", userAlpha.getId());

                mockMvc.perform(patch("/api/projects/" + p.getId() + "/assign")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(assignPayload))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.team", is("Alex Lead")))
                                .andExpect(jsonPath("$.avatars[0]", is("AL")));

                Project reloaded = projectRepository.findById(p.getId()).orElseThrow();
                assertThat(reloaded.getOwner()).isNotNull();
                assertThat(reloaded.getOwner().getId()).isEqualTo(userAlpha.getId());

                // Check ActivityEvent recorded
                List<ActivityEvent> events = activityEventRepository.findAll();
                assertThat(events).anyMatch(e -> (e.getEventType() == ActivityEventType.PROJECT_LEAD_CHANGED
                                || e.getEventType() == ActivityEventType.PROJECT_UPDATED)
                                && e.getTargetTitle().equals("Unassigned Migration"));
        }

        @Test
        @DisplayName("Assign lead fails when user is not a member of the project organization")
        void testAssignProjectLeadCrossTenantFails() throws Exception {
                Project p = projectRepository.save(Project.builder()
                                .name("Alpha Project")
                                .organization(orgAlpha)
                                .owner(null)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                // userBeta is in orgBeta, NOT in orgAlpha
                String assignPayload = String.format("{\"ownerId\":\"%s\"}", userBeta.getId());

                mockMvc.perform(patch("/api/projects/" + p.getId() + "/assign")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(assignPayload))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message", containsString(
                                                "Selected user is not an active member of this organization")));
        }

        @Test
        @DisplayName("Should successfully create a new project via POST /api/projects")
        void testCreateProjectSimpleSuccess() throws Exception {
                String payload = """
                                {
                                    "name": "Mobile Redesign",
                                    "description": "Revamp mobile apps",
                                    "departmentId": "%s",
                                    "teamId": "%s",
                                    "status": "ACTIVE",
                                    "priority": "HIGH",
                                    "projectType": "Design"
                                }
                                """.formatted(deptAlpha.getId(), teamAlpha.getId());

                mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name", is("Mobile Redesign")))
                                .andExpect(jsonPath("$.status", is("ACTIVE")));

                // Verify ActivityEvent recorded
                List<ActivityEvent> events = activityEventRepository.findAll();
                assertThat(events).anyMatch(e -> e.getEventType() == ActivityEventType.PROJECT_CREATED
                                && e.getTargetTitle().equals("Mobile Redesign"));
        }

        @Test
        @DisplayName("Create project fails with 400 when name is missing or blank")
        void testCreateProjectValidationFailure() throws Exception {
                String payload = """
                                {
                                    "name": "",
                                    "description": "No name project"
                                }
                                """;

                mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message", containsString("Project name is required")));
        }

        @Test
        @DisplayName("Should successfully create a document via POST /api/projects/documents")
        void testCreateDocumentSuccess() throws Exception {
                String payload = """
                                {
                                    "title": "Design Specs V1",
                                    "category": "Specifications",
                                    "content": "Comprehensive spec documentation"
                                }
                                """;

                mockMvc.perform(post("/api/projects/documents")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.title", is("Design Specs V1")))
                                .andExpect(jsonPath("$.category", is("Specifications")));
        }

        @Test
        @DisplayName("Create document fails with 400 when title is missing or blank")
        void testCreateDocumentValidationFailure() throws Exception {
                String payload = """
                                {
                                    "title": "",
                                    "category": "Specifications"
                                }
                                """;

                mockMvc.perform(post("/api/projects/documents")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message", containsString("Document title is required")));
        }

        @Test
        @DisplayName("Should update project specification and reflect changes in project overview")
        void testUpdateProjectSpecificationSuccess() throws Exception {
                Project project = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Growth Funnel")
                                .description("Original desc")
                                .status(ProjectStatus.ACTIVE)
                                .projectType("Marketing")
                                .owner(userAlpha)
                                .createdBy(userAlpha)
                                .build());

                String payload = """
                                {
                                    "title": "Updated Growth Funnel Specification",
                                    "objectives": [
                                        "Increase trial conversion by 20%",
                                        "Streamline self-serve onboarding"
                                    ],
                                    "deliverables": [
                                        "Interactive product tour",
                                        "Funnel telemetry dashboard"
                                    ],
                                    "successCriteria": [
                                        "Activation rate >= 45%",
                                        "Zero P0 regressions"
                                    ],
                                    "projectType": "Growth",
                                    "focusArea": "Conversion & Retention",
                                    "clientName": "Brick Internal"
                                }
                                """;

                mockMvc.perform(put("/api/projects/" + project.getId() + "/specification")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.title", is("Updated Growth Funnel Specification")))
                                .andExpect(jsonPath("$.objectives", hasSize(2)))
                                .andExpect(jsonPath("$.objectives[0]", is("Increase trial conversion by 20%")))
                                .andExpect(jsonPath("$.deliverables", hasSize(2)))
                                .andExpect(jsonPath("$.successCriteria", hasSize(2)))
                                .andExpect(jsonPath("$.projectContext.Type", is("Growth")))
                                .andExpect(jsonPath("$.projectContext.Focus", is("Conversion & Retention")))
                                .andExpect(jsonPath("$.projectContext.Client", is("Brick Internal")));

                mockMvc.perform(get("/api/projects/" + project.getId() + "/overview")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.projectType", is("Growth")))
                                .andExpect(jsonPath("$.specification.title", is("Updated Growth Funnel Specification")))
                                .andExpect(jsonPath("$.specification.deliverables[0]", is("Interactive product tour")))
                                .andExpect(jsonPath("$.specification.projectContext.Focus",
                                                is("Conversion & Retention")));

                List<ActivityEvent> events = activityEventRepository.findAll();
                assertThat(events).anyMatch(e -> e.getEventType() == ActivityEventType.PROJECT_UPDATED
                                && "updated project specification".equals(e.getTitle())
                                && project.getId().equals(e.getEntityId()));
        }

        @Test
        @DisplayName("Should reject blank specification title with 400 and block cross-org or unauthorized edits")
        void testUpdateProjectSpecificationSecurityAndValidation() throws Exception {
                Project project = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Protected Spec Project")
                                .status(ProjectStatus.ACTIVE)
                                .owner(userAlpha)
                                .createdBy(userAlpha)
                                .build());

                mockMvc.perform(put("/api/projects/" + project.getId() + "/specification")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"   \"}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message", containsString("Specification title is required")));

                mockMvc.perform(put("/api/projects/" + project.getId() + "/specification")
                                .session(sessionBeta)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Cross-Org Tamper\"}"))
                                .andExpect(status().isBadRequest());

                User memberUser = userRepository.save(User.builder()
                                .email("proj_member_" + UUID.randomUUID().toString().substring(0, 8) + "@brick.org")
                                .fullName("Member User")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(memberUser)
                                .role(MembershipRole.MEMBER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                memberUser.getEmail(), orgAlpha.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                MockHttpSession memberSession = (MockHttpSession) memberLogin.getRequest().getSession(false);

                mockMvc.perform(put("/api/projects/" + project.getId() + "/specification")
                                .session(memberSession)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Unauthorized Edit\"}"))
                                .andExpect(status().isForbidden());
        }

        @Test
        void testBatchB1ProjectStatusDecisionDocumentAndTaskSubtaskCrud() throws Exception {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                String createProjPayload = String.format("""
                                {
                                    "name": "Batch B1 Project",
                                    "description": "Project for Batch B1 CRUD test",
                                    "departmentId": "%s",
                                    "teamId": "%s",
                                    "ownerId": "%s",
                                    "status": "ACTIVE"
                                }
                                """, deptAlpha.getId(), teamAlpha.getId(), userAlpha.getId());
                MvcResult projRes = mockMvc.perform(post("/api/projects")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createProjPayload))
                                .andExpect(status().isCreated())
                                .andReturn();
                String projectId = mapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

                // 1. Update project status
                mockMvc.perform(patch("/api/projects/" + projectId + "/status")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"ON_HOLD\",\"reason\":\"Waiting for vendor\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("ON_HOLD"));

                // Cross-org denied
                mockMvc.perform(patch("/api/projects/" + projectId + "/status")
                                .session(sessionBeta)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                                .andExpect(status().isNotFound());

                // 2. Create project decision
                mockMvc.perform(post("/api/projects/" + projectId + "/decisions")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Approve API v2 Schema\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.title").value("Approve API v2 Schema"))
                                .andExpect(jsonPath("$.status").value("PENDING"));

                // 3. Create, update, and delete project document
                MvcResult docCreateRes = mockMvc.perform(post("/api/projects/documents")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Initial Spec\",\"category\":\"Notes\",\"content\":\"v1\"}"))
                                .andExpect(status().isCreated())
                                .andReturn();
                String docId = mapper.readTree(docCreateRes.getResponse().getContentAsString()).get("id").asText();

                mockMvc.perform(put("/api/projects/" + projectId + "/documents/" + docId)
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Updated Spec\",\"content\":\"v2\",\"isPinned\":true}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.title").value("Updated Spec"));

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/projects/" + projectId + "/documents/" + docId)
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isNoContent());

                // Resume project to ACTIVE before task CRUD
                mockMvc.perform(patch("/api/projects/" + projectId + "/status")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"ACTIVE\",\"reason\":\"Vendor ready\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("ACTIVE"));

                // 4. Create, update task & subtask CRUD, then delete task
                MvcResult taskRes = mockMvc.perform(post("/api/tasks")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"projectId\":\"" + projectId + "\",\"title\":\"Implement CRUD\",\"column\":\"NOW\",\"priority\":\"HIGH\"}"))
                                .andExpect(status().isCreated())
                                .andReturn();
                String taskId = mapper.readTree(taskRes.getResponse().getContentAsString()).get("id").asText();

                mockMvc.perform(patch("/api/tasks/" + taskId)
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Implement CRUD v2\",\"status\":\"COMPLETED\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.title").value("Implement CRUD v2"))
                                .andExpect(jsonPath("$.completed").value(true));

                MvcResult subRes = mockMvc.perform(post("/api/tasks/" + taskId + "/subtasks")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Write integration test\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.completed").value(false))
                                .andReturn();
                String subId = mapper.readTree(subRes.getResponse().getContentAsString()).get("id").asText();

                mockMvc.perform(patch("/api/tasks/" + taskId + "/subtasks/" + subId)
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"completed\":true}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.completed").value(true));

                mockMvc.perform(get("/api/tasks/" + taskId + "/subtasks")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].title").value("Write integration test"));

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/tasks/" + taskId + "/subtasks/" + subId)
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isNoContent());

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/tasks/" + taskId)
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isNoContent());
        }
}
