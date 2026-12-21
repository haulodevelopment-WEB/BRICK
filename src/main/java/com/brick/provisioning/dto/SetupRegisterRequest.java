package com.brick.provisioning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Nested registration payload for POST /api/setup/register.
 * Validated in two passes: default constraints + accountType-specific ValidationGroups.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetupRegisterRequest {

    @NotBlank(message = "Account type is required")
    @Pattern(regexp = "(?i)PERSONAL|ORGANIZATION", message = "Account type must be PERSONAL or ORGANIZATION")
    private String accountType;

    @NotNull(message = "Account details are required")
    @Valid
    private AccountSection account;

    @Valid
    private WorkspaceSection workspace;

    @NotNull(groups = ValidationGroups.Organization.class, message = "Company details are required")
    @Valid
    private CompanySection company;

    @Valid
    private AddressSection address;

    @AssertTrue(message = "Terms & Conditions must be accepted")
    private boolean acceptTerms;

    private Boolean acceptPrivacy;

    private String honeypot;
    private String turnstileToken;

    @Valid
    private PreferencesSection preferences;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AccountSection {
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
        private String fullName;

        @NotBlank(message = "Email address is required")
        @Email(message = "Valid email address is required")
        @Size(max = 180, message = "Email address must not exceed 180 characters")
        private String email;

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
        private String password;

        private String confirmPassword;

        @Size(max = 120, message = "Job title must not exceed 120 characters")
        private String jobTitle;

        @Size(max = 50, message = "Phone number must not exceed 50 characters")
        private String phoneNumber;

        private String profilePicture;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkspaceSection {
        @NotBlank(groups = ValidationGroups.Personal.class, message = "Workspace name is required")
        @Size(max = 150, message = "Workspace name must not exceed 150 characters")
        private String name;

        @NotBlank(groups = ValidationGroups.Personal.class, message = "Time zone is required")
        @Size(max = 100, message = "Time zone must not exceed 100 characters")
        private String timezone;

        @Size(max = 120, message = "Workspace icon must not exceed 120 characters")
        private String icon;

        @Size(max = 40, message = "Workspace color must not exceed 40 characters")
        private String color;

        @Size(max = 500, message = "Workspace description must not exceed 500 characters")
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanySection {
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

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddressSection {
        @Size(max = 255, message = "Street address must not exceed 255 characters")
        private String street;

        @Size(max = 255, message = "Address line 2 must not exceed 255 characters")
        private String line2;

        @Size(max = 100, message = "City must not exceed 100 characters")
        private String city;

        @Size(max = 100, message = "State must not exceed 100 characters")
        private String state;

        @Size(max = 30, message = "Postal code must not exceed 30 characters")
        private String postalCode;

        @Size(max = 100, message = "Business registration number must not exceed 100 characters")
        private String businessRegNo;

        @Size(max = 100, message = "Tax ID must not exceed 100 characters")
        private String taxId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreferencesSection {
        private String theme;
        private String dateFormat;
        private String weekStartDay;
        private String defaultView;
    }
}
