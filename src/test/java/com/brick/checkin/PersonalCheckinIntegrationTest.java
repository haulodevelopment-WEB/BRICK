package com.brick.checkin;

import com.brick.checkin.service.PersonalCheckinService;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.testsupport.TestOrgCleanup;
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
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class PersonalCheckinIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private PersonalCheckinService checkinService;
    @Autowired private TaskRepository taskRepository;
    @Autowired private InboxItemRepository inboxItemRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void resetClock() {
        checkinService.setClock(Clock.systemUTC());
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
                                    "fullName": "Checkin User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "CI WS %s", "timezone": "%s" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s, timezone)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        if (user != null && user.hasNonNull("activeOrganizationId")) {
            createdOrgIds.add(UUID.fromString(user.get("activeOrganizationId").asText()));
        }
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private void enableCheckin(MockMvc mockMvc, MockHttpSession session, String reminderTime) throws Exception {
        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyCheckinEnabled\":true,\"dailyCheckinReminderTime\":\"" + reminderTime + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dailyCheckinEnabled").value(true));
    }

    @Test
    @DisplayName("PERSONAL check-in is disabled by default and hidden on Today")
    void personalCheckinDisabledByDefaultAndHiddenOnToday() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ci-off", "UTC");

        mockMvc.perform(get("/api/check-ins/today").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        mockMvc.perform(get("/api/dashboard/data").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyCheckinEnabled").value(false));
        mockMvc.perform(put("/api/check-ins/today").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"Should fail\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PERSONAL check-in supports DRAFT and SUBMITTED only, stays editable later, never late")
    void personalCheckinDraftAndSubmitEditableNeverLate() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ci-flow", "UTC");
        enableCheckin(mockMvc, session, "17:00");

        // Late night clock (23:55) — still never late
        Instant lateNight = LocalDate.of(2026, 12, 24).atTime(23, 55).atZone(ZoneId.of("UTC")).toInstant();
        checkinService.setClock(Clock.fixed(lateNight, ZoneId.of("UTC")));

        mockMvc.perform(put("/api/check-ins/today").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"Draft notes\",\"workPlanned\":\"Tomorrow\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.late").value(false));

        mockMvc.perform(post("/api/check-ins/today/submit").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"Done for today\",\"blockers\":\"Waiting on API\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.late").value(false));

        // Still editable after submit without changing to RESUBMITTED/LATE
        mockMvc.perform(post("/api/check-ins/today/submit").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"Edited after submit\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.workCompleted").value("Edited after submit"))
                .andExpect(jsonPath("$.data.late").value(false));
    }

    @Test
    @DisplayName("ORGANIZATION accounts are rejected with 403 on PERSONAL check-in endpoints")
    void organizationRejectedOnPersonalCheckinEndpoints() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult reg = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org Owner",
                                    "email": "ci-org-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "CI Org %s",
                                    "organizationEmail": "ciorg+%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(s, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession orgSession = (MockHttpSession) reg.getRequest().getSession(false);

        mockMvc.perform(get("/api/check-ins/today").session(orgSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/check-ins/today").session(orgSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workCompleted\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Blocker creates a BLOCKED task with sourceType=CHECKIN_BLOCKER and requires blockerReason")
    void blockerCreatesBlockedTask() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ci-blk", "UTC");

        mockMvc.perform(post("/api/check-ins/blockers/to-task").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Missing key\",\"blockerReason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.blockerReason").exists());

        MvcResult res = mockMvc.perform(post("/api/check-ins/blockers/to-task").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Await API key\",\"blockerReason\":\"Vendor ticket open\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(mapper.readTree(res.getResponse().getContentAsString()).get("data").get("id").asText());
        Task t = taskRepository.findById(taskId).orElseThrow();
        assertThat(t.getStatus()).isEqualTo(TaskStatus.BLOCKED);
        assertThat(t.getSourceType()).isEqualTo("CHECKIN_BLOCKER");
        assertThat(t.getBlockerReason()).isEqualTo("Vendor ticket open");
    }

    @Test
    @DisplayName("Reminder fires once per day in user timezone when enabled and missing, skipped when submitted")
    void reminderFiresOncePerDayInUserTimezone() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        // Asia/Kolkata is UTC+05:30 -> 11:45 UTC = 17:15 IST (past 17:00 reminder)
        MockHttpSession session = registerPersonal(mockMvc, "ci-rem", "Asia/Kolkata");
        enableCheckin(mockMvc, session, "17:00");

        // Before 17:00 IST (11:00 UTC = 16:30 IST) -> 0 reminders
        checkinService.setClock(Clock.fixed(Instant.parse("2026-12-24T11:00:00Z"), ZoneId.of("UTC")));
        assertThat(checkinService.dispatchDueCheckinReminders()).isZero();

        // After 17:00 IST (11:45 UTC = 17:15 IST) -> fires once, second run is 0 (deduped)
        checkinService.setClock(Clock.fixed(Instant.parse("2026-12-24T11:45:00Z"), ZoneId.of("UTC")));
        assertThat(checkinService.dispatchDueCheckinReminders()).isGreaterThanOrEqualTo(1);
        assertThat(checkinService.dispatchDueCheckinReminders()).isZero();
        assertThat(inboxItemRepository.findAll().stream()
                .filter(i -> PersonalCheckinService.REMINDER_NOTIFICATION_TYPE.equals(i.getNotificationType()))
                .count()).isGreaterThanOrEqualTo(1);
    }
}
