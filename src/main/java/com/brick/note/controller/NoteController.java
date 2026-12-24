package com.brick.note.controller;

import com.brick.common.response.ApiResponse;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.note.dto.NoteDtos.*;
import com.brick.note.service.NoteConflictException;
import com.brick.note.service.NoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notes")
@RequiredArgsConstructor
public class NoteController {

    private final NoteService noteService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<NoteResponse>>> listNotes(
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "tag", required = false) String tag,
            @RequestParam(value = "projectId", required = false) UUID projectId,
            @RequestParam(value = "taskId", required = false) UUID taskId,
            @RequestParam(value = "pinned", required = false) Boolean pinned,
            @RequestParam(value = "archived", required = false) Boolean archived,
            @RequestParam(value = "trash", required = false) Boolean trash
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                noteService.listNotes(q, tag, projectId, taskId, pinned, archived, trash)));
    }

    @GetMapping("/tags")
    public ResponseEntity<ApiResponse<List<String>>> listTags() {
        return ResponseEntity.ok(ApiResponse.success(noteService.listTags()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<NoteResponse>> createNote(@RequestBody CreateNoteRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Note created", noteService.createNote(req)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<NoteResponse>> getNote(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success(noteService.getNote(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<NoteResponse>> updateNote(
            @PathVariable("id") UUID id,
            @RequestBody UpdateNoteRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.success("Note updated", noteService.updateNote(id, req)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNote(@PathVariable("id") UUID id) {
        noteService.deleteNote(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<ApiResponse<NoteResponse>> restoreNote(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Note restored", noteService.restoreNote(id)));
    }

    @PostMapping("/{id}/convert-to-task")
    public ResponseEntity<ApiResponse<PriorityTaskDto>> convertLineToTask(
            @PathVariable("id") UUID id,
            @RequestBody ConvertNoteLineToTaskRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Task created from note line", noteService.convertLineToTask(id, req)));
    }

    @ExceptionHandler(NoteConflictException.class)
    public ResponseEntity<Map<String, Object>> handleNoteConflict(NoteConflictException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", ex.getMessage());
        body.put("latest", ex.getLatest());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }
}
