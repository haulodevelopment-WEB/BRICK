package com.brick.meeting.dto;

import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMeetingCommentRequestDto {
    private String content;
    private List<MentionTokenDto> mentions;
}
