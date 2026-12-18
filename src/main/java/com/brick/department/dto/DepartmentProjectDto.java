package com.brick.department.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentProjectDto {
    private UUID id;
    private String projectCode;
    private String name;
    private String description;
    private String ownerName;
    private String ownerInitials;
    private UUID teamId;
    private String teamName;
    private String priority;
    private String status;
    private String health;
    private LocalDate dueDate;
    private Integer progress;
}
