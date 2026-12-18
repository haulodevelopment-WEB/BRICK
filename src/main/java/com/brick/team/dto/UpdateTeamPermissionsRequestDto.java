package com.brick.team.dto;

import lombok.*;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateTeamPermissionsRequestDto {
    private Map<String, Boolean> permissions;
}
