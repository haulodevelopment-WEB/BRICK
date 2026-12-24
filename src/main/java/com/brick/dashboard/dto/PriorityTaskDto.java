package com.brick.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriorityTaskDto {
    private String id;
    private String column; // NOW, NEXT, LATER
    private String indexNum; // 01, 02, etc.
    private Integer columnOrder;
    private String title;
    private String projectId;
    private String tag;
    private String taskStatus;
    private String projectStatus;
    private String dueDateLabel;
    private String dotColor; // red, orange, blue, gray
    private boolean completed;
    private String blockerReason;
    private java.util.List<String> warnings;
}
