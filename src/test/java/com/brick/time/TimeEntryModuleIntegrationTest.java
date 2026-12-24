package com.brick.time;

import com.brick.checklist.entity.Checklist;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.overview.entity.TimeEntry;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.task.repository.TaskRepository;
import com.brick.testsupport.TestOrgCleanup;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class TimeEntryModuleIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private TimeEntryRepository timeEntryRepository;
    @Autowired private ChecklistRepository checklistRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void cleanupOrgs() {
        TestOrgCleanup.deleteOrganizations(jdbcTemplate, createdOrgIds);
        createdOrgIds.clear();
    }

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String prefix) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Time User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "Time WS %s", "timezone": "UTC" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        if (user != null && user.hasNonNull("activeOrganizationId")) {
            createdOrgIds.add(UUID.fromString(user.get("activeOrganizationId").asText()));
        }
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private MockHttpSession login(MockMvc mockMvc, String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Manual time log CRUD, grouping, validation (future, cross-midnight, overlap, 24h cap), and task-delete preservation")
    void testManualTimeLogLifecycleAndValidation() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "tm-life");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        // Reject future date
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today.plusDays(1) + "\",\"durationMinutes\":30}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.entryDate").exists());

        // Reject cross-midnight start/end
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"startTime\":\"23:00\",\"endTime\":\"01:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endTime").value(containsString("same calendar day")));

        // Reject one-sided start/end
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"startTime\":\"09:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endTime").exists());

        // Reject duration out of range
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":1441}"))
                .andExpect(status().isBadRequest());

        // Create project + task
        MvcResult pRes = mockMvc.perform(post("/api/projects").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Client Alpha\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(pRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult tRes = mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Write Spec\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(mapper.readTree(tRes.getResponse().getContentAsString()).get("id").asText());

        // Log timed entry 09:00-10:30 -> auto-derives 90 min and inherits projectId from task
        MvcResult e1Res = mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"startTime\":\"09:00\",\"endTime\":\"10:30\",\"taskId\":\"" + taskId + "\",\"note\":\"Drafting\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.durationMinutes").value(90))
                .andExpect(jsonPath("$.data.projectId").value(projectId.toString()))
                .andReturn();
        UUID entry1Id = UUID.fromString(mapper.readTree(e1Res.getResponse().getContentAsString()).get("data").get("id").asText());

        // Overlapping window 10:00-11:00 rejected
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"startTime\":\"10:00\",\"endTime\":\"11:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startTime").exists());

        // Log unlinked manual entry (60 min) -> appears under "No project"
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":60,\"note\":\"Admin\"}"))
                .andExpect(status().isCreated());

        // Day summary groups by project with "No project" last
        mockMvc.perform(get("/api/time-entries").param("view", "day").param("date", today.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMinutes").value(150))
                .andExpect(jsonPath("$.data.groups[0].projectName").value("Client Alpha"))
                .andExpect(jsonPath("$.data.groups[0].totalMinutes").value(90))
                .andExpect(jsonPath("$.data.groups[1].projectName").value("No project"))
                .andExpect(jsonPath("$.data.groups[1].totalMinutes").value(60));

        // Exceeding 24h daily cap (150 + 1291 = 1441 > 1440) rejected
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":1291}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.durationMinutes").exists());

        // Update entry1 note & duration
        mockMvc.perform(put("/api/time-entries/" + entry1Id).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"startTime\":\"09:00\",\"endTime\":\"11:00\",\"note\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.durationMinutes").value(120));

        // Deleting task preserves time entry (task_id cleared)
        mockMvc.perform(delete("/api/tasks/" + taskId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        TimeEntry stillThere = timeEntryRepository.findById(entry1Id).orElseThrow();
        assertThat(stillThere.getTask()).isNull();
        assertThat(stillThere.getDurationMinutes()).isEqualTo(120);

        // Week summary includes entry1 + manual entry
        mockMvc.perform(get("/api/time-entries").param("view", "week").param("date", today.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMinutes").value(180))
                .andExpect(jsonPath("$.data.dailyTotals.length()").value(7));
    }

    @Test
    @DisplayName("Per-user pessimistic lock serializes concurrent 24h-cap / overlap time-entry writes")
    void testConcurrentTimeEntryCap() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "tm-conc");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger createdCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    MvcResult r = mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":900}"))
                            .andReturn();
                    if (r.getResponse().getStatus() == 201) createdCount.incrementAndGet();
                    else if (r.getResponse().getStatus() == 400) rejectedCount.incrementAndGet();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        // 900 + 900 = 1800 > 1440 -> strictly one succeeds and one is rejected
        assertThat(createdCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("PERSONAL Today shows welcome, checklists (max 5, resets on read), pinned notes (max 5), NOW hint, review nudge; ORGANIZATION Today unchanged")
    void testPersonalAndOrgTodayDashboard() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "tm-today");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        // Create 8 active NOW tasks -> triggers soft hint
        for (int i = 1; i <= 8; i++) {
            mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"NOW Task " + i + "\",\"column\":\"NOW\",\"status\":\"TODO\"}"))
                    .andExpect(status().isCreated());
        }

        // Create 1 task IN_REVIEW older than 3 days -> review nudge in attentionItems
        MvcResult revRes = mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Old Review Task\",\"column\":\"NEXT\",\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID revTaskId = UUID.fromString(mapper.readTree(revRes.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(patch("/api/tasks/" + revTaskId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isOk());
        jdbcTemplate.update("UPDATE task_status_history SET changed_at = ? WHERE task_id = ? AND to_status = 'IN_REVIEW'",
                java.sql.Timestamp.from(Instant.now().minus(5, ChronoUnit.DAYS)), revTaskId);

        // Create 6 pinned notes -> Today caps at 5
        for (int i = 1; i <= 6; i++) {
            mockMvc.perform(post("/api/notes").session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Pinned " + i + "\",\"bodyMarkdown\":\"Body " + i + "\",\"pinned\":true}"))
                    .andExpect(status().isCreated());
        }

        // Create 6 pinned/daily checklists -> Today caps at 5, and stale daily list resets on Today read
        UUID staleClId = null;
        for (int i = 1; i <= 6; i++) {
            MvcResult clRes = mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Routine " + i + "\",\"recurrence\":\"DAILY\",\"pinned\":true,\"items\":[\"Check\"]}"))
                    .andExpect(status().isCreated())
                    .andReturn();
            if (i == 1) {
                staleClId = UUID.fromString(mapper.readTree(clRes.getResponse().getContentAsString()).get("data").get("id").asText());
            }
        }
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(today.minusDays(1)), staleClId);

        // Log 45 min today
        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":45}"))
                .andExpect(status().isCreated());

        // GET /api/dashboard/data
        MvcResult dashRes = mockMvc.perform(get("/api/dashboard/data").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("PERSONAL"))
                .andExpect(jsonPath("$.nowSoftHint").value(containsString("8 active tasks in NOW")))
                .andExpect(jsonPath("$.todayChecklists.length()").value(5))
                .andExpect(jsonPath("$.pinnedNotes.length()").value(5))
                .andExpect(jsonPath("$.welcomeChecklist.dismissed").value(false))
                .andExpect(jsonPath("$.todayLoggedMinutes").value(45))
                .andReturn();

        JsonNode dash = mapper.readTree(dashRes.getResponse().getContentAsString());
        List<String> attTitles = new ArrayList<>();
        dash.get("attentionItems").forEach(a -> attTitles.add(a.get("title").asText()));
        assertThat(attTitles).contains("Waiting for your review");
        assertThat(attTitles).doesNotContain("Unassigned projects");

        // Stale daily checklist was reset by reading Today
        Checklist resetCheck = checklistRepository.findById(staleClId).orElseThrow();
        assertThat(resetCheck.getLastResetDate()).isEqualTo(today);

        // Dismiss weekly review prompt
        mockMvc.perform(post("/api/dashboard/weekly-review/dismiss").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dismissed").value(true));

        // ORGANIZATION Today stays unchanged (no personal-only cards, keeps standard 3 attention items)
        String s = UUID.randomUUID().toString().substring(0, 8);
        String orgName = "Today Org " + s;
        String ownerEmail = "tm-org-owner-" + s + "@example.com";
        String adminEmail = "tm-org-admin-" + s + "@example.com";
        MvcResult orgReg = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org Owner",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "%s",
                                    "organizationEmail": "tm+%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(ownerEmail, orgName, s)))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession orgOwner = (MockHttpSession) orgReg.getRequest().getSession(false);

        mockMvc.perform(get("/api/dashboard/data").session(orgOwner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("ORGANIZATION"))
                .andExpect(jsonPath("$.todayChecklists").doesNotExist())
                .andExpect(jsonPath("$.pinnedNotes").doesNotExist())
                .andExpect(jsonPath("$.welcomeChecklist").doesNotExist())
                .andExpect(jsonPath("$.attentionItems.length()").value(3));

        // Time entry owner isolation inside ORGANIZATION workspace
        Organization org = organizationRepository.findByName(orgName).orElseThrow();
        User admin = userRepository.save(User.builder()
                .fullName("Other Admin")
                .email(adminEmail)
                .passwordHash(passwordEncoder.encode("StrongPassword99!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(admin)
                .role(MembershipRole.ADMIN)
                .status(MembershipStatus.ACTIVE)
                .build());
        MockHttpSession adminSession = login(mockMvc, adminEmail, "StrongPassword99!");

        MvcResult ownerEntry = mockMvc.perform(post("/api/time-entries").session(orgOwner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":30,\"note\":\"Private\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID ownerEntryId = UUID.fromString(mapper.readTree(ownerEntry.getResponse().getContentAsString()).get("data").get("id").asText());

        mockMvc.perform(get("/api/time-entries").param("view", "day").param("date", today.toString()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMinutes").value(0));
        mockMvc.perform(delete("/api/time-entries/" + ownerEntryId).session(adminSession).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
