package com.brick.provisioning.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrganizationRequestDto {

    @Builder.Default
    private String accountType = "ORGANIZATION";

    @Size(max = 150)
    private String organizationName;

    @Size(max = 200)
    private String legalName;

    private String organizationLogo;

    @Email(message = "Valid organization email address is required")
    private String organizationEmail;

    @Size(max = 50)
    private String contactNumber;

    @Size(max = 100)
    private String organizationType;

    @Size(max = 100)
    private String industry;

    @Size(max = 50)
    private String organizationSize;

    @Size(max = 255)
    private String websiteUrl;

    private Integer yearEstablished;

    @Size(max = 1000)
    private String organizationDescription;

    @Size(max = 255)
    private String registeredAddress;

    @Size(max = 255)
    private String addressLine2;

    @Size(max = 100)
    private String city;

    @Size(max = 100)
    private String state;

    @Size(max = 30)
    private String postalCode;

    @Size(max = 100)
    private String businessRegNumber;

    @Size(max = 100)
    private String taxId;

    @NotBlank(message = "Workspace name is required")
    @Size(min = 2, max = 150)
    private String workspaceName;

    private String workspaceIcon;

    @Size(max = 32)
    private String workspaceColor;

    @Size(max = 500)
    private String workspaceDescription;

    private String timeZone;

    @NotNull(message = "Terms & Conditions acceptance is required")
    private Boolean termsAccepted;

    @NotNull(message = "Privacy Policy acceptance is required")
    private Boolean privacyAccepted;
}
