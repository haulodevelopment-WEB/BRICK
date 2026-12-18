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

    @NotBlank(message = "Organization name is required")
    @Size(min = 2, max = 150, message = "Organization name must be between 2 and 150 characters")
    private String organizationName;

    @NotBlank(message = "Workspace name is required")
    @Size(min = 2, max = 150, message = "Workspace name must be between 2 and 150 characters")
    private String workspaceName;

    @NotBlank(message = "Industry is required")
    @Size(max = 100, message = "Industry must not exceed 100 characters")
    private String industry;

    @NotBlank(message = "Team size is required")
    @Size(max = 50, message = "Team size must not exceed 50 characters")
    private String teamSize;

    @NotBlank(message = "Intended usage is required")
    @Size(max = 100, message = "Intended usage must not exceed 100 characters")
    private String intendedUsage;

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

    @NotNull(message = "Terms & Conditions acceptance is required")
    private Boolean termsAccepted;

    @NotNull(message = "Privacy Policy acceptance is required")
    private Boolean privacyAccepted;
}
