package com.brick.inbox.dto;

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
public class CreatePersonalConversationRequestDto {
    private List<UUID> recipientIds;
    private String messageType; // MESSAGE or REQUEST
    private String subject;
    private String messageBody;
    private String priority; // NORMAL, HIGH, URGENT
    private Instant dueAt;
    private Boolean requiresDueDate;
    private String relatedEntityType; // PROJECT, TASK, EMPLOYEE, DEPARTMENT, TEAM
    private UUID relatedEntityId;
}
