package com.brick.organization.dto;

import com.brick.provisioning.dto.ValidationGroups;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Shared company details DTO reused identically by both
 * POST /api/setup/register (ORGANIZATION) and POST /api/organization/convert.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompanyDetailsRequest {

    @NotBlank(groups = ValidationGroups.Organization.class, message = "Company name is required")
    @Size(max = 150, message = "Company name must not exceed 150 characters")
    private String name;

    @Size(max = 200, message = "Legal name must not exceed 200 characters")
    private String legalName;

    @Size(max = 100, message = "Industry must not exceed 100 characters")
    private String industry;

    @Min(value = 1800, message = "Year established must be 1800 or later")
    @Max(value = 2100, message = "Year established is invalid")
    private Integer yearEstablished;

    @Email(message = "Valid organization email address is required")
    @Size(max = 180, message = "Organization email must not exceed 180 characters")
    private String email;

    @Size(max = 50, message = "Contact number must not exceed 50 characters")
    private String contactNumber;

    @Size(max = 100, message = "Time zone must not exceed 100 characters")
    private String timezone;
}
