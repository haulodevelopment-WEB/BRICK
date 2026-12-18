package com.brick.project.dto;

import lombok.Data;

@Data
public class UpdateProjectStatusRequestDto {
    private String status;
    private String reason;
}
