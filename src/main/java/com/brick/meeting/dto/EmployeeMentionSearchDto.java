package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeMentionSearchDto {
    private UUID userId;
    private UUID employeeId;
    private String fullName;
    private String initials;
    private String avatarUrl;
    private String jobTitle;
    private String departmentName;
    private String email;
    private boolean active;
}
