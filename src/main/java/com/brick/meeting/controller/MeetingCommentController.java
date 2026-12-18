package com.brick.meeting.controller;

import com.brick.meeting.dto.CreateMeetingCommentRequestDto;
import com.brick.meeting.dto.MeetingCommentDto;
import com.brick.meeting.dto.UpdateMeetingCommentRequestDto;
import com.brick.meeting.service.MeetingCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/meetings/{meetingId}/comments")
@RequiredArgsConstructor
public class MeetingCommentController {

    private final MeetingCommentService commentService;

    @GetMapping
    public ResponseEntity<List<MeetingCommentDto>> listComments(
            @PathVariable UUID meetingId,
            @RequestParam(name = "type", defaultValue = "ALL") String type) {
        return ResponseEntity.ok(commentService.listComments(meetingId, type));
    }

    @PostMapping
    public ResponseEntity<MeetingCommentDto> createComment(
            @PathVariable UUID meetingId,
            @RequestBody CreateMeetingCommentRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.createComment(meetingId, null, req));
    }

    @PostMapping("/{commentId}/replies")
    public ResponseEntity<MeetingCommentDto> replyToComment(
            @PathVariable UUID meetingId,
            @PathVariable UUID commentId,
            @RequestBody CreateMeetingCommentRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.createComment(meetingId, commentId, req));
    }

    @PutMapping("/{commentId}")
    public ResponseEntity<MeetingCommentDto> updateComment(
            @PathVariable UUID meetingId,
            @PathVariable UUID commentId,
            @RequestBody UpdateMeetingCommentRequestDto req) {
        return ResponseEntity.ok(commentService.updateComment(meetingId, commentId, req));
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<Map<String, Object>> deleteComment(
            @PathVariable UUID meetingId,
            @PathVariable UUID commentId) {
        commentService.softDeleteComment(meetingId, commentId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Comment deleted"));
    }
}
