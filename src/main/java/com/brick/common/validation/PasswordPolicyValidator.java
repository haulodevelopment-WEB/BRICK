package com.brick.common.validation;

import com.brick.common.exception.BadRequestException;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shared backend password policy validator used by workspace provisioning and password updates.
 */
public final class PasswordPolicyValidator {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    public static final List<String> COMMON_COMPROMISED_PASSWORDS_LIST = List.of(
            "password", "password123", "12345678", "123456789", "qwerty123",
            "admin123", "letmein", "letmein123", "welcome123", "brick123",
            "passw0rd", "iloveyou", "changeme", "default123"
    );

    private static final Set<String> COMMON_COMPROMISED_PASSWORDS = Set.copyOf(COMMON_COMPROMISED_PASSWORDS_LIST);

    public static final PasswordRulesSpec RULES = new PasswordRulesSpec(
            MIN_LENGTH,
            MAX_LENGTH,
            COMMON_COMPROMISED_PASSWORDS_LIST
    );

    public record PasswordRulesSpec(int minLength, int maxLength, List<String> disallowedPasswords) {
    }

    private PasswordPolicyValidator() {
    }

    public static void validate(String rawPassword) {
        String error = validateAndGetMessage(rawPassword);
        if (error != null) {
            throw new BadRequestException(error);
        }
    }

    public static String validateAndGetMessage(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < RULES.minLength()) {
            return "Password must be at least " + RULES.minLength() + " characters long.";
        }
        if (rawPassword.length() > RULES.maxLength()) {
            return "Password must not exceed " + RULES.maxLength() + " characters.";
        }
        String normalized = rawPassword.trim().toLowerCase(Locale.ROOT);
        if (COMMON_COMPROMISED_PASSWORDS.contains(normalized)) {
            return "This password is too common or compromised. Please choose a stronger password.";
        }
        return null;
    }
}
