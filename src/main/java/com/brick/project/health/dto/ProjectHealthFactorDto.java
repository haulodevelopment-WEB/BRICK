package com.brick.project.health.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectHealthFactorDto {
    private String key;
    private String label;
    private int configuredWeight;
    private double effectiveWeight;
    private boolean applicable;
    private double score;
    private String summary;
}
