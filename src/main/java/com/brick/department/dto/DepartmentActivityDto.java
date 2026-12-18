package com.brick.department.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentActivityDto {
    private UUID id;
    private UUID departmentId;
    private UUID actorUserId;
    private String actorName;
    private String actionType;
    private String summary;
    private String metadataJson;
    private Instant createdAt;
}
