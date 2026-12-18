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
public class RegisterRequestDto {

    /**
     * "PERSONAL" or "ORGANIZATION" (defaults to "ORGANIZATION" if omitted).
     */
    @Builder.Default
    private String accountType = "ORGANIZATION";

    // --- Common User / Admin Credentials ---
    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
    private String fullName;

    @NotBlank(message = "Email address is required")
    @Email(message = "Valid email address is required")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters long")
    private String password;

    @NotBlank(message = "Confirm password is required")
    private String confirmPassword;

    private String profilePicture;
    private String timeZone;

    // --- Organization Account Details (required when accountType == ORGANIZATION) ---
    @Size(max = 150, message = "Organization name must not exceed 150 characters")
    private String organizationName;

    private String organizationLogo;

    @Email(message = "Valid organization email address is required")
    private String organizationEmail;

    @Size(max = 50, message = "Contact number must not exceed 50 characters")
    private String contactNumber;

    @Size(max = 100, message = "Organization type must not exceed 100 characters")
    private String organizationType;

    @Size(max = 100, message = "Industry must not exceed 100 characters")
    private String industry;

    @Size(max = 50, message = "Organization size must not exceed 50 characters")
    private String organizationSize;

    // --- Workspace Setup ---
    @NotBlank(message = "Workspace name is required")
    @Size(min = 2, max = 150, message = "Workspace name must be between 2 and 150 characters")
    private String workspaceName;

    private String workspaceIcon;

    @Size(max = 32, message = "Workspace color must not exceed 32 characters")
    private String workspaceColor;

    @Size(max = 500, message = "Workspace description must not exceed 500 characters")
    private String workspaceDescription;

    // --- Legal Consent ---
    @NotNull(message = "Terms & Conditions acceptance is required")
    private Boolean termsAccepted;

    @NotNull(message = "Privacy Policy acceptance is required")
    private Boolean privacyAccepted;
}
