package com.brick.note.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.note.dto.NoteDtos.*;
import com.brick.note.entity.Note;
import com.brick.note.repository.NoteRepository;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.dto.CreateTaskRequestDto;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.task.service.TaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class NoteService {

    public static final int MAX_BODY_BYTES = 102_400; // 100 KB
    public static final int MAX_TITLE_LENGTH = 200;
    public static final int MAX_TAGS = 10;
    public static final int MAX_TAG_LENGTH = 40;

    private final NoteRepository noteRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TaskService taskService;
    private final OrganizationAccessService accessService;

    /**
     * Intentionally does NOT gate on account_type so notes stay reachable and strictly
     * owner-private after converting a PERSONAL workspace to an ORGANIZATION.
     */
    @Transactional(readOnly = true)
    public List<NoteResponse> listNotes(
            String q,
            String tag,
            UUID projectId,
            UUID taskId,
            Boolean pinned,
            Boolean archived,
            Boolean trash
    ) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID ownerId = ctx.user().getId();

        if (Boolean.TRUE.equals(trash)) {
            return noteRepository.findTrashedByOrgAndOwner(orgId, ownerId).stream()
                    .map(this::toResponse)
                    .toList();
        }

        String normQ = q != null ? q.trim().toLowerCase(Locale.ROOT) : "";
        String normTag = tag != null ? tag.trim().toLowerCase(Locale.ROOT) : "";

        return noteRepository.findActiveByOrgAndOwner(orgId, ownerId).stream()
                .filter(n -> pinned == null || n.isPinned() == pinned)
                .filter(n -> archived == null || n.isArchived() == archived)
                .filter(n -> projectId == null || (n.getProject() != null && projectId.equals(n.getProject().getId())))
                .filter(n -> taskId == null || (n.getTask() != null && taskId.equals(n.getTask().getId())))
                .filter(n -> normTag.isEmpty() || n.getTags().stream().anyMatch(t -> t.equalsIgnoreCase(normTag)))
                .filter(n -> normQ.isEmpty()
                        || n.getTitle().toLowerCase(Locale.ROOT).contains(normQ)
                        || (n.getBodyMarkdown() != null && n.getBodyMarkdown().toLowerCase(Locale.ROOT).contains(normQ))
                        || n.getTags().stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(normQ)))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public NoteResponse getNote(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Note note = requireOwnedNote(ctx, id);
        if (note.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Note not found: " + id);
        }
        return toResponse(note);
    }

    @Transactional(readOnly = true)
    public List<String> listTags() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return noteRepository.findDistinctTagsByOrgAndOwner(ctx.organization().getId(), ctx.user().getId());
    }

    @Transactional
    public NoteResponse createNote(CreateNoteRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req == null) {
            throw new BadRequestException("Note payload is required");
        }
        String body = req.getBodyMarkdown() != null ? req.getBodyMarkdown() : "";
        validateBody(body);
        String title = resolveTitle(req.getTitle(), body);
        Set<String> tags = validateAndNormalizeTags(req.getTags());
        String color = sanitizeColor(req.getColor());
        Project project = resolveVisibleProject(ctx, req.getProjectId());
        Task task = resolveVisibleTask(ctx, req.getTaskId());

        Note note = Note.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .owner(ctx.user())
                .title(title)
                .bodyMarkdown(body)
                .color(color)
                .pinned(Boolean.TRUE.equals(req.getPinned()))
                .archived(Boolean.TRUE.equals(req.getArchived()))
                .project(project)
                .task(task)
                .tags(tags)
                .build();

        return toResponse(noteRepository.saveAndFlush(note));
    }

    @Transactional
    public NoteResponse updateNote(UUID id, UpdateNoteRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req == null) {
            throw new BadRequestException("Note update payload is required");
        }
        Note note = requireOwnedNote(ctx, id);
        if (note.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Note is in trash. Restore it before editing.");
        }

        if (req.getExpectedVersion() != null && !Objects.equals(req.getExpectedVersion(), note.getVersion())) {
            throw new NoteConflictException(
                    "This note was updated in another tab. Choose whether to load the latest version or overwrite it.",
                    toResponse(note));
        }

        if (req.getBodyMarkdown() != null) {
            validateBody(req.getBodyMarkdown());
            note.setBodyMarkdown(req.getBodyMarkdown());
        }
        if (req.getTitle() != null) {
            note.setTitle(resolveTitle(req.getTitle(), note.getBodyMarkdown()));
        } else if (note.getTitle() == null || note.getTitle().isBlank()) {
            note.setTitle(resolveTitle(null, note.getBodyMarkdown()));
        }
        if (req.getColor() != null) {
            note.setColor(sanitizeColor(req.getColor()));
        }
        if (req.getPinned() != null) {
            note.setPinned(req.getPinned());
        }
        if (req.getArchived() != null) {
            note.setArchived(req.getArchived());
        }
        if (req.getTags() != null) {
            note.setTags(validateAndNormalizeTags(req.getTags()));
        }
        if (Boolean.TRUE.equals(req.getClearProject())) {
            note.setProject(null);
        } else if (req.getProjectId() != null) {
            note.setProject(resolveVisibleProject(ctx, req.getProjectId()));
        }
        if (Boolean.TRUE.equals(req.getClearTask())) {
            note.setTask(null);
        } else if (req.getTaskId() != null) {
            note.setTask(resolveVisibleTask(ctx, req.getTaskId()));
        }

        return toResponse(noteRepository.saveAndFlush(note));
    }

    @Transactional
    public void deleteNote(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Note note = requireOwnedNote(ctx, id);
        if (note.getDeletedAt() == null) {
            note.setDeletedAt(Instant.now());
            note.setPinned(false);
            noteRepository.save(note);
        }
    }

    @Transactional
    public NoteResponse restoreNote(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Note note = requireOwnedNote(ctx, id);
        if (note.getDeletedAt() != null) {
            note.setDeletedAt(null);
            note = noteRepository.saveAndFlush(note);
        }
        return toResponse(note);
    }

    @Transactional
    public PriorityTaskDto convertLineToTask(UUID id, ConvertNoteLineToTaskRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Note note = requireOwnedNote(ctx, id);
        if (note.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Note is in trash. Restore it first.");
        }
        String line = req != null && req.getLine() != null ? req.getLine().trim() : "";
        line = line.replaceFirst("^\\s*[-*+]\\s*(\\[[ xX]\\]\\s*)?", "").trim();
        if (line.isEmpty()) {
            throw new FieldValidationException("line", "Selected line text is required to convert to a task");
        }
        if (line.length() > 255) {
            line = line.substring(0, 255);
        }
        UUID projectId = (req != null && req.getProjectId() != null)
                ? req.getProjectId()
                : (note.getProject() != null ? note.getProject().getId() : null);

        CreateTaskRequestDto taskReq = CreateTaskRequestDto.builder()
                .title(line)
                .description("Converted from note: " + note.getTitle())
                .projectId(projectId)
                .dueDate(req != null ? req.getDueDate() : null)
                .priority(req != null ? req.getPriority() : null)
                .column(req != null ? req.getColumn() : null)
                .sourceType("NOTE_LINE")
                .sourceId(note.getId())
                .build();
        return taskService.createTask(taskReq);
    }

    @Transactional
    public int purgeDeletedOlderThan(Instant cutoff) {
        return noteRepository.deleteTrashedBefore(cutoff);
    }

    private Note requireOwnedNote(AccessContext ctx, UUID id) {
        return noteRepository.findByIdAndOrgAndOwner(id, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Note not found: " + id));
    }

    private void validateBody(String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BODY_BYTES) {
            throw new FieldValidationException("bodyMarkdown", "Note body exceeds maximum size of 100 KB");
        }
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') {
                throw new FieldValidationException("bodyMarkdown", "Note body contains unsupported control characters");
            }
            if (c == 0x7F) {
                throw new FieldValidationException("bodyMarkdown", "Note body contains unsupported control characters");
            }
        }
    }

    private String resolveTitle(String suppliedTitle, String body) {
        String candidate = suppliedTitle != null ? suppliedTitle.trim() : "";
        if (candidate.isEmpty() && body != null) {
            for (String rawLine : body.split("\\r?\\n")) {
                String cleaned = rawLine.replaceFirst("^#+\\s*", "").trim();
                if (!cleaned.isEmpty()) {
                    candidate = cleaned;
                    break;
                }
            }
        }
        if (candidate.isEmpty()) {
            candidate = "Untitled note";
        }
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new FieldValidationException("title", "Note title contains unsupported control characters");
            }
        }
        return candidate.length() > MAX_TITLE_LENGTH ? candidate.substring(0, MAX_TITLE_LENGTH) : candidate;
    }

    private Set<String> validateAndNormalizeTags(List<String> rawTags) {
        Set<String> result = new LinkedHashSet<>();
        if (rawTags == null) return result;
        for (String t : rawTags) {
            if (t == null) continue;
            String norm = t.trim().toLowerCase(Locale.ROOT);
            if (norm.isEmpty()) continue;
            if (norm.length() > MAX_TAG_LENGTH) {
                throw new FieldValidationException("tags", "Each tag must be at most " + MAX_TAG_LENGTH + " characters");
            }
            result.add(norm);
        }
        if (result.size() > MAX_TAGS) {
            throw new FieldValidationException("tags", "A note can have at most " + MAX_TAGS + " tags");
        }
        return result;
    }

    private String sanitizeColor(String color) {
        if (color == null || color.isBlank()) return null;
        String c = color.trim().toLowerCase(Locale.ROOT);
        if (c.length() > 24 || !c.matches("^[a-z0-9#\\-]+$")) {
            throw new FieldValidationException("color", "Invalid note color");
        }
        return c;
    }

    private Project resolveVisibleProject(AccessContext ctx, UUID projectId) {
        if (projectId == null) return null;
        Organization org = ctx.organization();
        Project p = projectRepository.findByIdAndOrganizationId(projectId, org.getId())
                .orElseThrow(() -> new FieldValidationException("projectId", "Linked project not found in this workspace"));
        if (!accessService.canViewProject(ctx, p)) {
            throw new ForbiddenException("You do not have access to the linked project");
        }
        return p;
    }

    private Task resolveVisibleTask(AccessContext ctx, UUID taskId) {
        if (taskId == null) return null;
        Task t = taskRepository.findById(taskId)
                .filter(x -> x.getOrganization() != null && x.getOrganization().getId().equals(ctx.organization().getId()))
                .orElseThrow(() -> new FieldValidationException("taskId", "Linked task not found in this workspace"));
        if (!accessService.canViewTask(ctx, t)) {
            throw new ForbiddenException("You do not have access to the linked task");
        }
        return t;
    }

    public NoteResponse toResponse(Note n) {
        List<String> tagList = new ArrayList<>(n.getTags());
        Collections.sort(tagList);
        return NoteResponse.builder()
                .id(n.getId())
                .title(n.getTitle())
                .bodyMarkdown(n.getBodyMarkdown())
                .color(n.getColor())
                .pinned(n.isPinned())
                .archived(n.isArchived())
                .projectId(n.getProject() != null ? n.getProject().getId() : null)
                .projectName(n.getProject() != null ? n.getProject().getName() : null)
                .taskId(n.getTask() != null ? n.getTask().getId() : null)
                .taskTitle(n.getTask() != null ? n.getTask().getTitle() : null)
                .tags(tagList)
                .version(n.getVersion())
                .deletedAt(n.getDeletedAt())
                .createdAt(n.getCreatedAt())
                .updatedAt(n.getUpdatedAt())
                .build();
    }
}
