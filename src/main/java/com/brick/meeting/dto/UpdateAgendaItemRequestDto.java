package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateAgendaItemRequestDto {
    private String title;
    private String description;
    private Boolean completed;
    private String decisionText;
    private UUID ownerUserId;
}
