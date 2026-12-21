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

    private String jobTitle;
    private String phoneNumber;
    private String profilePicture;
    private String timeZone;

    // --- Organization Account Details (required when accountType == ORGANIZATION) ---
    @Size(max = 150, message = "Organization name must not exceed 150 characters")
    private String organizationName;

    @Size(max = 200, message = "Legal name must not exceed 200 characters")
    private String legalName;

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

    @Size(max = 255, message = "Website URL must not exceed 255 characters")
    private String websiteUrl;

    private Integer yearEstablished;

    @Size(max = 1000, message = "Organization description must not exceed 1000 characters")
    private String organizationDescription;

    // --- Optional Organization Address Fields (NO country) ---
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

    // --- Workspace Setup ---
    @NotBlank(message = "Workspace name is required")
    @Size(min = 2, max = 150, message = "Workspace name must be between 2 and 150 characters")
    private String workspaceName;

    private String workspaceIcon;

    @Size(max = 32, message = "Workspace color must not exceed 32 characters")
    private String workspaceColor;

    @Size(max = 500, message = "Workspace description must not exceed 500 characters")
    private String workspaceDescription;

    // --- Optional Preferences ---
    @Size(max = 20)
    private String theme;

    @Size(max = 30)
    private String dateFormat;

    @Size(max = 20)
    private String weekStartDay;

    @Size(max = 20)
    private String defaultView;

    // --- Honeypot (must remain blank) ---
    private String honeypot;

    // --- Legal Consent ---
    @NotNull(message = "Terms & Conditions acceptance is required")
    private Boolean termsAccepted;

    @NotNull(message = "Privacy Policy acceptance is required")
    private Boolean privacyAccepted;
}
