package com.brick.project.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class CreateProjectDecisionRequestDto {
    private String title;
    private String subTitle;
    private String description;
    private LocalDate dueDate;
    private UUID deciderId;
    private String actionLabel;
}
