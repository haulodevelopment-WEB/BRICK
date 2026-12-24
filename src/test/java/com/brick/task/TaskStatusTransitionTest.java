package com.brick.task;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class TaskStatusTransitionTest {

    @Autowired private WebApplicationContext context;
    @Autowired private TaskRepository taskRepository;
    @Autowired private TaskStatusHistoryRepository historyRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private final ObjectMapper mapper = new ObjectMapper();

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String payload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Solo Task Tester",
                    "email": "%s",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "Solo Tasks WS %s",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """.formatted(email, UUID.randomUUID().toString().substring(0, 6));
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private MockHttpSession registerOrg(MockMvc mockMvc, String prefix) throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = prefix + "-" + suffix + "@example.com";
        String payload = """
                {
                  "accountType": "ORGANIZATION",
                  "account": {
                    "fullName": "Org Task Owner",
                    "email": "%s",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!"
                  },
                  "company": {
                    "name": "Org Task Corp %s",
                    "organizationEmail": "corp+%s@example.com"
                  },
                  "acceptTerms": true
                }
                """.formatted(email, suffix, suffix);
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("PERSONAL enforces spec 6.3 status transitions, required blockerReason, past due warning, subtask prompt, and caller assignee")
    void testPersonalTaskRulesAndSubtaskPrompt() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "p-task");
        User caller = userRepository.findAll().stream()
                .filter(u -> u.getEmail().startsWith("p-task-")).findFirst().orElseThrow();

        // Create task with past due date and bogus assigneeId -> forced to caller, warning returned
        String pastDate = LocalDate.now().minusDays(2).toString();
        MvcResult createRes = mockMvc.perform(post("/api/tasks")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Solo review task",
                                  "column": "NOW",
                                  "dueDate": "%s",
                                  "assigneeId": "%s"
                                }
                                """.formatted(pastDate, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings[0]").value("Due date is in the past"))
                .andReturn();

        JsonNode created = mapper.readTree(createRes.getResponse().getContentAsString());
        UUID taskId = UUID.fromString(created.get("id").asText());
        Task saved = taskRepository.findById(taskId).orElseThrow();
        assertThat(saved.getAssignee().getId()).isEqualTo(caller.getId());
        assertThat(saved.getProject()).isNull();
        assertThat(saved.getSourceType()).isEqualTo("MANUAL");

        // Invalid transition: TODO -> IN_REVIEW rejected
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isBadRequest());

        // Valid: TODO -> IN_PROGRESS -> IN_REVIEW
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isOk());

        // Send back IN_REVIEW -> IN_PROGRESS with optional reason
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\",\"reason\":\"Needs typo fix\"}"))
                .andExpect(status().isOk());

        // BLOCKED requires blockerReason
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BLOCKED\"}"))
                .andExpect(status().isBadRequest());

        // Valid BLOCKED with blockerReason
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BLOCKED\",\"blockerReason\":\"Waiting on specs\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockerReason").value("Waiting on specs"));

        // Invalid from BLOCKED: BLOCKED -> COMPLETED rejected
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isBadRequest());

        // Add subtask & complete it -> promptCompleteTask=true, task stays IN_PROGRESS (no auto-complete)
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        MvcResult subRes = mockMvc.perform(post("/api/tasks/" + taskId + "/subtasks")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Check details\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subId = UUID.fromString(mapper.readTree(subRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(patch("/api/tasks/" + taskId + "/subtasks/" + subId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.promptCompleteTask").value(true));

        assertThat(taskRepository.findById(taskId).orElseThrow().getStatus().name()).isEqualTo("IN_PROGRESS");

        // Complete task -> sets completedAt and progressPercent=100; reopen clears completedAt
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
        Task done = taskRepository.findById(taskId).orElseThrow();
        assertThat(done.getCompletedAt()).isNotNull();
        assertThat(done.getProgressPercent()).isEqualTo(100);

        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"TODO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false));
        Task reopened = taskRepository.findById(taskId).orElseThrow();
        assertThat(reopened.getCompletedAt()).isNull();
        assertThat(reopened.getProgressPercent()).isEqualTo(100);

        List<TaskStatusHistory> history = historyRepository.findByTaskIdOrderByChangedAtAsc(taskId);
        assertThat(history).anyMatch(h -> "Needs typo fix".equals(h.getNote()));
        assertThat(history).anyMatch(h -> "Waiting on specs".equals(h.getNote()));
    }

    @Test
    @DisplayName("ORGANIZATION task flows remain unchanged (allows TODO -> IN_REVIEW, BLOCKED without reason, and assigning another member)")
    void testOrganizationTaskFlowsUnchanged() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession orgSession = registerOrg(mockMvc, "org-task");

        User owner = userRepository.findAll().stream()
                .filter(u -> u.getEmail().startsWith("org-task-")).findFirst().orElseThrow();
        Organization org = organizationRepository.findByName(
                organizationRepository.findAll().stream()
                        .filter(o -> o.getName().startsWith("Org Task Corp")).findFirst().orElseThrow().getName()
        ).orElseThrow();

        User member = userRepository.save(User.builder()
                .fullName("Org Member")
                .email("member-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com")
                .passwordHash(passwordEncoder.encode("StrongPass99!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(member)
                .role(MembershipRole.MEMBER)
                .status(MembershipStatus.ACTIVE)
                .build());

        MvcResult createRes = mockMvc.perform(post("/api/tasks")
                        .session(orgSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Org task",
                                  "column": "NOW",
                                  "assigneeId": "%s"
                                }
                                """.formatted(member.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(mapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText());
        assertThat(taskRepository.findById(taskId).orElseThrow().getAssignee().getId()).isEqualTo(member.getId());
        assertThat(owner.getId()).isNotEqualTo(member.getId());

        // ORG can transition directly TODO -> IN_REVIEW and BLOCKED without blockerReason
        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(orgSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/tasks/" + taskId)
                        .session(orgSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BLOCKED\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("PERSONAL project close-out returns non-blocking warnings for open / IN_REVIEW tasks")
    void testPersonalProjectCloseOutWarnings() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "p-close");

        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Solo Close-out Project\",\"description\":\"Solo close-out test\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());

        // Add one open task on this project
        mockMvc.perform(post("/api/tasks")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Open item\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated());

        // Completing project warns but does NOT block
        mockMvc.perform(patch("/api/projects/" + projectId + "/status")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.warnings[0]").value("1 open task(s) remain on this project"));

        // Verify /api/auth/me never leaks "Owner" jobTitle for PERSONAL
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobTitle").value(org.hamcrest.Matchers.nullValue()));
    }
}
