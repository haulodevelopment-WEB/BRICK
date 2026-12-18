package com.brick.profile.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class LoginActivityDto {

    private LoginActivityDto() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyLoginActivityResponse {
        private String month;
        private String currentMonth;
        private String earliestAvailableMonth;
        private String timezone;
        private Instant trackingStartedAt;
        private int retentionDays;
        private boolean historyAvailable;
        private String historyStatus; // AVAILABLE, NO_LOGINS, BEFORE_TRACKING, RETENTION_EXPIRED
        private String statusMessage;
        private MonthlySummaryDto summary;
        private List<DayCellDto> days;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlySummaryDto {
        private int activeDays;
        private int totalLogins;
        private int currentStreak;
        private int longestStreak;
        private int inactiveDays;
        private double averageLoginsPerActiveDay;
        private Instant firstLoginAt;
        private Instant lastLoginAt;
        private String firstLoginFormatted;
        private String lastLoginFormatted;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DayCellDto {
        private String date;
        private int dayOfMonth;
        private int dayOfWeek; // 1=Monday .. 7=Sunday
        private int loginCount;
        private int intensity; // 0..4
        private boolean future;
        private boolean beforeTracking;
        private boolean retentionExpired;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyLoginActivityResponse {
        private String date;
        private String formattedDate;
        private String timezone;
        private boolean future;
        private boolean historyAvailable;
        private String historyStatus;
        private int totalLogins;
        private Instant firstLoginAt;
        private Instant lastLoginAt;
        private String firstLoginFormatted;
        private String lastLoginFormatted;
        private String message;
        private List<DayLoginEventItem> sessions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DayLoginEventItem {
        private UUID id;
        private UUID sessionId;
        private Instant loginAt;
        private String timeFormatted;
        private String authenticationMethod;
        private String deviceType;
        private String browser;
        private String operatingSystem;
        private String locationEstimate;
        private String ipAddress;
        private String status;
        private boolean sessionActive;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LifetimeLoginSummaryResponse {
        private long totalSuccessfulLogins;
        private int totalActiveDays;
        private int longestConsecutiveStreak;
        private String mostActiveMonth;
        private int mostActiveMonthLogins;
        private Instant firstRecordedLoginAt;
        private Instant mostRecentLoginAt;
        private Instant trackingStartedAt;
        private int retentionDays;
        private boolean limitedToRetentionWindow;
        private String retentionNote;
        private String timezone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentLoginPageResponse {
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private String timezone;
        private List<RecentLoginItem> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentLoginItem {
        private UUID id;
        private String dateFormatted;
        private String timeFormatted;
        private Instant loginAt;
        private String deviceSummary;
        private String deviceType;
        private String browser;
        private String operatingSystem;
        private String authenticationMethod;
        private String status;
        private String locationEstimate;
    }
}
