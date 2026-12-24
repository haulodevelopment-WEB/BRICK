package com.brick.task.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class UpdateTaskRequestDto {
    private String title;
    private String description;
    private String status;
    private String priority;
    private String column;
    private LocalDate dueDate;
    private UUID assigneeId;
    private String milestone;
    private Integer columnOrder;
    private String blockerReason;
    private String reason;
}
