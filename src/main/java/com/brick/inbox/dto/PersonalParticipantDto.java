package com.brick.inbox.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalParticipantDto {
    private UUID userId;
    private UUID employeeId;
    private String fullName;
    private String email;
    private String initials;
    private String avatarUrl;
    private String jobTitle;
    private String departmentName;

    @JsonProperty("isCurrentUser")
    private boolean currentUser;
}
