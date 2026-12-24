package com.brick.organization;

import com.brick.activity.service.AuditLogService;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.note.repository.NoteRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.organization.service.OrganizationConversionService;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.repository.ProjectRepository;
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
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class OrganizationConversionIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationAddressRepository addressRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private OrganizationConversionService conversionService;
    @Autowired private AuditLogService auditLogService;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private NoteRepository noteRepository;
    @Autowired private ChecklistRepository checklistRepository;
    @Autowired private TimeEntryRepository timeEntryRepository;
    @Autowired private DailyUpdateRepository dailyUpdateRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void cleanupCreatedAddresses() {
        TestOrgCleanup.deleteOrganizations(jdbcTemplate, createdOrgIds);
        createdOrgIds.clear();
    }

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private record SessionInfo(MockHttpSession session, UUID orgId, UUID userId, String email) {}

    private SessionInfo registerPersonal(MockMvc mockMvc, String prefix) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        String email = prefix + "-" + s + "@example.com";
        MvcResult res = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Solo Owner",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "Solo WS %s", "timezone": "UTC" },
                                  "acceptTerms": true
                                }
                                """.formatted(email, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        UUID orgId = UUID.fromString(user.get("activeOrganizationId").asText());
        createdOrgIds.add(orgId);
        return new SessionInfo(
                (MockHttpSession) res.getRequest().getSession(false),
                orgId,
                UUID.fromString(user.get("id").asText()),
                email
        );
    }

    private MockHttpSession login(MockMvc mockMvc, String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private User addMember(UUID orgId, String email, MembershipRole role) {
        Organization org = organizationRepository.findById(orgId).orElseThrow();
        User u = userRepository.save(User.builder()
                .fullName("Member " + role.name())
                .email(email)
                .passwordHash(passwordEncoder.encode("StrongPassword99!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        return u;
    }

    private String validConvertPayload(String name, String jobTitle) {
        String jt = jobTitle != null ? "\"" + jobTitle + "\"" : "null";
        return """
                {
                  "company": {
                    "name": "%s",
                    "legalName": "%s LLC",
                    "industry": "Software",
                    "yearEstablished": 2022,
                    "email": "hello@example.com",
                    "contactNumber": "+15550100",
                    "timezone": "UTC"
                  },
                  "address": {
                    "street": "123 Main St",
                    "city": "Austin",
                    "state": "TX",
                    "postalCode": "78701"
                  },
                  "jobTitle": %s,
                  "confirmPermanent": true,
                  "acceptTerms": true
                }
                """.formatted(name, name, jt);
    }

    @Test
    @DisplayName("Successful conversion preserves all data, keeps blank jobTitle, writes audit log, and unlocks restricted routes immediately")
    void successfulConversionPreservesAllDataAndUnlocksRoutesImmediately() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-ok");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        // Verify restricted routes are blocked BEFORE conversion (403 before validation)
        mockMvc.perform(post("/api/departments").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/employees").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees/structure").session(info.session())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/roles").session(info.session())).andExpect(status().isForbidden());

        // Create data across every module
        mockMvc.perform(post("/api/projects").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Keep Project\",\"description\":\"d\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tasks").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Keep Task\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/notes").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Keep Note\",\"bodyMarkdown\":\"secret\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/checklists").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Keep CL\",\"items\":[\"One\"]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/time-entries").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":45}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/me/workspace-settings").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dailyCheckinEnabled\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/check-ins/today/submit").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"workCompleted\":\"My private reflection\"}"))
                .andExpect(status().isOk());

        // Convert with jobTitle = null (must stay blank, never invent a title)
        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Converted Studio", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountType").value("ORGANIZATION"))
                .andExpect(jsonPath("$.data.activeOrganizationName").value("Converted Studio"))
                .andExpect(jsonPath("$.data.role").value("OWNER"))
                .andExpect(jsonPath("$.data.accessLevelCode").isNotEmpty());

        // Owner jobTitle stays blank (not invented)
        var emp = employeeRepository.findByOrganizationIdAndUserId(info.orgId(), info.userId()).orElseThrow();
        assertThat(emp.getJobTitle()).isEmpty();

        // Audit log recorded
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE organization_id = ? AND action = 'ORGANIZATION_CONVERTED'",
                Integer.class, info.orgId());
        assertThat(auditCount).isEqualTo(1);

        // Previously blocked routes work IMMEDIATELY on the very same session (no re-login!)
        mockMvc.perform(get("/api/departments").session(info.session())).andExpect(status().isOk());
        mockMvc.perform(get("/api/teams").session(info.session())).andExpect(status().isOk());
        mockMvc.perform(get("/api/employees").session(info.session())).andExpect(status().isOk());
        mockMvc.perform(get("/api/employees/structure").session(info.session())).andExpect(status().isOk());
        mockMvc.perform(get("/api/roles").session(info.session())).andExpect(status().isOk());
        mockMvc.perform(post("/api/departments").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Post-Conversion Dept\",\"code\":\"PCD\",\"description\":\"Created right after conversion.\"}"))
                .andExpect(status().isCreated());

        // All records intact
        assertThat(projectRepository.findByOrganizationIdWithDetails(info.orgId())).hasSize(1);
        assertThat(taskRepository.findByOrganizationId(info.orgId())).hasSize(1);
        assertThat(noteRepository.findActiveByOrgAndOwner(info.orgId(), info.userId())).hasSize(1);
        assertThat(checklistRepository.findActiveByOrgAndOwner(info.orgId(), info.userId())).hasSize(1);
        assertThat(timeEntryRepository.findByOrgAndUserAndDate(info.orgId(), info.userId(), today)).hasSize(1);
        assertThat(dailyUpdateRepository.findPersonalCheckinsByOrgAndUser(info.orgId(), info.userId())).hasSize(1);
    }

    @Test
    @DisplayName("Double conversion returns 409 Conflict")
    void doubleConversionReturns409() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-dbl");

        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("First Org", "Founder")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Second Org", "Founder")))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("ORGANIZATION account calling /api/organization/convert returns 409 Conflict")
    void alreadyOrganizationReturns409() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult reg = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org Owner",
                                    "email": "conv-org-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "Existing Org %s",
                                    "organizationEmail": "eo+%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(s, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orgUser = mapper.readTree(reg.getResponse().getContentAsString()).get("data").get("user");
        createdOrgIds.add(UUID.fromString(orgUser.get("activeOrganizationId").asText()));
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);

        mockMvc.perform(post("/api/organization/convert").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Renamed Org", null)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Non-owner receives 403 Forbidden on /api/organization/convert")
    void nonOwnerReturns403() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-nonowner");
        String adminEmail = "nonowner-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        addMember(info.orgId(), adminEmail, MembershipRole.ADMIN);
        MockHttpSession adminSession = login(mockMvc, adminEmail, "StrongPassword99!");

        mockMvc.perform(post("/api/organization/convert").session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Hijack Org", null)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Per-field validation errors returned identically to registration and leave account PERSONAL")
    void perFieldValidationErrorsLeaveAccountPersonal() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-val");

        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": { "name": "", "email": "not-an-email", "yearEstablished": 2999 },
                                  "confirmPermanent": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['company.name']").exists())
                .andExpect(jsonPath("$.errors['company.email']").exists())
                .andExpect(jsonPath("$.errors['company.yearEstablished']").exists())
                .andExpect(jsonPath("$.errors.confirmPermanent").exists());

        assertThat(organizationRepository.findById(info.orgId()).orElseThrow().getAccountType()).isEqualTo("PERSONAL");
    }

    @Test
    @DisplayName("Forced failure inside conversion transaction rolls back and leaves account PERSONAL")
    void forcedFailureRollsBackLeavingWorkspacePersonal() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-rollback");
        String originalName = organizationRepository.findById(info.orgId()).orElseThrow().getName();

        Object target = AopTestUtils.getTargetObject(conversionService);
        AuditLogService failingAudit = Mockito.mock(AuditLogService.class);
        Mockito.doThrow(new RuntimeException("Simulated audit failure"))
                .when(failingAudit).record(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
                        Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());

        ReflectionTestUtils.setField(target, "auditLogService", failingAudit);
        try {
            mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validConvertPayload("Should Rollback", "CEO")))
                    .andExpect(status().isInternalServerError());
        } finally {
            ReflectionTestUtils.setField(target, "auditLogService", auditLogService);
        }

        Organization after = organizationRepository.findById(info.orgId()).orElseThrow();
        assertThat(after.getAccountType()).isEqualTo("PERSONAL");
        assertThat(after.getName()).isEqualTo(originalName);
        assertThat(addressRepository.findByOrganizationId(info.orgId())).isEmpty();
    }

    @Test
    @DisplayName("Concurrent double-conversion creates exactly one success (200) and one conflict (409)")
    void concurrentDoubleConversionOnlyOneSucceeds() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-race");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger okCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    MvcResult r = mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validConvertPayload("Race Org " + idx, null)))
                            .andReturn();
                    if (r.getResponse().getStatus() == 200) okCount.incrementAndGet();
                    else if (r.getResponse().getStatus() == 409) conflictCount.incrementAndGet();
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

        assertThat(okCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("After conversion, notes, checklists, personal check-ins, and individual time entries stay strictly private from admin and member")
    void postConversionPrivacyForAdminAndMember() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-priv");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        // Seed private personal records BEFORE conversion
        UUID noteId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/notes").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Private Owner Diary\",\"bodyMarkdown\":\"secret\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        UUID clId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/checklists").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Private Owner Routine\",\"items\":[\"Reflect\"]}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        mockMvc.perform(post("/api/time-entries").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":60,\"note\":\"Owner only\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/me/workspace-settings").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dailyCheckinEnabled\":true}"))
                .andExpect(status().isOk());
        UUID checkinId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/check-ins/today/submit").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workCompleted\":\"My private personal check-in\"}"))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        // Convert to ORGANIZATION
        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Private Org", "CEO")))
                .andExpect(status().isOk());

        // Add ADMIN and MEMBER (lead)
        String adminEmail = "priv-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String memberEmail = "priv-lead-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        addMember(info.orgId(), adminEmail, MembershipRole.ADMIN);
        addMember(info.orgId(), memberEmail, MembershipRole.MANAGER);
        MockHttpSession adminSession = login(mockMvc, adminEmail, "StrongPassword99!");
        MockHttpSession leadSession = login(mockMvc, memberEmail, "StrongPassword99!");

        // Owner CAN still read their own personal check-in history (GET only)
        mockMvc.perform(get("/api/check-ins/history").session(info.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].workCompleted").value("My private personal check-in"));

        for (MockHttpSession other : List.of(adminSession, leadSession)) {
            // Notes private
            mockMvc.perform(get("/api/notes").session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
            mockMvc.perform(get("/api/notes/" + noteId).session(other)).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/search").param("q", "Private Owner Diary").session(other))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.counts.NOTES").value(0));

            // Checklists private
            mockMvc.perform(get("/api/checklists").session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
            mockMvc.perform(get("/api/checklists/" + clId).session(other)).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/search").param("q", "Private Owner Routine").session(other))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.counts.CHECKLISTS").value(0));

            // Personal check-in excluded from team daily updates and blocked on direct detail
            mockMvc.perform(get("/api/daily-updates").param("date", today.toString()).session(other))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            mockMvc.perform(get("/api/daily-updates/" + checkinId).session(other))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/check-ins/history").session(other))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));

            // Individual time entry details private to owner
            mockMvc.perform(get("/api/time-entries").param("view", "day").param("date", today.toString()).session(other))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalMinutes").value(0));
        }
    }

    @Test
    @DisplayName("After conversion, personal check-in is excluded from global search, overview counts, activity feed, and org daily-update workflow")
    void postConversionCheckinExcludedFromSearchOverviewActivityAndOrgWorkflow() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-ci-audit");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String secret = "Confidential Solo Checkin Phrase XYZ987";

        mockMvc.perform(put("/api/me/workspace-settings").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dailyCheckinEnabled\":true}"))
                .andExpect(status().isOk());
        UUID checkinId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/check-ins/today/submit").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workCompleted\":\"" + secret + "\"}"))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Checkin Audit Org", "Founder")))
                .andExpect(status().isOk());

        String adminEmail = "ci-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        addMember(info.orgId(), adminEmail, MembershipRole.ADMIN);
        MockHttpSession adminSession = login(mockMvc, adminEmail, "StrongPassword99!");

        for (MockHttpSession session : List.of(info.session(), adminSession)) {
            // Global search does not index or leak personal check-ins
            String searchBody = mockMvc.perform(get("/api/search").param("q", "XYZ987").session(session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(searchBody).doesNotContain(secret);

            // Activity feed does not emit or leak personal check-ins
            String activityBody = mockMvc.perform(get("/api/activity/data").session(session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(activityBody).doesNotContain(secret);
            assertThat(activityBody).doesNotContain("DAILY_UPDATE_POSTED");

            // Workspace & organization overview do not count or leak personal check-ins
            String wsBody = mockMvc.perform(get("/api/workspace/data").session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.desk.drafts").value(0))
                    .andReturn().getResponse().getContentAsString();
            assertThat(wsBody).doesNotContain(secret);

            String ovBody = mockMvc.perform(get("/api/overview/data").session(session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(ovBody).doesNotContain(secret);
        }

        // Org daily-update workflow for owner excludes personal check-in rows
        String todayOrg = mockMvc.perform(get("/api/daily-updates/today").session(info.session()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(todayOrg).doesNotContain(secret);

        mockMvc.perform(get("/api/daily-updates/my/today").session(info.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myTodayUpdates.length()").value(0));

        mockMvc.perform(get("/api/daily-updates/my/history").session(info.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updates.length()").value(0));

        // Direct author edit blocked (read-only history) and legacy org standup does not overwrite
        mockMvc.perform(put("/api/daily-updates/" + checkinId).session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"overwrite attempt\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/daily-updates").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"org standup same day\"}"))
                .andExpect(status().isConflict());

        // Owner still has read-only history untouched
        mockMvc.perform(get("/api/check-ins/history").session(info.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].workCompleted").value(secret));
    }

    @Test
    @DisplayName("After conversion, individual time entries stay owner-private while project aggregate totals may include them")
    void postConversionTimeEntryPrivacyAndProjectAggregate() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        SessionInfo info = registerPersonal(mockMvc, "conv-time-priv");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        UUID projectId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/projects").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Time Audit Project\",\"description\":\"desc\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("id").asText());

        UUID taskId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/tasks").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Timed Task\",\"projectId\":\"" + projectId + "\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("id").asText());

        UUID entryId = UUID.fromString(mapper.readTree(
                mockMvc.perform(post("/api/time-entries").session(info.session()).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":75,\"projectId\":\""
                                        + projectId + "\",\"taskId\":\"" + taskId + "\",\"note\":\"Owner private note 777\"}"))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        ).get("data").get("id").asText());

        mockMvc.perform(post("/api/organization/convert").session(info.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validConvertPayload("Time Audit Org", "Founder")))
                .andExpect(status().isOk());

        String adminEmail = "time-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String mgrEmail = "time-mgr-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        addMember(info.orgId(), adminEmail, MembershipRole.ADMIN);
        addMember(info.orgId(), mgrEmail, MembershipRole.MANAGER);
        MockHttpSession adminSession = login(mockMvc, adminEmail, "StrongPassword99!");
        MockHttpSession mgrSession = login(mockMvc, mgrEmail, "StrongPassword99!");

        // Owner sees own entry and note
        mockMvc.perform(get("/api/time-entries").param("view", "day").param("date", today.toString()).session(info.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMinutes").value(75))
                .andExpect(jsonPath("$.data.entries[0].note").value("Owner private note 777"));

        for (MockHttpSession other : List.of(adminSession, mgrSession)) {
            String dayBody = mockMvc.perform(get("/api/time-entries").param("view", "day").param("date", today.toString()).session(other))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalMinutes").value(0))
                    .andReturn().getResponse().getContentAsString();
            assertThat(dayBody).doesNotContain("Owner private note 777");

            mockMvc.perform(put("/api/time-entries/" + entryId).session(other).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"durationMinutes\":10}"))
                    .andExpect(status().isNotFound());

            mockMvc.perform(delete("/api/time-entries/" + entryId).session(other).with(csrf()))
                    .andExpect(status().isNotFound());

            String overviewTimeBody = mockMvc.perform(get("/api/me/overview/time").session(other))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalTrackedMinutes").value(0))
                    .andReturn().getResponse().getContentAsString();
            assertThat(overviewTimeBody).doesNotContain("Owner private note 777");
        }

        // Project-level aggregate total still preserves the 75 minutes
        int projectTotal = timeEntryRepository.findByOrganizationIdAndProjectIdOrderByEntryDateDescCreatedAtDesc(info.orgId(), projectId)
                .stream()
                .mapToInt(te -> te.getDurationMinutes() != null ? te.getDurationMinutes() : 0)
                .sum();
        assertThat(projectTotal).isEqualTo(75);
    }
}
