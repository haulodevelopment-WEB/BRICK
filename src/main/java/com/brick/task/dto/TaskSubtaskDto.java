package com.brick.task.dto;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class TaskSubtaskDto {
    private UUID id;
    private UUID taskId;
    private String title;
    private boolean completed;
    private Integer seqNum;
    private Boolean promptCompleteTask;
}
