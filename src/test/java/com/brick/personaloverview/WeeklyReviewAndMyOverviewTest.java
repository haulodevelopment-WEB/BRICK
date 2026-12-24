package com.brick.personaloverview;

import com.brick.personaloverview.service.WeeklyReviewService;
import com.brick.testsupport.TestOrgCleanup;
import com.brick.time.service.ManualTimeEntryService;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class WeeklyReviewAndMyOverviewTest {

    @Autowired private WebApplicationContext context;
    @Autowired private WeeklyReviewService weeklyReviewService;
    @Autowired private ManualTimeEntryService timeEntryService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void resetClock() {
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
                                    "fullName": "WR User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "WR WS %s", "timezone": "%s" },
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

    @Test
    @DisplayName("ISO week parser handles Dec/Jan boundary (2025-W01 starts on 2024-12-30)")
    void parseIsoWeekHandlesDecJanBoundary() {
        LocalDate monday = WeeklyReviewService.parseIsoWeekMonday("2025-W01", LocalDate.of(2025, 1, 1));
        assertThat(monday).isEqualTo(LocalDate.of(2024, 12, 30));
    }

    @Test
    @DisplayName("ISO week parser rejects W53 on a 52-week year")
    void parseIsoWeekRejectsInvalidW53() {
        assertThatThrownBy(() -> WeeklyReviewService.parseIsoWeekMonday("2025-W53", LocalDate.of(2025, 1, 1)))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("Weekly review honors timezone week boundary including DST-like offset (America/New_York)")
    void weeklyReviewRespectsTimezoneWeekBoundary() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        // Sunday 2026-11-01 23:30 EST = Monday 2026-11-02 04:30 UTC (falls on DST fall-back weekend)
        MockHttpSession session = registerPersonal(mockMvc, "wr-tz", "America/New_York");
        weeklyReviewService.setClock(Clock.fixed(Instant.parse("2026-11-02T04:30:00Z"), ZoneOffset.UTC));

        mockMvc.perform(get("/api/me/overview/weekly-review").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.timezone").value("America/New_York"))
                // In America/New_York, 2026-11-02T04:30:00Z is Sunday 2026-11-01 23:30 EST -> week starts Mon 2026-10-26
                .andExpect(jsonPath("$.data.weekStart").value("2026-10-26"))
                .andExpect(jsonPath("$.data.weekEnd").value("2026-11-01"));
    }

    @Test
    @DisplayName("Weekly review aggregates completed tasks, hours, checklist runs, and dismiss flag")
    void weeklyReviewAggregatesAndDismisses() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "wr-agg", "UTC");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        // Create project + completed task + open task + checklist run + time entry
        MvcResult pRes = mockMvc.perform(post("/api/projects").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WR Proj\",\"description\":\"d\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(pRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult tRes = mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ship WR\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID doneTaskId = UUID.fromString(mapper.readTree(tRes.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(patch("/api/tasks/" + doneTaskId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Carried Over\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/time-entries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entryDate\":\"" + today + "\",\"durationMinutes\":90,\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated());

        MvcResult clRes = mockMvc.perform(post("/api/checklists").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Daily\",\"recurrence\":\"DAILY\",\"items\":[\"A\",\"B\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID clId = UUID.fromString(mapper.readTree(clRes.getResponse().getContentAsString()).get("data").get("id").asText());
        UUID itemA = UUID.fromString(mapper.readTree(clRes.getResponse().getContentAsString()).get("data").get("items").get(0).get("id").asText());
        mockMvc.perform(put("/api/checklists/" + clId + "/items/" + itemA).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"done\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/checklists/" + clId + "/reset").session(session).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/me/overview/weekly-review").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedTasksCount").value(1))
                .andExpect(jsonPath("$.data.totalLoggedMinutes").value(90))
                .andExpect(jsonPath("$.data.carriedOverTasks.length()").value(1))
                .andExpect(jsonPath("$.data.checklistCompletion.completionPercent").value(50));

        mockMvc.perform(post("/api/me/overview/weekly-review/dismiss").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dismissed").value(true));

        mockMvc.perform(get("/api/me/overview/personal-stats").param("period", "30d").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasksCompleted").value(1))
                .andExpect(jsonPath("$.data.totalLoggedMinutes").value(90));
    }
}
