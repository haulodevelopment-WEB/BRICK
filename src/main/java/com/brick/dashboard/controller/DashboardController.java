package com.brick.dashboard.controller;

import com.brick.common.response.ApiResponse;
import com.brick.dashboard.dto.DashboardDataDto;
import com.brick.dashboard.dto.MoveTaskRequestDto;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.dashboard.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/data")
    public ResponseEntity<DashboardDataDto> getDashboardData(
            @RequestParam(value = "scope", defaultValue = "MY") String scope) {
        return ResponseEntity.ok(dashboardService.getDashboardData(scope));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboardSummary() {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.getDashboardSummary()));
    }

    @PatchMapping("/tasks/{id}/toggle")
    public ResponseEntity<PriorityTaskDto> toggleTask(@PathVariable String id) {
        PriorityTaskDto toggled = dashboardService.toggleTask(id);
        if (toggled == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toggled);
    }

    @PatchMapping("/tasks/{id}/status")
    public ResponseEntity<PriorityTaskDto> updateTaskStatus(
            @PathVariable String id,
            @RequestBody Map<String, String> payload) {
        String status = payload != null ? payload.get("status") : null;
        return ResponseEntity.ok(dashboardService.updateTaskStatus(id, status));
    }

    @PatchMapping("/projects/{id}/status")
    public ResponseEntity<Map<String, Object>> updateProjectStatus(
            @PathVariable String id,
            @RequestBody Map<String, String> payload) {
        String status = payload != null ? payload.get("status") : null;
        return ResponseEntity.ok(dashboardService.updateProjectStatus(id, status));
    }

    @PatchMapping("/tasks/{id}/move")
    public ResponseEntity<PriorityTaskDto> moveTask(
            @PathVariable String id,
            @RequestBody MoveTaskRequestDto request) {
        PriorityTaskDto moved = dashboardService.moveTask(id, request);
        if (moved == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(moved);
    }

    @PostMapping("/tasks")
    public ResponseEntity<PriorityTaskDto> addTask(@RequestBody Map<String, String> payload) {
        String column = payload.getOrDefault("column", "NOW");
        String title = payload.get("title");
        String tag = payload.getOrDefault("tag", "General");
        String projectId = payload.get("projectId");
        return ResponseEntity.ok(dashboardService.addTask(column, title, tag, projectId));
    }

    @PostMapping("/weekly-review/dismiss")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dismissWeeklyReviewPrompt() {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.dismissWeeklyReviewPrompt()));
    }
}
