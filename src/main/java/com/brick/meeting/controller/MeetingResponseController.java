package com.brick.meeting.controller;

import com.brick.meeting.dto.*;
import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.service.MeetingResponseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/meetings/{meetingId}")
@RequiredArgsConstructor
public class MeetingResponseController {

    private final MeetingResponseService responseService;

    @PostMapping("/accept")
    public ResponseEntity<MeetingParticipantDto> accept(
            @PathVariable UUID meetingId,
            @RequestBody(required = false) MeetingResponseActionRequestDto req) {
        return ResponseEntity.ok(responseService.respondToMeeting(meetingId, ParticipantResponseStatus.ACCEPTED, req));
    }

    @PostMapping("/reject")
    public ResponseEntity<MeetingParticipantDto> reject(
            @PathVariable UUID meetingId,
            @RequestBody(required = false) MeetingResponseActionRequestDto req) {
        return ResponseEntity.ok(responseService.respondToMeeting(meetingId, ParticipantResponseStatus.REJECTED, req));
    }

    @PostMapping("/tentative")
    public ResponseEntity<MeetingParticipantDto> tentative(
            @PathVariable UUID meetingId,
            @RequestBody(required = false) MeetingResponseActionRequestDto req) {
        return ResponseEntity.ok(responseService.respondToMeeting(meetingId, ParticipantResponseStatus.TENTATIVE, req));
    }

    @GetMapping("/responses")
    public ResponseEntity<MeetingResponseSummaryDto> getResponseSummary(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(responseService.getResponseSummary(meetingId));
    }

    @PostMapping("/remind-pending")
    public ResponseEntity<Map<String, Object>> remindPending(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(responseService.remindPendingAttendees(meetingId));
    }

    @PostMapping("/participants")
    public ResponseEntity<MeetingResponseSummaryDto> addParticipants(
            @PathVariable UUID meetingId,
            @RequestBody AddMeetingParticipantsRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(responseService.addParticipants(meetingId, req));
    }

    @DeleteMapping("/participants/{userId}")
    public ResponseEntity<MeetingResponseSummaryDto> removeParticipant(
            @PathVariable UUID meetingId,
            @PathVariable UUID userId,
            @RequestParam(name = "reason", required = false) String reason) {
        return ResponseEntity.ok(responseService.removeParticipant(meetingId, userId, reason));
    }

    @PostMapping("/reschedule-requests")
    public ResponseEntity<MeetingRescheduleRequestDto> createRescheduleRequest(
            @PathVariable UUID meetingId,
            @RequestBody CreateRescheduleRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(responseService.createRescheduleRequest(meetingId, req));
    }

    @PostMapping("/reschedule-requests/{rescheduleId}/review")
    public ResponseEntity<MeetingDetailDto> reviewRescheduleRequest(
            @PathVariable UUID meetingId,
            @PathVariable UUID rescheduleId,
            @RequestBody ReviewRescheduleRequestDto req) {
        return ResponseEntity.ok(responseService.reviewRescheduleRequest(meetingId, rescheduleId, req));
    }
}
