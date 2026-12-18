package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MentionTokenDto {
    private UUID userId;
    private String fullName;
    private String initials;
    private String avatarUrl;
    private String email;
    private Integer startOffset;
    private Integer endOffset;
}
