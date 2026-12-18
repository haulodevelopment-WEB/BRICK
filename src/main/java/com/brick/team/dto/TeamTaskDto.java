package com.brick.team.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamTaskDto {
    private UUID id;
    private String taskCode;
    private String title;
    private String status;
    private String priority;
    private UUID projectId;
    private String projectName;
    private String assigneeName;
    private String assigneeInitials;
    private LocalDate dueDate;
    private boolean blocked;
}
