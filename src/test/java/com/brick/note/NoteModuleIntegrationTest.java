package com.brick.note;

import com.brick.checklist.service.ChecklistService;
import com.brick.common.scheduler.PersonalWorkspaceMaintenanceScheduler;
import com.brick.note.entity.Note;
import com.brick.note.repository.NoteRepository;
import com.brick.note.service.NoteService;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.repository.ProjectRepository;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class NoteModuleIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private NoteRepository noteRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NoteService noteService;
    @Autowired private ChecklistService checklistService;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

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
                                    "fullName": "Notes User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "Notes WS %s", "timezone": "UTC" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s)))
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
    @DisplayName("Notes CRUD, title derivation, validation (100KB, control chars, 10 tags), optimistic 409 conflict, trash/restore, purge, and convert-to-task")
    void testFullNoteLifecycle() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "note-life");

        // Create note with blank title -> derived from first non-empty line
        MvcResult createRes = mockMvc.perform(post("/api/notes")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "",
                                  "bodyMarkdown": "# Weekly Ideas\\n- [ ] Ship Phase 2\\n- Draft roadmap",
                                  "tags": ["Work", "  PLANNING ", "work"],
                                  "pinned": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Weekly Ideas"))
                .andExpect(jsonPath("$.data.tags[0]").value("planning"))
                .andExpect(jsonPath("$.data.tags[1]").value("work"))
                .andReturn();
        JsonNode created = mapper.readTree(createRes.getResponse().getContentAsString()).get("data");
        UUID noteId = UUID.fromString(created.get("id").asText());
        long v0 = created.get("version").asLong();

        // Validation: control char rejected
        mockMvc.perform(post("/api/notes")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bodyMarkdown\":\"bad\\u0007bell\"}"))
                .andExpect(status().isBadRequest());

        // Validation: > 100 KB body rejected
        String huge = "a".repeat(102_401);
        mockMvc.perform(post("/api/notes")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bodyMarkdown\":\"" + huge + "\"}"))
                .andExpect(status().isBadRequest());

        // Validation: > 10 distinct tags rejected
        mockMvc.perform(post("/api/notes")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tags\":[\"t1\",\"t2\",\"t3\",\"t4\",\"t5\",\"t6\",\"t7\",\"t8\",\"t9\",\"t10\",\"t11\"]}"))
                .andExpect(status().isBadRequest());

        // Update succeeds with expectedVersion = v0 -> bumps version
        MvcResult updRes = mockMvc.perform(put("/api/notes/" + noteId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bodyMarkdown\":\"Updated body\",\"expectedVersion\":" + v0 + "}"))
                .andExpect(status().isOk())
                .andReturn();
        long v1 = mapper.readTree(updRes.getResponse().getContentAsString()).get("data").get("version").asLong();
        assertThat(v1).isGreaterThan(v0);

        // Stale expectedVersion = v0 triggers 409 with latest payload
        mockMvc.perform(put("/api/notes/" + noteId)
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bodyMarkdown\":\"Stale overwrite\",\"expectedVersion\":" + v0 + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.latest.bodyMarkdown").value("Updated body"));

        // Convert line to task -> sourceType = NOTE_LINE, sourceId = noteId
        MvcResult taskRes = mockMvc.perform(post("/api/notes/" + noteId + "/convert-to-task")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"line\":\"- [ ] Ship Phase 2\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Ship Phase 2"))
                .andReturn();
        UUID taskId = UUID.fromString(mapper.readTree(taskRes.getResponse().getContentAsString()).get("data").get("id").asText());
        Task converted = taskRepository.findById(taskId).orElseThrow();
        assertThat(converted.getSourceType()).isEqualTo("NOTE_LINE");
        assertThat(converted.getSourceId()).isEqualTo(noteId);

        // Ctrl+K search finds active note
        mockMvc.perform(get("/api/search").param("q", "Weekly Ideas").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.NOTES").value(1));

        // Soft delete -> hidden from list and search, visible in trash
        mockMvc.perform(delete("/api/notes/" + noteId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notes").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/search").param("q", "Weekly Ideas").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.NOTES").value(0));
        mockMvc.perform(get("/api/notes").param("trash", "true").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(noteId.toString()));

        // Restore brings it back
        mockMvc.perform(post("/api/notes/" + noteId + "/restore").session(session).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/notes/" + noteId).session(session))
                .andExpect(status().isOk());

        // 30-day purge scheduler removes only notes trashed > 30 days ago and is idempotent
        Note oldTrashed = noteRepository.findById(noteId).orElseThrow();
        oldTrashed.setDeletedAt(Instant.now().minus(31, ChronoUnit.DAYS));
        noteRepository.saveAndFlush(oldTrashed);

        PersonalWorkspaceMaintenanceScheduler maintenanceScheduler = new PersonalWorkspaceMaintenanceScheduler(noteService, checklistService);
        assertThat(maintenanceScheduler.purgeExpiredTrash()).isGreaterThanOrEqualTo(1);
        assertThat(noteRepository.findById(noteId)).isEmpty();
        assertThat(maintenanceScheduler.purgeExpiredTrash()).isZero();
    }

    @Test
    @DisplayName("Notes stay strictly owner-private inside ORGANIZATION workspaces and search (simulating post-conversion) and survive project delete")
    void testOwnerIsolationAndProjectDelete() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        String s = UUID.randomUUID().toString().substring(0, 8);
        String ownerEmail = "note-owner-" + s + "@example.com";
        String memberEmail = "note-member-" + s + "@example.com";
        String orgName = "Notes Org " + s;

        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org Note Owner",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "%s",
                                    "organizationEmail": "notes+%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(ownerEmail, orgName, s)))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession ownerSession = (MockHttpSession) regRes.getRequest().getSession(false);

        Organization org = organizationRepository.findByName(orgName).orElseThrow();
        User member = userRepository.save(User.builder()
                .fullName("Second User")
                .email(memberEmail)
                .passwordHash(passwordEncoder.encode("StrongPassword99!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(member)
                .role(MembershipRole.ADMIN)
                .status(MembershipStatus.ACTIVE)
                .build());
        MockHttpSession memberSession = login(mockMvc, memberEmail, "StrongPassword99!");

        // Owner creates a linked project & a private note
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Linked Note Proj\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult noteRes = mockMvc.perform(post("/api/notes")
                        .session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Top Secret Owner Note\",\"bodyMarkdown\":\"Private diary\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID noteId = UUID.fromString(mapper.readTree(noteRes.getResponse().getContentAsString()).get("data").get("id").asText());

        // Another ADMIN in the same ORG cannot read, list, update, delete, or search owner's note
        mockMvc.perform(get("/api/notes").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/notes/" + noteId).session(memberSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/notes/" + noteId).session(memberSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bodyMarkdown\":\"hacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/notes/" + noteId).session(memberSession).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/search").param("q", "Top Secret").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.NOTES").value(0));

        // Deleting project clears link on note (ON DELETE SET NULL) while preserving the note
        jdbcTemplate.update("UPDATE activity_events SET project_id = NULL WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_members WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_team_assignments WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_status_history WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_health_history WHERE project_id = ?", projectId);
        jdbcTemplate.update("DELETE FROM project_milestones WHERE project_id = ?", projectId);
        projectRepository.deleteById(projectId);
        projectRepository.flush();
        Note stillHere = noteRepository.findById(noteId).orElseThrow();
        assertThat(stillHere.getProject()).isNull();
        assertThat(stillHere.getTitle()).isEqualTo("Top Secret Owner Note");
    }
}
