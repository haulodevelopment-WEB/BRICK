package com.brick.department.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStatusRequestDto {
    @NotBlank(message = "Status is required")
    private String status; // ACTIVE | ARCHIVED | INACTIVE

    private String reason;
}
