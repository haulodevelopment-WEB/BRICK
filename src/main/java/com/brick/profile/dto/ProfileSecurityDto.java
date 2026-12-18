package com.brick.profile.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

public final class ProfileSecurityDto {

    private ProfileSecurityDto() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SecurityOverview {
        private Instant lastPasswordChangedAt;
        private boolean twoFactorEnabled;
        private String recoveryEmail;
        private String recoveryPhone;
        private long activeSessionCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActiveSessionItem {
        private UUID id;
        private String deviceName;
        private String browser;
        private String osName;
        private String ipAddress;
        private String locationEstimate;
        private Instant createdAt;
        private Instant lastActiveAt;
        private Instant expiresAt;
        private boolean currentSession;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginHistoryItem {
        private UUID id;
        private String eventType;
        private String deviceName;
        private String browser;
        private String osName;
        private String ipAddress;
        private String locationEstimate;
        private String details;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangePasswordRequest {
        @NotBlank(message = "Current password is required")
        private String currentPassword;

        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 128, message = "New password must be between 8 and 128 characters")
        private String newPassword;

        @NotBlank(message = "Password confirmation is required")
        private String confirmPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReauthPasswordRequest {
        @NotBlank(message = "Current password is required to confirm this security action")
        private String currentPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToggleTwoFactorRequest {
        @NotBlank(message = "Current password is required")
        private String currentPassword;
        private boolean enabled;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateRecoveryRequest {
        @NotBlank(message = "Current password is required")
        private String currentPassword;

        @Email(message = "Recovery email must be valid")
        @Size(max = 255)
        private String recoveryEmail;

        @Size(max = 50)
        private String recoveryPhone;
    }
}
