package com.brick.department.dto;

import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentMemberDto {
    private UUID id;
    private UUID employeeId;
    private UUID userId;
    private String fullName;
    private String initials;
    private String email;
    private String jobTitle;
    private String cardTheme;
    private String departmentRole;
    private String responsibility;
    private String membershipStatus;
    private Instant joinedAt;
    private List<TeamBadge> teams;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamBadge {
        private UUID id;
        private String name;
        private String code;
        private String memberRole;
    }
}
