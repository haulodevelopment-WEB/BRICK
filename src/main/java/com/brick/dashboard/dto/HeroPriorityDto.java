package com.brick.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HeroPriorityDto {
    private String entityType;
    private String taskId;
    private String projectId;
    private String projectCode;
    private String prefix;
    private String title;
    private String projectTag;
    private String teamTag;
    private String roleLabel;
    private String priorityLabel;
    private String health;
    private Integer progress;
    private Integer openTasksCount;
    private Integer totalTasksCount;
    private String taskStatus;
    private String projectStatus;
    private String description;
    private List<String> attachments;
    private String dueDayNum;
    private String dueMonthYear;
    private String ctaText;
    private String projectUrl;
}
