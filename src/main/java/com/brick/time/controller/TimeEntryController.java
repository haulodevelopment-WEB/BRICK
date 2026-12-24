package com.brick.time.controller;

import com.brick.common.response.ApiResponse;
import com.brick.time.dto.TimeEntryDtos.*;
import com.brick.time.service.ManualTimeEntryService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/time-entries")
@RequiredArgsConstructor
public class TimeEntryController {

    private final ManualTimeEntryService timeEntryService;

    @GetMapping
    public ResponseEntity<ApiResponse<TimeLogSummaryResponse>> getSummary(
            @RequestParam(value = "view", defaultValue = "day") String view,
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(ApiResponse.success(timeEntryService.getSummary(view, date)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TimeEntryResponse>> create(@RequestBody SaveTimeEntryRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Time entry logged", timeEntryService.create(req)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<TimeEntryResponse>> update(
            @PathVariable("id") UUID id,
            @RequestBody SaveTimeEntryRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.success("Time entry updated", timeEntryService.update(id, req)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        timeEntryService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
