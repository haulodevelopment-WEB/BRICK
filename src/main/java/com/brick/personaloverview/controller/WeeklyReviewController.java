package com.brick.personaloverview.controller;

import com.brick.common.response.ApiResponse;
import com.brick.personaloverview.dto.WeeklyReviewDtos.PersonalStatsResponse;
import com.brick.personaloverview.dto.WeeklyReviewDtos.WeeklyReviewResponse;
import com.brick.personaloverview.service.WeeklyReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/me/overview")
@RequiredArgsConstructor
public class WeeklyReviewController {

    private final WeeklyReviewService weeklyReviewService;

    @GetMapping("/weekly-review")
    public ResponseEntity<ApiResponse<WeeklyReviewResponse>> getWeeklyReview(
            @RequestParam(value = "week", required = false) String week
    ) {
        return ResponseEntity.ok(ApiResponse.success(weeklyReviewService.getWeeklyReview(week)));
    }

    @PostMapping("/weekly-review/dismiss")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dismissWeeklyReview(
            @RequestBody(required = false) Map<String, String> body
    ) {
        String week = body != null ? body.get("week") : null;
        return ResponseEntity.ok(ApiResponse.success(weeklyReviewService.dismissWeeklyReview(week)));
    }

    @GetMapping("/personal-stats")
    public ResponseEntity<ApiResponse<PersonalStatsResponse>> getPersonalStats(
            @RequestParam(value = "period", defaultValue = "week") String period
    ) {
        return ResponseEntity.ok(ApiResponse.success(weeklyReviewService.getPersonalStats(period)));
    }
}
