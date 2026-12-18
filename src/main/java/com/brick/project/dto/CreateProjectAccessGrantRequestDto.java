package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProjectAccessGrantRequestDto {
    private String granteeType; // TEAM | USER
    private UUID granteeId;
    private String accessScope; // FULL_COLLABORATION | LIMITED_COLLABORATION
    private String permissionLevel; // VIEWER | CONTRIBUTOR | MANAGER
    private UUID permissionSetId;
    private List<UUID> taskIds;
    private List<UUID> documentIds;
    private Boolean canEditTasks;
    private Boolean canCommentTasks;
    private Boolean canViewAttachments;
    private Instant validFrom;
    private Instant validUntil;
    private String reason;
}
