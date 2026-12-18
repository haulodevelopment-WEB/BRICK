package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateAgendaItemRequestDto {
    private String title;
    private String description;
    private Integer sortOrder;
    private String decisionText;
    private UUID ownerUserId;
}
