package com.brick.profile.overview.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Value
@Builder
public class OverviewFilterCriteria {
    UUID organizationId;
    UUID userId;
    UUID employeeId;
    ZoneId timezone;
    String periodKey;
    LocalDate fromDate;
    LocalDate toDate;
    Instant fromInstant;
    Instant toInstant;
    UUID projectId;
    String priority;
    String status;
    Boolean billable;
    boolean allTime;
}
