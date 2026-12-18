package com.brick.project.health;

import com.brick.project.health.dto.ProjectHealthFactorDto;
import com.brick.project.health.dto.ProjectHealthHistoryDto;
import com.brick.project.health.dto.ProjectHealthResponseDto;
import com.brick.project.health.dto.ProjectHealthRiskDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{id}/health")
@RequiredArgsConstructor
public class ProjectHealthController {

    private final ProjectHealthService projectHealthService;

    @GetMapping
    public ResponseEntity<ProjectHealthResponseDto> getHealth(@PathVariable UUID id) {
        return ResponseEntity.ok(projectHealthService.getProjectHealth(id));
    }

    @GetMapping("/history")
    public ResponseEntity<List<ProjectHealthHistoryDto>> getHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(projectHealthService.getProjectHealthHistory(id));
    }

    @GetMapping("/risks")
    public ResponseEntity<List<ProjectHealthRiskDto>> getRisks(@PathVariable UUID id) {
        return ResponseEntity.ok(projectHealthService.getProjectHealthRisks(id));
    }

    @GetMapping("/factors")
    public ResponseEntity<List<ProjectHealthFactorDto>> getFactors(@PathVariable UUID id) {
        return ResponseEntity.ok(projectHealthService.getProjectHealthFactors(id));
    }

    @PostMapping("/recalculate")
    public ResponseEntity<ProjectHealthResponseDto> recalculate(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(projectHealthService.recalculateProjectHealth(id, reason));
    }
}
