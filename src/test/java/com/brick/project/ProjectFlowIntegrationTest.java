package com.brick.project;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class ProjectFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationMembershipRepository membershipRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ProjectMilestoneRepository milestoneRepository;

    private MockHttpSession createAuthenticatedSession(MockMvc mockMvc) throws Exception {
        Organization org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Flow Session Org " + UUID.randomUUID().toString().substring(0, 6))
                .status(OrganizationStatus.ACTIVE)
                .build());
        String email = "flow_" + UUID.randomUUID().toString().substring(0, 8) + "@test.org";
        User user = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .fullName("Flow Owner")
                .email(email)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(user)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) loginResult.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Unauthenticated requests to project flow APIs return 401")
    void testUnauthenticatedProjectFlowRejected() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        mockMvc.perform(get("/api/projects/featured-01/overview")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should retrieve project overview with hydrated project flow data")
    void testGetProjectOverview() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        MockHttpSession session = createAuthenticatedSession(mockMvc);

        mockMvc.perform(get("/api/projects/featured-01/overview")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.specification").exists())
                .andExpect(jsonPath("$.milestonesList").isArray())
                .andExpect(jsonPath("$.workInMotion").isArray());
    }

    @Test
    @DisplayName("Should retrieve project tasks with work status and milestone groups")
    void testGetProjectTasks() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        MockHttpSession session = createAuthenticatedSession(mockMvc);

        mockMvc.perform(get("/api/projects/featured-01/tasks")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workStatus").exists())
                .andExpect(jsonPath("$.taskGroups").isArray())
                .andExpect(jsonPath("$.blockedTasks").isArray());
    }

    @Test
    @DisplayName("Should retrieve project documents with library categories")
    void testGetProjectDocuments() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        MockHttpSession session = createAuthenticatedSession(mockMvc);

        mockMvc.perform(get("/api/projects/featured-01/documents")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.library").exists())
                .andExpect(jsonPath("$.library.documents").isArray());
    }

    @Test
    @Transactional
    @DisplayName("Should persist and query Project Flow milestones in the database")
    void testProjectMilestonesPersistence() {
        Organization org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Flow Test Org " + UUID.randomUUID())
                .status(OrganizationStatus.ACTIVE)
                .build());

        User user = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .fullName("Flow Lead")
                .email("lead_" + UUID.randomUUID().toString().substring(0, 8) + "@test.org")
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        Project project = projectRepository.save(Project.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .name("Flow Test Project")
                .owner(user)
                .status(ProjectStatus.ACTIVE)
                .health("ON_TRACK")
                .priority("HIGH")
                .projectType("Design / Development")
                .build());

        milestoneRepository.save(ProjectMilestone.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .seqNum(1)
                .code("01")
                .name("Discovery")
                .status(MilestoneStatus.COMPLETED)
                .dueDate(LocalDate.now().minusDays(5))
                .build());

        milestoneRepository.save(ProjectMilestone.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .seqNum(2)
                .code("02")
                .name("Design")
                .status(MilestoneStatus.CURRENT)
                .dueDate(LocalDate.now().plusDays(10))
                .build());

        var list = milestoneRepository.findByProjectIdOrderBySeqNumAsc(project.getId());
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getName()).isEqualTo("Discovery");
        assertThat(list.get(1).getStatus()).isEqualTo(MilestoneStatus.CURRENT);
    }
}
