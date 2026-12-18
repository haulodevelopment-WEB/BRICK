package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProjectSpecificationRequestDto {
    private String title;
    private List<String> objectives;
    private List<String> deliverables;
    private List<String> successCriteria;
    private String projectType;
    private String focusArea;
    private String clientName;
}
