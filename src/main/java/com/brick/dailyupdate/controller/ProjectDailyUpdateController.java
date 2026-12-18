package com.brick.dailyupdate.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto;
import com.brick.dailyupdate.dto.DailyUpdateResponseDto;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.BlockerDto;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.ProjectDailyUpdatesOverviewDto;
import com.brick.dailyupdate.service.DailyUpdateWorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/daily-updates")
@RequiredArgsConstructor
public class ProjectDailyUpdateController {

    private final DailyUpdateWorkflowService workflowService;

    @GetMapping
    public ResponseEntity<ProjectDailyUpdatesOverviewDto> getProjectDailyUpdates(
            @PathVariable("projectId") String projectId,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "status", required = false) String status) {
        return ResponseEntity.ok(workflowService.getProjectDailyUpdatesOverview(
                parseUuid(projectId, "Project ID"), date, status));
    }

    @PostMapping
    public ResponseEntity<DailyUpdateResponseDto> createOrSaveProjectUpdate(
            @PathVariable("projectId") String projectId,
            @RequestBody DailyUpdateRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workflowService.saveOrCreateProjectUpdate(parseUuid(projectId, "Project ID"), request));
    }

    @GetMapping("/blockers")
    public ResponseEntity<List<BlockerDto>> getProjectBlockers(@PathVariable("projectId") String projectId) {
        return ResponseEntity.ok(workflowService.getProjectBlockers(parseUuid(projectId, "Project ID")));
    }

    private UUID parseUuid(String raw, String field) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid " + field + " format");
        }
    }
}
