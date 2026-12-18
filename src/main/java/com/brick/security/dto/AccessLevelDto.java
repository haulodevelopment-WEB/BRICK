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
public class AccessLevelDto {
    private UUID id;
    private String code;
    private String name;
    private String description;
    private int hierarchyOrder;
    private String defaultMembershipRole;
    private String scopeType;
}
