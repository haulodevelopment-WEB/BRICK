package com.brick.checkin.controller;

import com.brick.checkin.dto.PersonalCheckinDtos.*;
import com.brick.checkin.service.PersonalCheckinService;
import com.brick.common.response.ApiResponse;
import com.brick.dashboard.dto.PriorityTaskDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/check-ins")
@RequiredArgsConstructor
public class PersonalCheckinController {

    private final PersonalCheckinService checkinService;

    @GetMapping("/today")
    public ResponseEntity<ApiResponse<PersonalCheckinTodayResponse>> getToday() {
        return ResponseEntity.ok(ApiResponse.success(checkinService.getToday()));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<java.util.List<PersonalCheckinEntryDto>>> getHistory() {
        return ResponseEntity.ok(ApiResponse.success(checkinService.getOwnerCheckinHistory()));
    }

    @PutMapping("/today")
    public ResponseEntity<ApiResponse<PersonalCheckinEntryDto>> saveDraft(@RequestBody SavePersonalCheckinRequest req) {
        return ResponseEntity.ok(ApiResponse.success("Check-in saved", checkinService.saveDraft(req)));
    }

    @PostMapping("/today/submit")
    public ResponseEntity<ApiResponse<PersonalCheckinEntryDto>> submit(@RequestBody SavePersonalCheckinRequest req) {
        return ResponseEntity.ok(ApiResponse.success("Check-in submitted", checkinService.submit(req)));
    }

    @PostMapping("/blockers/to-task")
    public ResponseEntity<ApiResponse<PriorityTaskDto>> blockerToTask(@RequestBody CheckinBlockerToTaskRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Blocked task created", checkinService.createBlockedTaskFromBlocker(req)));
    }
}
