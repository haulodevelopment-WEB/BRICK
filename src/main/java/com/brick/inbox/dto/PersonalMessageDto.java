package com.brick.inbox.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalMessageDto {
    private UUID id;
    private UUID conversationId;
    private UUID senderUserId;
    private String senderName;
    private String senderEmail;
    private String senderInitials;
    private String senderAvatarUrl;

    @JsonProperty("isSentByMe")
    private boolean sentByMe;

    private String subject;
    private String messageBody;
    private String messageType;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private List<PersonalAttachmentDto> attachments;
    private PersonalRequestDto request;
    private Instant createdAt;
    private Instant editedAt;
    private String timeAgo;
}
