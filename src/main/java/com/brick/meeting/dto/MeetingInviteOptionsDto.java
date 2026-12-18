package com.brick.meeting.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingInviteOptionsDto {
    private List<EmployeeMentionSearchDto> employees;
    private List<GroupOptionDto> teams;
    private List<GroupOptionDto> departments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupOptionDto {
        private UUID id;
        private String name;
        private String code;
        private String subtitle;
        private int memberCount;
        private List<UUID> memberUserIds;
    }
}
