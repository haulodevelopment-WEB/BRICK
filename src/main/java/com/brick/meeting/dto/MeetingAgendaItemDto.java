package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingAgendaItemDto {
    private UUID id;
    private String title;
    private String description;
    private int sortOrder;
    private boolean completed;
    private String decisionText;
    private UUID linkedTaskId;
    private String linkedTaskCode;
    private UUID ownerUserId;
    private String ownerName;
}
