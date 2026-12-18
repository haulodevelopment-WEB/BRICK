package com.brick.project.dto;

import lombok.Data;

@Data
public class UpdateProjectDocumentRequestDto {
    private String title;
    private String category;
    private String content;
    private String fileType;
    private Boolean isPinned;
}
