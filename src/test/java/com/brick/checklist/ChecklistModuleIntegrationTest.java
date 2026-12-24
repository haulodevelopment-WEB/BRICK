package com.brick.checklist;

import com.brick.checklist.entity.Checklist;
import com.brick.checklist.entity.Checklist.Recurrence;
import com.brick.checklist.entity.ChecklistRun;
import com.brick.checklist.repository.ChecklistItemRepository;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.checklist.repository.ChecklistRunRepository;
import com.brick.checklist.service.ChecklistService;
import com.brick.common.scheduler.PersonalWorkspaceMaintenanceScheduler;
import com.brick.note.service.NoteService;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.personaloverview.service.WeeklyReviewService;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.Task;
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

import java.time.Clock;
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
class ChecklistModuleIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ChecklistService checklistService;
    @Autowired private ChecklistRepository checklistRepository;
    @Autowired private ChecklistItemRepository itemRepository;
    @Autowired private ChecklistRunRepository runRepository;
    @Autowired private WeeklyReviewService weeklyReviewService;
    @Autowired private NoteService noteService;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void cleanupOrgsAndClock() {
        weeklyReviewService.setClock(Clock.systemUTC());
        TestOrgCleanup.deleteOrganizations(jdbcTemplate, createdOrgIds);
        createdOrgIds.clear();
    }

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String prefix, String timezone) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Checklist User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "CL WS %s", "timezone": "%s" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s, timezone)))
                .andExpect(status().isCreated())
                .andReturn();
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
    @DisplayName("Templates, duplicate, item CRUD, reorder, convert-to-task (409 on duplicate), search, trash/restore, and 30d purge")
    void testTemplatesCrudConvertSearchAndPurge() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "cl-crud", "UTC");

        // All 4 built-in templates available
        MvcResult tplRes = mockMvc.perform(get("/api/checklists/templates").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andReturn();
        JsonNode tpls = mapper.readTree(tplRes.getResponse().getContentAsString()).get("data");
        List<String> codes = new ArrayList<>();
        tpls.forEach(t -> codes.add(t.get("code").asText()));
        assertThat(codes).containsExactlyInAnyOrder("PROJECT_KICKOFF", "PROJECT_HANDOVER", "WEEKLY_REVIEW", "DAILY_START");

        // Create from DAILY_START template -> lastResetDate = today, NOT reset on first read
        LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
        MvcResult createRes = mockMvc.perform(post("/api/checklists")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateCode\":\"DAILY_START\",\"pinned\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recurrence").value("DAILY"))
                .andExpect(jsonPath("$.data.lastResetDate").value(todayUtc.toString()))
                .andReturn();
        JsonNode created = mapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        UUID checklistId = UUID.fromString(created.get("id").asText());
        UUID firstItemId = UUID.fromString(created.get("items").get(0).get("id").asText());
        UUID secondItemId = UUID.fromString(created.get("items").get(1).get("id").asText());

        // Check an item and read again -> new daily list must NOT reset on first read
        mockMvc.perform(put("/api/checklists/" + checklistId + "/items/" + firstItemId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"done\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.done").value(true));

        mockMvc.perform(get("/api/checklists/" + checklistId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedItems").value(1))
                .andExpect(jsonPath("$.data.items[0].done").value(true));

        assertThat(runRepository.findTop30ByChecklistIdOrderByRunDateDesc(checklistId)).isEmpty();

        // Validation: blank and >300 char item text rejected
        mockMvc.perform(post("/api/checklists/" + checklistId + "/items")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/checklists/" + checklistId + "/items")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + "x".repeat(301) + "\"}"))
                .andExpect(status().isBadRequest());

        // Reorder items
        mockMvc.perform(put("/api/checklists/" + checklistId + "/items/reorder")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + secondItemId + "\",\"" + firstItemId + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(secondItemId.toString()));

        // Convert item to task -> sourceType=CHECKLIST_ITEM, sourceId=itemId
        MvcResult convRes = mockMvc.perform(post("/api/checklists/" + checklistId + "/items/" + firstItemId + "/convert-to-task")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(mapper.readTree(convRes.getResponse().getContentAsString()).get("data").get("id").asText());
        Task converted = taskRepository.findById(taskId).orElseThrow();
        assertThat(converted.getSourceType()).isEqualTo("CHECKLIST_ITEM");
        assertThat(converted.getSourceId()).isEqualTo(firstItemId);

        // Second conversion returns 409 Conflict
        mockMvc.perform(post("/api/checklists/" + checklistId + "/items/" + firstItemId + "/convert-to-task")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Duplicate list resets done/converted on the copy
        MvcResult dupRes = mockMvc.perform(post("/api/checklists/" + checklistId + "/duplicate")
                        .session(session).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.completedItems").value(0))
                .andReturn();
        UUID dupId = UUID.fromString(mapper.readTree(dupRes.getResponse().getContentAsString()).get("data").get("id").asText());

        // Manual reset snapshots under today ONCE and unchecks + clears convertedTask
        mockMvc.perform(post("/api/checklists/" + checklistId + "/reset")
                        .session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedItems").value(0));
        mockMvc.perform(post("/api/checklists/" + checklistId + "/reset")
                        .session(session).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/checklists/" + checklistId + "/history").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].runDate").value(todayUtc.toString()))
                .andExpect(jsonPath("$.data[0].completedItems").value(1));

        // Verify converted marker cleared so item can be converted again after reset
        assertThat(itemRepository.findById(firstItemId).orElseThrow().getConvertedTask()).isNull();

        // Ctrl+K search finds active checklist
        mockMvc.perform(get("/api/search").param("q", "Daily Start").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.CHECKLISTS").value(2));

        // Soft delete -> hidden from list & search, visible in Trash, then restore
        mockMvc.perform(delete("/api/checklists/" + dupId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/search").param("q", "Copy").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.CHECKLISTS").value(0));
        mockMvc.perform(get("/api/checklists").param("trash", "true").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(dupId.toString()));
        mockMvc.perform(post("/api/checklists/" + dupId + "/restore").session(session).with(csrf()))
                .andExpect(status().isOk());

        // Trash > 30 days purged idempotently by shared maintenance scheduler
        Checklist toPurge = checklistRepository.findById(dupId).orElseThrow();
        toPurge.setDeletedAt(Instant.now().minus(31, ChronoUnit.DAYS));
        checklistRepository.saveAndFlush(toPurge);
        PersonalWorkspaceMaintenanceScheduler scheduler = new PersonalWorkspaceMaintenanceScheduler(noteService, checklistService);
        assertThat(scheduler.purgeExpiredTrash()).isGreaterThanOrEqualTo(1);
        assertThat(checklistRepository.findById(dupId)).isEmpty();
        assertThat(scheduler.purgeExpiredTrash()).isZero();
    }

    @Test
    @DisplayName("Enforces max 50 active lists and max 100 items per list")
    void testLimits() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "cl-limits", "UTC");

        // Create list with 100 items -> OK; 101st item -> 400
        List<String> hundred = new ArrayList<>();
        for (int i = 1; i <= 100; i++) hundred.add("\"Item " + i + "\"");
        MvcResult firstRes = mockMvc.perform(post("/api/checklists")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"List 1\",\"items\":[" + String.join(",", hundred) + "]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalItems").value(100))
                .andReturn();
        UUID firstId = UUID.fromString(mapper.readTree(firstRes.getResponse().getContentAsString()).get("data").get("id").asText());

        mockMvc.perform(post("/api/checklists/" + firstId + "/items")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Item 101\"}"))
                .andExpect(status().isBadRequest());

        // Create 49 more active lists (total 50) -> OK; 51st -> 400
        for (int i = 2; i <= 50; i++) {
            mockMvc.perform(post("/api/checklists")
                            .session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"List " + i + "\"}"))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/checklists")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"List 51\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ISO week-based year Dec/Jan boundary and timezone-change guard in isResetDue")
    void testIsResetDueBoundaries() {
        // Same-day & backwards (timezone shift) never reset
        assertThat(ChecklistService.isResetDue(Recurrence.DAILY, LocalDate.of(2025, 3, 10), LocalDate.of(2025, 3, 10))).isFalse();
        assertThat(ChecklistService.isResetDue(Recurrence.DAILY, LocalDate.of(2025, 3, 11), LocalDate.of(2025, 3, 10))).isFalse();
        assertThat(ChecklistService.isResetDue(Recurrence.NONE, LocalDate.of(2020, 1, 1), LocalDate.of(2025, 3, 10))).isFalse();

        // Dec 30, 2024 (Monday) and Jan 1, 2025 (Wednesday) are BOTH ISO week 2025-W01 -> NO reset!
        assertThat(ChecklistService.isResetDue(Recurrence.WEEKLY, LocalDate.of(2024, 12, 30), LocalDate.of(2025, 1, 1))).isFalse();
        // Dec 29, 2024 (Sunday, 2024-W52) -> Dec 30, 2024 (Monday, 2025-W01) -> RESET!
        assertThat(ChecklistService.isResetDue(Recurrence.WEEKLY, LocalDate.of(2024, 12, 29), LocalDate.of(2024, 12, 30))).isTrue();
        // Jan 1, 2026 (Thu, 2026-W01) -> Jan 5, 2026 (Mon, 2026-W02) -> RESET!
        assertThat(ChecklistService.isResetDue(Recurrence.WEEKLY, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5))).isTrue();

        // Monthly
        assertThat(ChecklistService.isResetDue(Recurrence.MONTHLY, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31))).isFalse();
        assertThat(ChecklistService.isResetDue(Recurrence.MONTHLY, LocalDate.of(2025, 1, 31), LocalDate.of(2025, 2, 1))).isTrue();
        assertThat(ChecklistService.isResetDue(Recurrence.MONTHLY, LocalDate.of(2024, 12, 15), LocalDate.of(2025, 1, 1))).isTrue();
    }

    @Test
    @DisplayName("History snapshot uses PREVIOUS last_reset_date (missed days = single reset) and concurrent claim creates exactly one run row")
    void testHistorySnapshotAndConcurrentReset() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "cl-reset", "UTC");

        // Create DAILY list with 2 items, tick 1
        MvcResult createRes = mockMvc.perform(post("/api/checklists")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Morning Routine\",\"recurrence\":\"DAILY\",\"items\":[\"A\",\"B\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode created = mapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        UUID checklistId = UUID.fromString(created.get("id").asText());
        UUID itemA = UUID.fromString(created.get("items").get(0).get("id").asText());

        mockMvc.perform(put("/api/checklists/" + checklistId + "/items/" + itemA)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"done\":true}"))
                .andExpect(status().isOk());

        // Simulate last_reset_date = 3 days ago (missed days -> single reset, snapshot recorded under previous last_reset_date)
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate threeDaysAgo = today.minusDays(3);
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(threeDaysAgo), checklistId);

        // Concurrent race: 4 threads call ensureResetIfDue simultaneously
        Checklist detached = checklistRepository.findActiveRecurring().stream()
                .filter(c -> c.getId().equals(checklistId))
                .findFirst().orElseThrow();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    if (checklistService.ensureResetIfDue(detached, today)) {
                        wins.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertThat(wins.get()).isEqualTo(1);

        List<ChecklistRun> runs = runRepository.findTop30ByChecklistIdOrderByRunDateDesc(checklistId);
        assertThat(runs).hasSize(1);
        assertThat(runs.get(0).getRunDate()).isEqualTo(threeDaysAgo);
        assertThat(runs.get(0).getTotalItems()).isEqualTo(2);
        assertThat(runs.get(0).getCompletedItems()).isEqualTo(1);

        // Items were unchecked and last_reset_date moved to today; scheduler backstop is now a no-op
        Checklist after = checklistRepository.findById(checklistId).orElseThrow();
        assertThat(after.getLastResetDate()).isEqualTo(today);
        assertThat(itemRepository.findByChecklistIdOrderBySortOrder(checklistId))
                .allSatisfy(i -> assertThat(i.isDone()).isFalse());

        PersonalWorkspaceMaintenanceScheduler scheduler = new PersonalWorkspaceMaintenanceScheduler(noteService, checklistService);
        assertThat(scheduler.runDueChecklistResets()).isZero();
    }

    @Test
    @DisplayName("Welcome checklist computes live flags from real data and dismisses permanently")
    void testWelcomeChecklist() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "cl-welcome", "UTC");

        mockMvc.perform(get("/api/checklists/welcome").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dismissed").value(false))
                .andExpect(jsonPath("$.data.hasProject").value(false))
                .andExpect(jsonPath("$.data.hasTask").value(false))
                .andExpect(jsonPath("$.data.hasNote").value(false))
                .andExpect(jsonPath("$.data.hasMeetingOrCalendarConnected").value(false))
                .andExpect(jsonPath("$.data.completedCount").value(0));

        // Create a project, task, note
        mockMvc.perform(post("/api/projects").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Welcome Proj\",\"description\":\"d\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Welcome Task\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/notes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Welcome Note\",\"bodyMarkdown\":\"hi\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/checklists/welcome").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasProject").value(true))
                .andExpect(jsonPath("$.data.hasTask").value(true))
                .andExpect(jsonPath("$.data.hasNote").value(true))
                .andExpect(jsonPath("$.data.completedCount").value(3));

        mockMvc.perform(post("/api/checklists/welcome/dismiss").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dismissed").value(true));
        mockMvc.perform(get("/api/checklists/welcome").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dismissed").value(true));
    }

    @Test
    @DisplayName("Owner isolation inside ORGANIZATION workspace, PERSONAL close-out warning, and project delete clears link")
    void testOwnerIsolationCloseoutWarningAndProjectDelete() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        String s = UUID.randomUUID().toString().substring(0, 8);
        String ownerEmail = "cl-owner-" + s + "@example.com";
        String adminEmail = "cl-admin-" + s + "@example.com";
        String orgName = "CL Org " + s;

        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org CL Owner",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "%s",
                                    "organizationEmail": "cl+%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(ownerEmail, orgName, s)))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession ownerSession = (MockHttpSession) regRes.getRequest().getSession(false);

        Organization org = organizationRepository.findByName(orgName).orElseThrow();
        User admin = userRepository.save(User.builder()
                .fullName("Second Admin")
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

        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"CL Linked Proj\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());

        // Owner creates a private checklist linked to project inside ORG workspace
        MvcResult clRes = mockMvc.perform(post("/api/checklists")
                        .session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Secret Owner Checklist\",\"projectId\":\"" + projectId + "\",\"items\":[\"Step 1\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID checklistId = UUID.fromString(mapper.readTree(clRes.getResponse().getContentAsString()).get("data").get("id").asText());

        // Another ADMIN cannot read, list, update, delete, or search owner's checklist
        mockMvc.perform(get("/api/checklists").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/checklists/" + checklistId).session(adminSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/checklists/" + checklistId).session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"hacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/checklists/" + checklistId).session(adminSession).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/search").param("q", "Secret Owner").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.CHECKLISTS").value(0));

        // PERSONAL close-out warning counts active linked checklists
        MockHttpSession personalSession = registerPersonal(mockMvc, "cl-warn", "UTC");
        MvcResult pProjRes = mockMvc.perform(post("/api/projects")
                        .session(personalSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Personal Warn Proj\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID pProjectId = UUID.fromString(mapper.readTree(pProjRes.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(post("/api/checklists")
                        .session(personalSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Handover\",\"projectId\":\"" + pProjectId + "\",\"items\":[\"Final check\"]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/projects/" + pProjectId + "/status")
                        .session(personalSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings[0]").value(containsString("checklist")));

        // Deleting project clears link while preserving checklist (ON DELETE SET NULL)
        jdbcTemplate.update("UPDATE activity_events SET project_id = NULL WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_members WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_team_assignments WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_status_history WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_health_history WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_milestones WHERE project_id = ?", projectId);
        projectRepository.deleteById(projectId);
        projectRepository.flush();
        Checklist stillHere = checklistRepository.findById(checklistId).orElseThrow();
        assertThat(stillHere.getProject()).isNull();
        assertThat(stillHere.getTitle()).isEqualTo("Secret Owner Checklist");
    }

    private UUID registerPersonalAndTrack(MockMvc mockMvc, String prefix, String timezone, List<MockHttpSession> outSession) throws Exception {
        MockHttpSession session = registerPersonal(mockMvc, prefix, timezone);
        JsonNode me = mapper.readTree(mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("data");
        UUID orgId = UUID.fromString(me.get("activeOrganizationId").asText());
        createdOrgIds.add(orgId);
        outSession.add(session);
        return orgId;
    }

    private UUID registerOrgAndTrack(MockMvc mockMvc, String prefix, List<MockHttpSession> outSession) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org CL User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "CL Org %s",
                                    "organizationEmail": "cl-%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        UUID orgId = UUID.fromString(user.get("activeOrganizationId").asText());
        createdOrgIds.add(orgId);
        outSession.add((MockHttpSession) res.getRequest().getSession(false));
        return orgId;
    }

    @Test
    @DisplayName("Weekly review resets a never-opened weekly checklist before reading checklist_runs")
    void weeklyReviewResetsNeverOpenedWeeklyListBeforeReadingHistory() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-wr-reset", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        JsonNode created = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Weekly Unopened\",\"recurrence\":\"WEEKLY\",\"items\":[\"A\",\"B\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        UUID clId = UUID.fromString(created.get("id").asText());
        UUID itemA = UUID.fromString(created.get("items").get(0).get("id").asText());

        // Tick 1 of 2 items, then backdate last_reset_date to Monday 2026-12-28 (2026-W53)
        mockMvc.perform(put("/api/checklists/" + clId + "/items/" + itemA).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(LocalDate.of(2026, 12, 28)), clId);

        // Pin WeeklyReviewService clock to Monday 2027-01-04 (2027-W01) and call weekly review for 2026-W53
        weeklyReviewService.setClock(Clock.fixed(Instant.parse("2027-01-04T10:00:00Z"), ZoneOffset.UTC));
        mockMvc.perform(get("/api/me/overview/weekly-review").param("week", "2026-W53").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.checklistCompletion.runsCount").value(1))
                .andExpect(jsonPath("$.data.checklistCompletion.totalItems").value(2))
                .andExpect(jsonPath("$.data.checklistCompletion.completedItems").value(1));

        // Verify the checklist itself was reset and run snapshot recorded under 2026-12-28
        Checklist reloaded = checklistRepository.findById(clId).orElseThrow();
        assertThat(reloaded.getLastResetDate()).isEqualTo(LocalDate.of(2027, 1, 4));
        assertThat(itemRepository.findByChecklistIdOrderBySortOrder(clId)).allMatch(i -> !i.isDone());
        List<ChecklistRun> runs = runRepository.findTop30ByChecklistIdOrderByRunDateDesc(clId);
        assertThat(runs).hasSize(1);
        assertThat(runs.get(0).getRunDate()).isEqualTo(LocalDate.of(2026, 12, 28));
    }

    @Test
    @DisplayName("Changing recurrence NONE -> DAILY or DAILY -> WEEKLY sets last_reset_date to today and does not reset immediately")
    void recurrenceChangeNoneToDailyDoesNotReset() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-rec-chg", "UTC", sessions);
        MockHttpSession session = sessions.get(0);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        JsonNode created = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Promote Me\",\"recurrence\":\"NONE\",\"items\":[\"Stay ticked\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        UUID clId = UUID.fromString(created.get("id").asText());
        UUID itemId = UUID.fromString(created.get("items").get(0).get("id").asText());

        mockMvc.perform(put("/api/checklists/" + clId + "/items/" + itemId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(today.minusDays(10)), clId);

        mockMvc.perform(put("/api/checklists/" + clId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recurrence\":\"DAILY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastResetDate").value(today.toString()))
                .andExpect(jsonPath("$.data.items[0].done").value(true));

        // Reading right after must NOT reset
        mockMvc.perform(get("/api/checklists/" + clId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].done").value(true));
        assertThat(runRepository.findTop30ByChecklistIdOrderByRunDateDesc(clId)).isEmpty();
    }

    @Test
    @DisplayName("Unarchiving and restoring a recurring checklist sets last_reset_date to today without resetting")
    void unarchiveAndRestoreRecurringListDoNotReset() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-unarch", "UTC", sessions);
        MockHttpSession session = sessions.get(0);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        JsonNode created = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Routine\",\"recurrence\":\"DAILY\",\"items\":[\"Check\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        UUID clId = UUID.fromString(created.get("id").asText());
        UUID itemId = UUID.fromString(created.get("items").get(0).get("id").asText());

        mockMvc.perform(put("/api/checklists/" + clId + "/items/" + itemId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/checklists/" + clId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ARCHIVED\"}"))
                .andExpect(status().isOk());
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(today.minusDays(5)), clId);

        // Unarchive -> lastResetDate = today, item stays done
        mockMvc.perform(put("/api/checklists/" + clId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastResetDate").value(today.toString()))
                .andExpect(jsonPath("$.data.items[0].done").value(true));

        // Trash -> backdate -> restore -> lastResetDate = today, item stays done
        mockMvc.perform(delete("/api/checklists/" + clId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(today.minusDays(7)), clId);
        mockMvc.perform(post("/api/checklists/" + clId + "/restore").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastResetDate").value(today.toString()))
                .andExpect(jsonPath("$.data.items[0].done").value(true));
        mockMvc.perform(get("/api/checklists/" + clId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].done").value(true));
    }

    @Test
    @DisplayName("Control characters and NUL are rejected with 400 field errors; description allows newline and tab")
    void controlCharactersAndNulRejectedWithFieldErrors() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-ctrl", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        // Title with newline rejected
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\\nTitle\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        // Title with NUL rejected
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\\u0000Title\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        // Description with NUL rejected
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Valid\",\"description\":\"Bad\\u0000Desc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.description").exists());

        // Description with newline and tab IS allowed
        UUID clId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Valid List\",\"description\":\"Line 1\\n\\tLine 2\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        // Item text with newline or control char rejected
        mockMvc.perform(post("/api/checklists/" + clId + "/items").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Bad\\nItem\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());

        mockMvc.perform(post("/api/checklists/" + clId + "/items").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Bad\\u0007Bell\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());
    }

    @Test
    @DisplayName("Global search matches checklist item text and excludes archived and trashed lists")
    void searchMatchesItemTextAndExcludesArchivedAndTrashed() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-srch", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Active Routine\",\"items\":[\"Calibrate widget ZZ42\"]}"))
                .andExpect(status().isCreated());

        UUID archId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Archived Routine\",\"items\":[\"Calibrate widget ZZ42\"]}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());
        mockMvc.perform(put("/api/checklists/" + archId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ARCHIVED\"}"))
                .andExpect(status().isOk());

        UUID trashId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Trashed Routine\",\"items\":[\"Calibrate widget ZZ42\"]}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());
        mockMvc.perform(delete("/api/checklists/" + trashId).session(session).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/search").param("q", "ZZ42").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.CHECKLISTS").value(1));
    }

    @Test
    @DisplayName("Welcome checklist GET and dismiss return 404 for ORGANIZATION accounts")
    void welcomeChecklistReturns404ForOrganizationAccounts() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerOrgAndTrack(mockMvc, "cl-wel-org", sessions);
        MockHttpSession orgSession = sessions.get(0);

        mockMvc.perform(get("/api/checklists/welcome").session(orgSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/checklists/welcome/dismiss").session(orgSession).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Project close-out warning counts only active, non-trashed, incomplete linked checklists")
    void closeOutWarningCountsOnlyActiveIncompleteLinkedChecklists() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-close", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        UUID projectId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/projects").session(session).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Closeout Proj\",\"description\":\"d\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("id").asText());

        // 1. Active & COMPLETE (should NOT count)
        JsonNode doneCl = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"All Done\",\"projectId\":\"" + projectId + "\",\"items\":[\"Done item\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        mockMvc.perform(put("/api/checklists/" + doneCl.get("id").asText() + "/items/" + doneCl.get("items").get(0).get("id").asText())
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());

        // 2. Archived & incomplete (should NOT count)
        UUID archId = UUID.fromString(mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Archived\",\"projectId\":\"" + projectId + "\",\"items\":[\"Open\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data").get("id").asText());
        mockMvc.perform(put("/api/checklists/" + archId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ARCHIVED\"}"))
                .andExpect(status().isOk());

        // 3. Active & EMPTY (should NOT count)
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Empty\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated());

        // 4. Active & INCOMPLETE (SHOULD count = 1)
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Still Open\",\"projectId\":\"" + projectId + "\",\"items\":[\"Unfinished\"]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings[0]").value("1 active incomplete checklist(s) are still linked to this project"));
    }

    @Test
    @DisplayName("GET /api/checklists and Today order pinned first, then incomplete before complete, then updatedAt desc")
    void orderingOnListAndTodayPrioritizesPinnedThenIncompleteThenUpdated() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-order", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        // Complete daily (unpinned)
        JsonNode comp = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Complete Daily\",\"recurrence\":\"DAILY\",\"items\":[\"A\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        mockMvc.perform(put("/api/checklists/" + comp.get("id").asText() + "/items/" + comp.get("items").get(0).get("id").asText())
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());

        // Incomplete daily (unpinned)
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Incomplete Daily\",\"recurrence\":\"DAILY\",\"items\":[\"B\"]}"))
                .andExpect(status().isCreated());

        // Pinned complete
        JsonNode pinned = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Pinned Done\",\"pinned\":true,\"items\":[\"C\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        mockMvc.perform(put("/api/checklists/" + pinned.get("id").asText() + "/items/" + pinned.get("items").get(0).get("id").asText())
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/checklists").param("status", "ACTIVE").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Pinned Done"))
                .andExpect(jsonPath("$.data[1].title").value("Incomplete Daily"))
                .andExpect(jsonPath("$.data[2].title").value("Complete Daily"));

        mockMvc.perform(get("/api/dashboard/data").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayChecklists[0].title").value("Pinned Done"))
                .andExpect(jsonPath("$.todayChecklists[1].title").value("Incomplete Daily"))
                .andExpect(jsonPath("$.todayChecklists[2].title").value("Complete Daily"));
    }

    @Test
    @DisplayName("Reorder rejects foreign and duplicate IDs with 400 field error and appends omitted IDs in order")
    void reorderRejectsForeignAndDuplicateIdsAndAppendsOmitted() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-reord", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        JsonNode cl = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Order List\",\"items\":[\"First\",\"Second\",\"Third\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        UUID clId = UUID.fromString(cl.get("id").asText());
        String id1 = cl.get("items").get(0).get("id").asText();
        String id2 = cl.get("items").get(1).get("id").asText();
        String id3 = cl.get("items").get(2).get("id").asText();

        // Foreign ID -> 400
        mockMvc.perform(put("/api/checklists/" + clId + "/items/reorder").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + id1 + "\",\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.itemIds").exists());

        // Duplicate ID -> 400
        mockMvc.perform(put("/api/checklists/" + clId + "/items/reorder").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + id1 + "\",\"" + id1 + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.itemIds").exists());

        // Partial list -> id3 moves first, omitted id1 & id2 appended in existing order
        mockMvc.perform(put("/api/checklists/" + clId + "/items/reorder").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + id3 + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(id3))
                .andExpect(jsonPath("$.data.items[1].id").value(id1))
                .andExpect(jsonPath("$.data.items[2].id").value(id2));
    }

    @Test
    @DisplayName("GET /api/checklists filters by case-insensitive q (title) and recurrence")
    void listEndpointFiltersByQAndRecurrence() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-filt", "UTC", sessions);
        MockHttpSession session = sessions.get(0);

        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Morning Ops\",\"recurrence\":\"DAILY\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Weekly Ops\",\"recurrence\":\"WEEKLY\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/checklists").param("recurrence", "DAILY").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Morning Ops"));

        mockMvc.perform(get("/api/checklists").param("q", "weekly").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Weekly Ops"));
    }

    @Test
    @DisplayName("Overdue item due date survives recurring reset and sets overdue=true on unticked items")
    void overdueItemDueDateSurvivesResets() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        List<MockHttpSession> sessions = new ArrayList<>();
        registerPersonalAndTrack(mockMvc, "cl-due", "UTC", sessions);
        MockHttpSession session = sessions.get(0);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate pastDue = today.minusDays(3);

        JsonNode cl = mapper.readTree(mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Daily Due\",\"recurrence\":\"DAILY\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("data");
        UUID clId = UUID.fromString(cl.get("id").asText());

        UUID itemId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/checklists/" + clId + "/items").session(session).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"Pay bill\",\"dueDate\":\"" + pastDue + "\",\"done\":true}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        // Trigger recurring reset by backdating last_reset_date to yesterday
        jdbcTemplate.update("UPDATE checklists SET last_reset_date = ? WHERE id = ?",
                java.sql.Date.valueOf(today.minusDays(1)), clId);

        mockMvc.perform(get("/api/checklists/" + clId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(itemId.toString()))
                .andExpect(jsonPath("$.data.items[0].done").value(false))
                .andExpect(jsonPath("$.data.items[0].dueDate").value(pastDue.toString()))
                .andExpect(jsonPath("$.data.items[0].overdue").value(true));
    }
}
