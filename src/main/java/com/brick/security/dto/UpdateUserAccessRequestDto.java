package com.brick.security.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserAccessRequestDto {
    private String accessLevelCode; // L1, L2, L3, L4, L5
    private String membershipRole;  // optional explicit OWNER, ADMIN, MANAGER, MEMBER
    private UUID departmentId;
    private UUID teamId;
    private String reason;
}
