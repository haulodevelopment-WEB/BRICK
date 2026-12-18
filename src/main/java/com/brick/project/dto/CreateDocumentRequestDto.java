package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateDocumentRequestDto {
    private String title;
    private String category;
    private String content;
    private UUID projectId;
    private String fileType;
    private java.util.List<ResourceInput> resources;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResourceInput {
        private String resourceType; // IMAGE | URL
        private String label;
        private String url;
    }
}
