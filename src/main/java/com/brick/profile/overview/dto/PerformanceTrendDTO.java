package com.brick.profile.overview.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceTrendDTO {

    private List<MonthlyCountPoint> monthlyCompletedProjects;
    private List<MonthlyCountPoint> monthlyCompletedTasks;
    private List<MonthlyValuePoint> monthlyTrackedHours;
    private List<MonthlyValuePoint> monthlyOnTimeRates;

    private long eligibleMeetings;
    private long attendedMeetings;
    private Double meetingParticipationRate; // nullable -> N/A when 0 eligible meetings

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyCountPoint {
        private String yearMonth; // YYYY-MM
        private String label;     // Jul, Aug, ...
        private long count;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyValuePoint {
        private String yearMonth;
        private String label;
        private Double value; // nullable when N/A
    }
}
