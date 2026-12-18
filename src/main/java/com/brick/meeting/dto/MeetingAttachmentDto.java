package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingAttachmentDto {
    private UUID id;
    private String originalFileName;
    private String contentType;
    private long fileSize;
    private String visibility;
    private UUID commentId;
    private UUID uploadedByUserId;
    private String uploadedByName;
    private Instant createdAt;
    private String downloadUrl;
}
