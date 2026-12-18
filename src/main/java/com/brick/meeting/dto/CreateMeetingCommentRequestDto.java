package com.brick.meeting.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateMeetingCommentRequestDto {
    private String commentType;
    private String content;
    private List<UUID> recipientUserIds;
    private List<MentionTokenDto> mentions;
}
