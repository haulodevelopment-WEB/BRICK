package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOptionsDto {
    private List<OwnerOptionDto> owners;
    private List<String> statuses;
    private List<String> priorities;
    private List<String> healthOptions;
    private List<String> projectTypes;
    private List<String> visibilityOptions;
    private List<DepartmentOptionDto> departments;
    private List<TeamOptionDto> teams;
    private List<TeamOptionDto> allActiveTeams;
    private List<OwnerOptionDto> collaboratorUsers;
    private List<String> clients;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentOptionDto {
        private UUID id;
        private String code;
        private String name;
        private UUID headUserId;
        private String headName;
        private boolean assignable;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerOptionDto {
        private UUID id;
        private String name;
        private String email;
        private String role;
        private String initials;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamOptionDto {
        private UUID id;
        private String code;
        private String name;
        private String subtitle;
        private UUID departmentId;
        private String departmentName;
        private UUID headUserId;
        private String headName;
        private List<TeamMemberOptionDto> members;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamMemberOptionDto {
        private UUID id;
        private UUID userId;
        private String name;
        private String email;
        private String role;
        private String initials;
    }
}
