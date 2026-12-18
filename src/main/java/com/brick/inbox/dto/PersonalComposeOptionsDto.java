package com.brick.inbox.dto;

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
public class PersonalComposeOptionsDto {
    private List<PersonalParticipantDto> employees;
    private List<RelatedRecordOption> relatedRecords;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RelatedRecordOption {
        private String entityType;
        private UUID entityId;
        private String title;
        private String subtitle;
    }
}
