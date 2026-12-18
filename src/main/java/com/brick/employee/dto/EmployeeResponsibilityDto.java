package com.brick.employee.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeResponsibilityDto {
    private UUID id;
    private String title;
    private boolean primary;
    private int sortOrder;
}
