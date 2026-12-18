package com.brick.overview.controller;

import com.brick.overview.dto.InsightsDataDto;
import com.brick.overview.dto.OverviewDataDto;
import com.brick.overview.service.OverviewService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OverviewController {

    private final OverviewService overviewService;

    @GetMapping("/overview/data")
    public ResponseEntity<OverviewDataDto> getOverviewData(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(overviewService.getOverviewData(range, from, to, teamId));
    }

    @PostMapping("/overview/decisions/{decisionId}/action")
    public ResponseEntity<OverviewDataDto.OverviewDecisionDto> actOnDecision(
            @PathVariable UUID decisionId,
            @RequestBody DecisionActionRequest request) {
        return ResponseEntity.ok(overviewService.actOnDecision(
                decisionId,
                request != null ? request.getAction() : null,
                request != null ? request.getComment() : null));
    }

    @GetMapping("/overview/export")
    public ResponseEntity<byte[]> exportOverview(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID teamId) {
        String csv = overviewService.exportOverviewCsv(range, from, to, teamId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"brick-workspace-overview.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/insights/data")
    public ResponseEntity<InsightsDataDto> getInsightsData(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(overviewService.getInsightsData(range, teamId));
    }

    @Data
    public static class DecisionActionRequest {
        private String action;
        private String comment;
    }
}
