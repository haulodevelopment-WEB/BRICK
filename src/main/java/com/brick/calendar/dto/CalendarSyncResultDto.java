package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalendarSyncResultDto {
    private int createdCount;
    private int updatedCount;
    private int deletedCount;
    private int importedCount;
    private int skippedCount;
    private int failedCount;
    private Instant syncedAt;
    private String message;
}
