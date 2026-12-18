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
public class CalendarSyncLogDto {
    private String id;
    private String operation;
    private String brickEntityType;
    private String brickEntityId;
    private String externalEventId;
    private String status;
    private String errorMessage;
    private int attemptCount;
    private Instant createdAt;
}
