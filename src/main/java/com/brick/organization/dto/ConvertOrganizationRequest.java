package com.brick.organization.dto;

import com.brick.provisioning.dto.SetupRegisterRequest.AddressSection;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload for one-way conversion from PERSONAL to ORGANIZATION workspace.
 * Reuses the exact CompanyDetailsRequest DTO used by ORGANIZATION registration.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConvertOrganizationRequest {

    @Valid
    private CompanyDetailsRequest company;

    @Valid
    private AddressSection address;

    private String jobTitle;

    private Boolean confirmPermanent;

    private Boolean acceptTerms;
}
