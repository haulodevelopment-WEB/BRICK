package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboxSnoozeRequestDto {
    private String preset; // 30M, 1H, 3H, TOMORROW_MORNING, NEXT_WORKING_DAY, CUSTOM
    private Instant snoozedUntil;
}
