package com.brick.common.validation;

import com.brick.common.exception.BadRequestException;

import java.util.Locale;
import java.util.Set;

/**
 * Shared backend password policy validator used by workspace provisioning and invitation acceptance.
 */
public final class PasswordPolicyValidator {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON_COMPROMISED_PASSWORDS = Set.of(
            "password", "password123", "12345678", "123456789", "qwerty123",
            "admin123", "letmein", "letmein123", "welcome123", "brick123",
            "passw0rd", "iloveyou", "changeme", "default123"
    );

    private PasswordPolicyValidator() {
    }

    public static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH) {
            throw new BadRequestException("Password must be at least " + MIN_LENGTH + " characters long.");
        }
        if (rawPassword.length() > MAX_LENGTH) {
            throw new BadRequestException("Password must not exceed " + MAX_LENGTH + " characters.");
        }
        String normalized = rawPassword.trim().toLowerCase(Locale.ROOT);
        if (COMMON_COMPROMISED_PASSWORDS.contains(normalized)) {
            throw new BadRequestException("This password is too common or compromised. Please choose a stronger password.");
        }
    }
}
