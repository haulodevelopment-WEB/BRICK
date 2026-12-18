package com.brick.profile.overview.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.overview.dto.*;
import com.brick.profile.overview.dto.PersonalOverviewDTO.UpcomingWorkloadDto;
import com.brick.profile.overview.dto.ProjectStatisticsDTO.CompletedProjectRecordDto;
import com.brick.profile.overview.dto.TaskStatisticsDTO.CompletedTaskRecordDto;
import com.brick.profile.overview.dto.TimeStatisticsDTO.CreateTimeEntryRequest;
import com.brick.profile.overview.dto.TimeStatisticsDTO.TimeEntryItemDto;
import com.brick.profile.overview.dto.TimeStatisticsDTO.TimesheetItemDto;
import com.brick.profile.overview.service.PersonalOverviewService;
import com.brick.profile.overview.service.TimeStatisticsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/me/overview")
@RequiredArgsConstructor
public class PersonalOverviewController {

    private final PersonalOverviewService personalOverviewService;
    private final TimeStatisticsService timeStatisticsService;

    @GetMapping("/personal")
    public ResponseEntity<ApiResponse<PersonalOverviewDTO>> getPersonalOverview(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getPersonalOverview(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/projects")
    public ResponseEntity<ApiResponse<ProjectStatisticsDTO>> getProjectStatistics(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getProjectStatistics(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/tasks")
    public ResponseEntity<ApiResponse<TaskStatisticsDTO>> getTaskStatistics(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getTaskStatistics(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/time")
    public ResponseEntity<ApiResponse<TimeStatisticsDTO>> getTimeStatistics(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getTimeStatistics(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/trends")
    public ResponseEntity<ApiResponse<PerformanceTrendDTO>> getTrends(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getTrends(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/completed-projects")
    public ResponseEntity<ApiResponse<List<CompletedProjectRecordDto>>> getCompletedProjects(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getCompletedProjects(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/completed-tasks")
    public ResponseEntity<ApiResponse<List<CompletedTaskRecordDto>>> getCompletedTasks(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean billable) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getCompletedTasks(period, from, to, projectId, priority, status, billable)));
    }

    @GetMapping("/workload")
    public ResponseEntity<ApiResponse<UpcomingWorkloadDto>> getUpcomingWorkload(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String priority) {
        return ResponseEntity.ok(ApiResponse.success(
                personalOverviewService.getUpcomingWorkload(projectId, priority)));
    }

    @PostMapping("/time-entries")
    public ResponseEntity<ApiResponse<TimeEntryItemDto>> logTimeEntry(
            @Valid @RequestBody CreateTimeEntryRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Time entry logged", timeStatisticsService.logTimeEntry(request)));
    }

    @PostMapping("/timesheets/{id}/approve")
    public ResponseEntity<ApiResponse<TimesheetItemDto>> approveTimesheet(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Timesheet approved", timeStatisticsService.approveTimesheet(id)));
    }
}
