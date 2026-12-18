package com.brick.team.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamMemberDto {

    private UUID id;
    private UUID employeeId;
    private UUID userId;
    private String fullName;
    private String initials;
    private String jobTitle;
    private UUID departmentId;
    private String departmentName;
    private String email;
    private String cardTheme;
    private String memberRole;
    private String status;
    private LocalDate joinedDate;
    private Instant leftAt;
    private List<String> existingTeams;
}
