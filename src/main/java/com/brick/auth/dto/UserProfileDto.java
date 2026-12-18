package com.brick.auth.dto;

import com.brick.organization.entity.MembershipRole;
import com.brick.user.entity.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileDto {
    private UUID id;
    private String fullName;
    private String email;
    private UserStatus status;
    private UUID activeOrganizationId;
    private String activeOrganizationName;
    private String accountType;
    private MembershipRole role;
    private String accessLevelCode;
    private String accessLevelName;
    private String roleTitle;
    private String jobTitle;
    private boolean platformAdmin;
    private boolean mustChangePassword;
    private boolean mustCompleteProfile;
    private String initials;
    private String avatarUrl;

    public static String computeInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "BR";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }
}
