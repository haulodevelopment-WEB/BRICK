package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalConversationDetailDto {
    private PersonalConversationSummaryDto conversation;
    private List<PersonalMessageDto> messages;
    private List<PersonalRequestDto> requests;
    private List<PersonalParticipantDto> participants;
    private List<PersonalAttachmentDto> attachments;
}
