package com.brick.task;

import com.brick.inbox.service.DeadlineReminderService;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.health.ProjectHealthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class NullProjectSmokeTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private DeadlineReminderService deadlineReminderService;
    @Autowired private ProjectHealthService projectHealthService;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("Null-project task smoke test: dashboard, search, calendar, inbox, deadline reminders, personal overview, activity, and health recalc all succeed")
    void testNullProjectTaskSmokeTest() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "noproj-" + suffix + "@example.com";
        String wsName = "NoProj WS " + suffix;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Null Project User",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": {
                                    "name": "%s",
                                    "timezone": "UTC"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(email, wsName)))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);
        assertThat(session).isNotNull();

        // Create a project in the workspace to verify health recalculation with a coexisting null-project task
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sibling Health Project\",\"description\":\"Health smoke project\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());

        // Create a task WITHOUT a project (projectId omitted -> NULL)
        mockMvc.perform(post("/api/tasks")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Standalone personal errand",
                                  "description": "No project linked",
                                  "column": "NOW",
                                  "dueDate": "%s"
                                }
                                """.formatted(LocalDate.now().plusDays(1))))
                .andExpect(status().isCreated());

        // Exercise all downstream endpoints
        mockMvc.perform(get("/api/dashboard/data").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/search").param("q", "errand").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/calendar/data").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/inbox").param("tab", "ALL").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/activity/data").session(session)).andExpect(status().isOk());

        // Run deadline reminders & health recalculation without NPE
        Organization org = organizationRepository.findByName(wsName).orElseThrow();
        deadlineReminderService.processDueReminders(org.getId());
        projectHealthService.recalculateInternal(projectId, "null-project smoke test");
    }
}
