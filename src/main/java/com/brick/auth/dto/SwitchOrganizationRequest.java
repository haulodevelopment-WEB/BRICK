package com.brick.auth.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SwitchOrganizationRequest {
    @NotNull(message = "Organization ID is required")
    private UUID organizationId;
}
