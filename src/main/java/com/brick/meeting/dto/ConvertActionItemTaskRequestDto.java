package com.brick.meeting.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConvertActionItemTaskRequestDto {
    private String title;
    private String description;
    private UUID assigneeUserId;
    private UUID projectId;
    private String dueDate;
    private String priority;
}
