package com.brick.common.time;

import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Single source of truth for resolving a user's effective ZoneId.
 *
 * Fallback chain (strict order):
 * 1. user_preferences.timezone
 * 2. workspace_settings.timezone
 * 3. UTC
 */
@Component
@RequiredArgsConstructor
public class UserTimezoneResolver {

    private final UserPreferenceRepository userPreferenceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;

    public ZoneId resolveZoneId(UUID userId, UUID organizationId) {
        if (userId != null) {
            UserPreference pref = userPreferenceRepository.findByUserId(userId).orElse(null);
            if (pref != null) {
                ZoneId parsed = parseZoneOrNull(pref.getTimezone());
                if (parsed != null) {
                    return parsed;
                }
            }
        }

        if (organizationId != null) {
            WorkspaceSetting setting = workspaceSettingRepository.findByOrganizationId(organizationId).orElse(null);
            if (setting != null) {
                ZoneId parsed = parseZoneOrNull(setting.getTimezone());
                if (parsed != null) {
                    return parsed;
                }
            }
        }

        return ZoneOffset.UTC;
    }

    public LocalDate today(UUID userId, UUID organizationId) {
        return LocalDate.now(resolveZoneId(userId, organizationId));
    }

    /**
     * Parses a timezone string (accepts plain IANA IDs like "Asia/Kolkata" or display labels
     * like "Asia/Kolkata (GMT+5:30)"). Returns null if blank or unparseable.
     */
    public static ZoneId parseZoneOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String candidate = stripDisplaySuffix(raw);
        if (candidate.isEmpty()) {
            return null;
        }
        try {
            return ZoneId.of(candidate);
        } catch (Exception ignored) {
            if ("IST".equalsIgnoreCase(candidate)) {
                return ZoneId.of("Asia/Kolkata");
            }
            if ("GMT".equalsIgnoreCase(candidate)) {
                return ZoneOffset.UTC;
            }
            return null;
        }
    }

    /**
     * Normalizes a timezone label to a canonical IANA ID (or "UTC" if blank/invalid).
     */
    public static String normalizeTimezoneId(String raw) {
        ZoneId zone = parseZoneOrNull(raw);
        return zone != null ? zone.getId() : "UTC";
    }

    public static String stripDisplaySuffix(String raw) {
        int parenIdx = raw.indexOf('(');
        return (parenIdx > 0 ? raw.substring(0, parenIdx) : raw).trim();
    }
}
