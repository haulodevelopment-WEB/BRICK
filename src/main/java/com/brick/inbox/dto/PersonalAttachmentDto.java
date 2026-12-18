package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalAttachmentDto {
    private UUID id;
    private UUID conversationId;
    private UUID messageId;
    private String fileName;
    private String contentType;
    private long fileSize;
    private String downloadUrl;
    private String uploadedByName;
    private Instant createdAt;
}
