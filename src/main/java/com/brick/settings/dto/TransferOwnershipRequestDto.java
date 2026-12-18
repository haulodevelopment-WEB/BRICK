package com.brick.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferOwnershipRequestDto {
    private UUID targetUserId;
    private UUID targetEmployeeId;
    private String currentPassword;
    private String confirmationText;
    private String reason;
}
