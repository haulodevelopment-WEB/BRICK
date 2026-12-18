package com.brick.profile.service;

import com.brick.organization.entity.Organization;
import com.brick.profile.entity.UserLoginEvent;
import com.brick.profile.entity.UserLoginFailure;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.entity.UserSession;
import com.brick.profile.repository.UserLoginEventRepository;
import com.brick.profile.repository.UserLoginFailureRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginEventRecorder {

    public static final String REQUEST_RECORDED_ATTR = "BRICK_LOGIN_EVENT_RECORDED_KEY";
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");

    private final UserLoginEventRepository userLoginEventRepository;
    private final UserLoginFailureRepository userLoginFailureRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final UserProfileRepository userProfileRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;

    @Transactional
    public UserLoginEvent recordSuccessfulLogin(
            User user,
            Organization organization,
            UserSession session,
            String authMethod,
            String authEventKey,
            HttpServletRequest httpRequest) {

        if (user == null || organization == null) {
            return null;
        }

        if (httpRequest != null && httpRequest.getAttribute(REQUEST_RECORDED_ATTR) != null) {
            Object existingKey = httpRequest.getAttribute(REQUEST_RECORDED_ATTR);
            if (existingKey instanceof String s && authEventKey != null && s.equals(authEventKey)) {
                return null;
            }
        }

        String effectiveKey = (authEventKey != null && !authEventKey.isBlank())
                ? authEventKey.trim()
                : UUID.randomUUID().toString();

        if (userLoginEventRepository.existsByAuthEventKey(effectiveKey)) {
            return null;
        }

        String normalizedMethod = normalizeAuthMethod(authMethod);
        ZoneId userZone = resolveUserZone(user.getId(), organization.getId());
        Instant now = Instant.now();
        ParsedDevice meta = parseDevice(httpRequest);

        UserLoginEvent saved = userLoginEventRepository.save(UserLoginEvent.builder()
                .organization(organization)
                .user(user)
                .session(session)
                .authEventKey(effectiveKey)
                .eventType("LOGIN_SUCCESS")
                .loginAt(now)
                .timezoneAtLogin(userZone.getId())
                .authenticationMethod(normalizedMethod)
                .deviceType(meta.deviceType())
                .browser(meta.browser())
                .operatingSystem(meta.osName())
                .ipAddress(meta.ipAddress())
                .locationEstimate(meta.locationEstimate())
                .userAgent(meta.userAgent())
                .build());

        UserProfile profile = userProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> UserProfile.builder().user(user).build());
        profile.setLastLoginAt(now);
        profile.setLastLoginMethod(normalizedMethod);
        if (profile.getLoginTrackingStartedAt() == null) {
            profile.setLoginTrackingStartedAt(now);
        }
        userProfileRepository.save(profile);

        if (httpRequest != null) {
            httpRequest.setAttribute(REQUEST_RECORDED_ATTR, effectiveKey);
        }

        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedLogin(
            String identifier,
            Organization organization,
            User knownUser,
            String reasonCode,
            String authMethod,
            HttpServletRequest httpRequest) {
        try {
            String normalizedIdentifier = identifier != null ? identifier.trim().toLowerCase(Locale.ROOT) : "";
            String idHash = sha256Hex(normalizedIdentifier);
            ParsedDevice meta = parseDevice(httpRequest);
            userLoginFailureRepository.save(UserLoginFailure.builder()
                    .organization(organization)
                    .user(knownUser)
                    .attemptedIdentifierHash(idHash)
                    .attemptedAt(Instant.now())
                    .failureReasonCode(reasonCode != null && !reasonCode.isBlank() ? reasonCode : "INVALID_CREDENTIALS")
                    .authenticationMethod(normalizeAuthMethod(authMethod))
                    .ipAddress(meta.ipAddress())
                    .userAgent(meta.userAgent())
                    .build());
        } catch (Exception ex) {
            log.warn("Could not persist failed login audit record: {}", ex.getMessage());
        }
    }

    public ZoneId resolveUserZone(UUID userId, UUID orgId) {
        if (userId != null) {
            String prefTz = userPreferenceRepository.findByUserId(userId)
                    .map(UserPreference::getTimezone)
                    .orElse(null);
            ZoneId parsed = tryParseZone(prefTz);
            if (parsed != null) return parsed;
        }
        if (orgId != null) {
            String wsTz = workspaceSettingRepository.findByOrganizationId(orgId)
                    .map(WorkspaceSetting::getTimezone)
                    .orElse(null);
            ZoneId parsed = tryParseZone(wsTz);
            if (parsed != null) return parsed;
        }
        return DEFAULT_ZONE;
    }

    public static ZoneId tryParseZone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String candidate = raw.trim().split("\\s+")[0];
        try {
            return ZoneId.of(candidate);
        } catch (DateTimeException ignored) {
            return null;
        }
    }

    private static String normalizeAuthMethod(String raw) {
        if (raw == null || raw.isBlank()) return "PASSWORD";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "PASSWORD", "GOOGLE", "MICROSOFT", "SSO", "MFA" -> upper;
            default -> upper.length() > 30 ? upper.substring(0, 30) : upper;
        };
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            return "hash-error";
        }
    }

    private static ParsedDevice parseDevice(HttpServletRequest req) {
        if (req == null) {
            return new ParsedDevice("Desktop", "Unknown Browser", "Unknown OS", "127.0.0.1", "Local Network", "");
        }
        String ua = req.getHeader("User-Agent");
        String safeUa = ua != null ? ua.substring(0, Math.min(ua.length(), 480)) : "";
        String lower = safeUa.toLowerCase(Locale.ROOT);

        String os = "Unknown OS";
        if (lower.contains("windows")) os = "Windows";
        else if (lower.contains("mac os") || lower.contains("macintosh")) os = "macOS";
        else if (lower.contains("android")) os = "Android";
        else if (lower.contains("iphone") || lower.contains("ipad") || lower.contains("ios")) os = "iOS";
        else if (lower.contains("linux")) os = "Linux";

        String browser = "Web Browser";
        if (lower.contains("edg/")) browser = "Microsoft Edge";
        else if (lower.contains("chrome/") && !lower.contains("edg/")) browser = "Google Chrome";
        else if (lower.contains("firefox/")) browser = "Mozilla Firefox";
        else if (lower.contains("safari/") && !lower.contains("chrome/")) browser = "Safari";
        else if (lower.contains("powershell") || lower.contains("curl")) browser = "API Client";

        String deviceType = "Desktop";
        if (lower.contains("ipad") || lower.contains("tablet")) deviceType = "Tablet";
        else if (lower.contains("mobile") || lower.contains("android") || lower.contains("iphone")) deviceType = "Mobile";

        String ip = req.getRemoteAddr();
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            ip = forwarded.split(",")[0].trim();
        }
        if (ip == null || ip.isBlank()) ip = "127.0.0.1";

        String location = ("127.0.0.1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)
                || ip.startsWith("192.168.") || ip.startsWith("10."))
                ? "Localhost / Private Network"
                : "Estimated from IP";

        return new ParsedDevice(deviceType, browser, os, ip, location, safeUa);
    }

    private record ParsedDevice(String deviceType, String browser, String osName,
                                String ipAddress, String locationEstimate, String userAgent) {}
}
