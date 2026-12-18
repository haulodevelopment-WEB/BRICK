package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePersonalRequestStatusDto {
    private String status; // ACCEPTED, IN_PROGRESS, SUBMITTED, COMPLETED, CHANGES_REQUESTED, REJECTED, CANCELLED
    private String comment;
}
