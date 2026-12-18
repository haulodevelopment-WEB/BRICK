package com.brick.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardAssignedProjectDto {
    private String id;
    private String projectCode;
    private String name;
    private String description;
    private String status;
    private String health;
    private String priority;
    private int progress;
    private String teamName;
    private String leadName;
    private String roleLabel;
    private int openTasksCount;
    private int totalAssignedTasksCount;
    private String dueDateLabel;
    private String dueDayNum;
    private String dueMonthYear;
    private String topTaskId;
    private String topTaskStatus;
    private String url;
}
