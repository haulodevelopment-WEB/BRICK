package com.brick.project.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignProjectTeamsRequestDto {
    private UUID primaryTeamId;
    private List<UUID> teamIds;
}
