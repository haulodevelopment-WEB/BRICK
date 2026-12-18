package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.organization.entity.Organization;
import com.brick.profile.dto.ProfileSecurityDto.*;
import com.brick.profile.entity.UserSecurityEvent;
import com.brick.profile.entity.UserSession;
import com.brick.profile.enums.SecurityEventType;
import com.brick.profile.repository.UserSecurityEventRepository;
import com.brick.profile.repository.UserSessionRepository;
import com.brick.security.CustomUserDetails;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileSecurityService {

    private static final int DEFAULT_HISTORY_LIMIT = 40;

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserSessionRepository userSessionRepository;
    private final UserSecurityEventRepository userSecurityEventRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;
    private final LoginEventRecorder loginEventRecorder;

    @Transactional(readOnly = true)
    public SecurityOverview getSecurityOverview(HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UserProfile profile = userProfileRepository.findByUserId(ctx.user().getId()).orElse(null);
        List<UserSession> activeSessions = userSessionRepository.findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(ctx.user().getId());

        return SecurityOverview.builder()
                .lastPasswordChangedAt(profile != null ? profile.getLastPasswordChangedAt() : null)
                .twoFactorEnabled(profile != null && Boolean.TRUE.equals(profile.getTwoFactorEnabled()))
                .recoveryEmail(profile != null ? profile.getRecoveryEmail() : null)
                .recoveryPhone(profile != null ? profile.getRecoveryPhone() : null)
                .activeSessionCount(activeSessions.size())
                .build();
    }

    @Transactional
    public List<ActiveSessionItem> listActiveSessions(HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        ensureCurrentSessionTracked(ctx.user(), ctx.organization(), httpRequest);
        String currentHash = resolveCurrentSessionHash(httpRequest);
        Instant now = Instant.now();

        return userSessionRepository.findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(ctx.user().getId())
                .stream()
                .filter(s -> s.getExpiresAt() == null || s.getExpiresAt().isAfter(now))
                .map(s -> ActiveSessionItem.builder()
                        .id(s.getId())
                        .deviceName(s.getDeviceName())
                        .browser(s.getBrowser())
                        .osName(s.getOsName())
                        .ipAddress(s.getIpAddress())
                        .locationEstimate(s.getLocationEstimate())
                        .createdAt(s.getCreatedAt())
                        .lastActiveAt(s.getLastActiveAt())
                        .expiresAt(s.getExpiresAt())
                        .currentSession(Objects.equals(s.getSessionTokenHash(), currentHash))
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LoginHistoryItem> listLoginHistory(int limit) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        int bounded = Math.min(Math.max(limit, 5), 100);
        return userSecurityEventRepository.findByUserIdOrderByCreatedAtDesc(ctx.user().getId(), PageRequest.of(0, bounded))
                .stream()
                .map(e -> LoginHistoryItem.builder()
                        .id(e.getId())
                        .eventType(e.getEventType().name())
                        .deviceName(e.getDeviceName())
                        .browser(e.getBrowser())
                        .osName(e.getOsName())
                        .ipAddress(e.getIpAddress())
                        .locationEstimate(e.getLocationEstimate())
                        .details(e.getDetails())
                        .createdAt(e.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        User user = ctx.user();
        verifyCurrentPassword(request.getCurrentPassword(), user);

        if (!Objects.equals(request.getNewPassword(), request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirmation do not match");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must differ from your current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        UserProfile profile = getOrCreateUserProfile(user);
        Instant now = Instant.now();
        profile.setLastPasswordChangedAt(now);
        userProfileRepository.save(profile);

        recordSecurityEvent(user, ctx.organization(), user.getEmail(), SecurityEventType.PASSWORD_CHANGED,
                httpRequest, "Password changed via My Profile Security");
        auditLogService.record(ctx.organization(), user, ctx.role(), "PASSWORD_CHANGED",
                "USER_SECURITY", user.getId(), Map.of("changed", false), Map.of("lastPasswordChangedAt", now.toString()),
                "User changed account password");
    }

    @Transactional
    public void terminateSession(UUID sessionId, ReauthPasswordRequest request, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        verifyCurrentPassword(request.getCurrentPassword(), ctx.user());

        UserSession target = userSessionRepository.findByIdAndUserId(sessionId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Active session not found"));
        String currentHash = resolveCurrentSessionHash(httpRequest);
        if (Objects.equals(target.getSessionTokenHash(), currentHash)) {
            throw new BadRequestException("Use Sign Out to terminate your current active session");
        }
        if (!Boolean.TRUE.equals(target.getIsRevoked())) {
            target.setIsRevoked(true);
            target.setRevokedAt(Instant.now());
            userSessionRepository.save(target);

            recordSecurityEvent(ctx.user(), ctx.organization(), ctx.user().getEmail(), SecurityEventType.SESSION_TERMINATED,
                    httpRequest, "Terminated session on " + safeText(target.getDeviceName(), "another device"));
            auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "SESSION_TERMINATED",
                    "USER_SESSION", target.getId(), null, Map.of("revoked", true, "device", safeText(target.getDeviceName(), "Unknown")),
                    "Terminated active session from My Profile");
        }
    }

    @Transactional
    public int terminateOtherSessions(ReauthPasswordRequest request, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        verifyCurrentPassword(request.getCurrentPassword(), ctx.user());
        String currentHash = resolveCurrentSessionHash(httpRequest);
        Instant now = Instant.now();

        List<UserSession> active = userSessionRepository.findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(ctx.user().getId());
        int revokedCount = 0;
        for (UserSession session : active) {
            if (!Objects.equals(session.getSessionTokenHash(), currentHash)) {
                session.setIsRevoked(true);
                session.setRevokedAt(now);
                userSessionRepository.save(session);
                revokedCount++;
            }
        }
        if (revokedCount > 0) {
            recordSecurityEvent(ctx.user(), ctx.organization(), ctx.user().getEmail(), SecurityEventType.SESSION_TERMINATED,
                    httpRequest, "Signed out of " + revokedCount + " other device session(s)");
            auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "OTHER_SESSIONS_TERMINATED",
                    "USER_SECURITY", ctx.user().getId(), null, Map.of("revokedCount", revokedCount),
                    "Terminated all other active sessions");
        }
        return revokedCount;
    }

    @Transactional
    public SecurityOverview toggleTwoFactor(ToggleTwoFactorRequest request, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        verifyCurrentPassword(request.getCurrentPassword(), ctx.user());

        UserProfile profile = getOrCreateUserProfile(ctx.user());
        boolean previous = Boolean.TRUE.equals(profile.getTwoFactorEnabled());
        profile.setTwoFactorEnabled(request.isEnabled());
        userProfileRepository.save(profile);

        SecurityEventType evtType = request.isEnabled() ? SecurityEventType.TWO_FACTOR_ENABLED : SecurityEventType.TWO_FACTOR_DISABLED;
        recordSecurityEvent(ctx.user(), ctx.organization(), ctx.user().getEmail(), evtType,
                httpRequest, request.isEnabled() ? "Two-factor protection enabled" : "Two-factor protection disabled");
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), evtType.name(),
                "USER_SECURITY", ctx.user().getId(), Map.of("twoFactorEnabled", previous), Map.of("twoFactorEnabled", request.isEnabled()),
                "Updated two-factor authentication setting");

        return getSecurityOverview(httpRequest);
    }

    @Transactional
    public SecurityOverview updateRecoverySettings(UpdateRecoveryRequest request, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        verifyCurrentPassword(request.getCurrentPassword(), ctx.user());

        UserProfile profile = getOrCreateUserProfile(ctx.user());
        Map<String, Object> before = Map.of(
                "recoveryEmail", safeText(profile.getRecoveryEmail(), ""),
                "recoveryPhone", safeText(profile.getRecoveryPhone(), "")
        );

        String normalizedEmail = request.getRecoveryEmail() != null && !request.getRecoveryEmail().isBlank()
                ? request.getRecoveryEmail().trim().toLowerCase() : null;
        String normalizedPhone = request.getRecoveryPhone() != null && !request.getRecoveryPhone().isBlank()
                ? request.getRecoveryPhone().trim() : null;

        profile.setRecoveryEmail(normalizedEmail);
        profile.setRecoveryPhone(normalizedPhone);
        userProfileRepository.save(profile);

        Map<String, Object> after = Map.of(
                "recoveryEmail", safeText(normalizedEmail, ""),
                "recoveryPhone", safeText(normalizedPhone, "")
        );
        recordSecurityEvent(ctx.user(), ctx.organization(), ctx.user().getEmail(), SecurityEventType.RECOVERY_UPDATED,
                httpRequest, "Updated recovery contact settings");
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "RECOVERY_UPDATED",
                "USER_SECURITY", ctx.user().getId(), before, after,
                "Updated account recovery email/phone");

        return getSecurityOverview(httpRequest);
    }

    @Transactional
    public void terminateSessionDirect(UUID sessionId, ReauthPasswordRequest optionalReauth, HttpServletRequest httpRequest) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (optionalReauth != null && optionalReauth.getCurrentPassword() != null && !optionalReauth.getCurrentPassword().isBlank()) {
            verifyCurrentPassword(optionalReauth.getCurrentPassword(), ctx.user());
        }
        UserSession target = userSessionRepository.findByIdAndUserId(sessionId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Active session not found"));
        String currentHash = resolveCurrentSessionHash(httpRequest);
        if (Objects.equals(target.getSessionTokenHash(), currentHash)) {
            throw new BadRequestException("Use Sign Out to terminate your current active session");
        }
        if (!Boolean.TRUE.equals(target.getIsRevoked())) {
            target.setIsRevoked(true);
            target.setRevokedAt(Instant.now());
            userSessionRepository.save(target);

            recordSecurityEvent(ctx.user(), ctx.organization(), ctx.user().getEmail(), SecurityEventType.SESSION_TERMINATED,
                    httpRequest, "Terminated session on " + safeText(target.getDeviceName(), "another device"));
            auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "SESSION_TERMINATED",
                    "USER_SESSION", target.getId(), null, Map.of("revoked", true, "device", safeText(target.getDeviceName(), "Unknown")),
                    "Revoked active session from Login Activity");
        }
    }

    @Transactional
    public void recordSuccessfulLogin(User user, Organization org, HttpServletRequest httpRequest) {
        recordSuccessfulLogin(user, org, "PASSWORD", null, httpRequest);
    }

    @Transactional
    public void recordSuccessfulLogin(User user, Organization org, String authMethod, String authEventKey, HttpServletRequest httpRequest) {
        try {
            DeviceMetadata meta = parseDeviceMetadata(httpRequest);
            List<UserSecurityEvent> priorEvents = userSecurityEventRepository
                    .findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(0, DEFAULT_HISTORY_LIMIT));
            boolean isNewDevice = !priorEvents.isEmpty() && priorEvents.stream()
                    .noneMatch(e -> Objects.equals(e.getBrowser(), meta.browser()) && Objects.equals(e.getOsName(), meta.osName()));

            UserSession trackedSession = upsertHttpSession(user, org, httpRequest, meta);
            loginEventRecorder.recordSuccessfulLogin(user, org, trackedSession, authMethod, authEventKey, httpRequest);

            recordSecurityEvent(user, org, user.getEmail(), SecurityEventType.LOGIN_SUCCESS,
                    httpRequest, "Signed in successfully");
            if (isNewDevice) {
                recordSecurityEvent(user, org, user.getEmail(), SecurityEventType.NEW_DEVICE_LOGIN,
                        httpRequest, "First login observed from " + meta.browser() + " on " + meta.osName());
            }
        } catch (Exception ex) {
            log.warn("Failed recording successful login history for {}: {}", user.getEmail(), ex.getMessage());
        }
    }

    @Transactional
    public void recordFailedLogin(String email, HttpServletRequest httpRequest) {
        recordFailedLogin(email, null, "INVALID_CREDENTIALS", "PASSWORD", httpRequest);
    }

    @Transactional
    public void recordFailedLogin(String email, Organization org, String reasonCode, String authMethod, HttpServletRequest httpRequest) {
        try {
            User user = email != null ? userRepository.findByEmailIgnoreCase(email).orElse(null) : null;
            loginEventRecorder.recordFailedLogin(email, org, user, reasonCode, authMethod, httpRequest);
            recordSecurityEvent(user, org, email, SecurityEventType.LOGIN_FAILED,
                    httpRequest, "Authentication attempt failed (" + reasonCode + ")");
        } catch (Exception ex) {
            log.warn("Failed recording failed login event for {}: {}", email, ex.getMessage());
        }
    }

    @Transactional
    public void revokeSessionOnLogout(HttpServletRequest httpRequest) {
        try {
            String hash = resolveCurrentSessionHash(httpRequest);
            if (hash == null) return;
            userSessionRepository.findBySessionTokenHash(hash).ifPresent(session -> {
                if (!Boolean.TRUE.equals(session.getIsRevoked())) {
                    session.setIsRevoked(true);
                    session.setRevokedAt(Instant.now());
                    userSessionRepository.save(session);
                    recordSecurityEvent(session.getUser(), session.getOrganization(),
                            session.getUser().getEmail(), SecurityEventType.SESSION_TERMINATED,
                            httpRequest, "Signed out");
                }
            });
        } catch (Exception ex) {
            log.warn("Failed marking session revoked on logout: {}", ex.getMessage());
        }
    }

    /**
     * Ensures the current HTTP session is active (not revoked) and tracked in user_sessions.
     * Returns false if the session was explicitly revoked and must be rejected.
     */
    @Transactional
    public boolean touchOrValidateSession(CustomUserDetails userDetails, HttpServletRequest httpRequest) {
        String hash = resolveCurrentSessionHash(httpRequest);
        if (hash == null) return true;

        Optional<UserSession> existingOpt = userSessionRepository.findBySessionTokenHash(hash);
        if (existingOpt.isPresent()) {
            UserSession session = existingOpt.get();
            if (Boolean.TRUE.equals(session.getIsRevoked())) {
                return false;
            }
            Instant now = Instant.now();
            if (session.getLastActiveAt() == null || session.getLastActiveAt().isBefore(now.minus(60, ChronoUnit.SECONDS))) {
                session.setLastActiveAt(now);
                userSessionRepository.save(session);
            }
            return true;
        }

        userRepository.findById(userDetails.getId()).ifPresent(user -> {
            DeviceMetadata meta = parseDeviceMetadata(httpRequest);
            upsertHttpSession(user, null, httpRequest, meta);
        });
        return true;
    }

    private void ensureCurrentSessionTracked(User user, Organization org, HttpServletRequest httpRequest) {
        String hash = resolveCurrentSessionHash(httpRequest);
        if (hash == null) return;
        if (userSessionRepository.findBySessionTokenHash(hash).isEmpty()) {
            upsertHttpSession(user, org, httpRequest, parseDeviceMetadata(httpRequest));
        }
    }

    private UserSession upsertHttpSession(User user, Organization org, HttpServletRequest httpRequest, DeviceMetadata meta) {
        String hash = resolveCurrentSessionHash(httpRequest);
        if (hash == null) return null;
        Instant now = Instant.now();
        UserSession session = userSessionRepository.findBySessionTokenHash(hash)
                .orElseGet(() -> UserSession.builder()
                        .user(user)
                        .organization(org)
                        .sessionTokenHash(hash)
                        .build());
        if (session.getOrganization() == null && org != null) {
            session.setOrganization(org);
        }
        session.setDeviceName(meta.deviceName());
        session.setBrowser(meta.browser());
        session.setOsName(meta.osName());
        session.setIpAddress(meta.ipAddress());
        session.setLocationEstimate(meta.locationEstimate());
        session.setUserAgent(meta.userAgent());
        session.setLastActiveAt(now);
        session.setExpiresAt(null);
        session.setIsRevoked(false);
        session.setRevokedAt(null);
        return userSessionRepository.saveAndFlush(session);
    }

    private void recordSecurityEvent(User user, Organization org, String email, SecurityEventType type,
                                     HttpServletRequest httpRequest, String details) {
        DeviceMetadata meta = parseDeviceMetadata(httpRequest);
        userSecurityEventRepository.save(UserSecurityEvent.builder()
                .user(user)
                .organization(org)
                .email(email)
                .eventType(type)
                .deviceName(meta.deviceName())
                .browser(meta.browser())
                .osName(meta.osName())
                .ipAddress(meta.ipAddress())
                .locationEstimate(meta.locationEstimate())
                .details(details)
                .build());
    }

    private void verifyCurrentPassword(String rawPassword, User user) {
        if (rawPassword == null || rawPassword.isBlank() || !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
    }

    private UserProfile getOrCreateUserProfile(User user) {
        return userProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> userProfileRepository.save(UserProfile.builder().user(user).build()));
    }

    private String resolveCurrentSessionHash(HttpServletRequest httpRequest) {
        if (httpRequest == null) return null;
        HttpSession session = httpRequest.getSession(false);
        if (session == null || session.getId() == null) return null;
        return sha256Hex(session.getId());
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String safeText(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    private static DeviceMetadata parseDeviceMetadata(HttpServletRequest req) {
        if (req == null) {
            return new DeviceMetadata("Unknown Device", "Unknown Browser", "Unknown OS", "127.0.0.1", "Local Network", "");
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

        String device = (lower.contains("mobile") || lower.contains("android") || lower.contains("iphone"))
                ? "Mobile Device (" + os + ")"
                : "Desktop (" + os + ")";

        String ip = req.getRemoteAddr();
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            ip = forwarded.split(",")[0].trim();
        }
        if (ip == null || ip.isBlank()) ip = "127.0.0.1";

        String location = ("127.0.0.1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip) || ip.startsWith("192.168.") || ip.startsWith("10."))
                ? "Localhost / Private Network"
                : "Estimated from IP";

        return new DeviceMetadata(device, browser, os, ip, location, safeUa);
    }

    private record DeviceMetadata(String deviceName, String browser, String osName,
                                  String ipAddress, String locationEstimate, String userAgent) {}
}
