package com.brick.employee.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateDepartmentRequestDto {

    @NotBlank(message = "Department name is required")
    private String name;

    private String code;

    private String subtitle;

    private String description;

    private String category;

    private String icon;

    private String coverImageUrl;

    private UUID parentDepartmentId;

    private UUID departmentHeadId;

    private UUID assistantDepartmentHeadId;

    private UUID reportingManagerId;

    private String visibility;

    private Boolean allowTeamCreation;

    private List<UUID> memberIds;
}
