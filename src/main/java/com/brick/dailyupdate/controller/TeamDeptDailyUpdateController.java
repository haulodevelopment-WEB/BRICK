package com.brick.dailyupdate.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.TeamOrDeptSummaryDto;
import com.brick.dailyupdate.service.DailyUpdateWorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TeamDeptDailyUpdateController {

    private final DailyUpdateWorkflowService workflowService;

    @GetMapping("/teams/{teamId}/daily-updates/summary")
    public ResponseEntity<TeamOrDeptSummaryDto> getTeamDailyUpdatesSummary(
            @PathVariable("teamId") String teamId,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(workflowService.getTeamSummary(parseUuid(teamId, "Team ID"), date));
    }

    @GetMapping("/departments/{departmentId}/daily-updates/summary")
    public ResponseEntity<TeamOrDeptSummaryDto> getDepartmentDailyUpdatesSummary(
            @PathVariable("departmentId") String departmentId,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(workflowService.getDepartmentSummary(parseUuid(departmentId, "Department ID"), date));
    }

    private UUID parseUuid(String raw, String field) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid " + field + " format");
        }
    }
}
