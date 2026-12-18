package com.brick.task.dto;

import lombok.Data;

@Data
public class TaskSubtaskRequestDto {
    private String title;
    private Boolean completed;
    private Integer seqNum;
}
