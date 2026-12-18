package com.brick.calendar.service;

import com.brick.activity.service.AuditLogService;
import com.brick.calendar.config.GoogleCalendarProperties;
import com.brick.calendar.dto.GoogleConnectInitResponseDto;
import com.brick.calendar.dto.GoogleConnectInitResponseDto.ScopeExplanationDto;
import com.brick.calendar.dto.GoogleOAuthAppConfigDto;
import com.brick.calendar.dto.SaveGoogleOAuthAppConfigRequest;
import com.brick.calendar.entity.*;
import com.brick.calendar.enums.CalendarProvider;
import com.brick.calendar.enums.IntegrationConnectionStatus;
import com.brick.calendar.enums.SyncDirection;
import com.brick.calendar.repository.*;
import com.brick.calendar.security.TokenEncryptionService;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleCalendarListItem;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleTokenResponse;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.hibernate.Hibernate;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class GoogleOAuthService {

    public static final String SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email";
    public static final String SCOPE_CALENDAR_READONLY = "https://www.googleapis.com/auth/calendar.readonly";
    public static final String SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events";

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarApiClient apiClient;
    private final TokenEncryptionService encryptionService;
    private final OrganizationAccessService accessService;
    private final CalendarOAuthStateRepository oauthStateRepository;
    private final CalendarIntegrationRepository integrationRepository;
    private final CalendarProviderConfigRepository providerConfigRepository;
    private final CalendarSyncSettingsRepository syncSettingsRepository;
    private final ExternalCalendarRepository externalCalendarRepository;
    private final CalendarSourceRepository calendarSourceRepository;
    private final AuditLogService auditLogService;
    private final PlatformTransactionManager transactionManager;

    private final SecureRandom secureRandom = new SecureRandom();

    private record ResolvedOAuthConfig(
            String clientId,
            String clientSecret,
            String redirectUri,
            String source,
            Instant updatedAt
    ) {
        boolean isConfigured() {
            return clientId != null && !clientId.isBlank()
                    && clientSecret != null && !clientSecret.isBlank();
        }
    }

    @Transactional(readOnly = true)
    public GoogleOAuthAppConfigDto getOAuthAppConfigStatus() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        ResolvedOAuthConfig resolved = resolveOAuthAppConfig(ctx.organization());
        boolean canManage = accessService.canManageOrganizationAdmin(ctx);

        return GoogleOAuthAppConfigDto.builder()
                .configured(resolved.isConfigured())
                .source(resolved.source())
                .canManage(canManage)
                .clientId(resolved.clientId())
                .hasClientSecret(hasText(resolved.clientSecret()))
                .maskedClientSecret(maskSecret(resolved.clientSecret()))
                .redirectUri(resolved.redirectUri())
                .defaultRedirectUri(properties.getRedirectUri())
                .updatedAt(resolved.updatedAt())
                .build();
    }

    @Transactional
    public GoogleOAuthAppConfigDto saveOAuthAppConfig(SaveGoogleOAuthAppConfigRequest request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.canManageOrganizationAdmin(ctx)) {
            throw new ForbiddenException("Only organization Owners or Admins can configure Google OAuth credentials");
        }
        if (request == null) {
            throw new BadRequestException("OAuth configuration payload is required");
        }
        String clientId = trimToNull(request.getClientId());
        if (clientId == null) {
            throw new BadRequestException("Google OAuth Client ID is required");
        }

        CalendarProviderConfig config = providerConfigRepository
                .findByOrganizationIdAndProvider(ctx.organization().getId(), CalendarProvider.GOOGLE)
                .orElseGet(() -> CalendarProviderConfig.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .provider(CalendarProvider.GOOGLE)
                        .build());

        String rawSecret = trimToNull(request.getClientSecret());
        String encryptedSecret;
        if (rawSecret != null) {
            encryptedSecret = encryptionService.encrypt(rawSecret);
        } else if (hasText(config.getClientSecretEncrypted())) {
            encryptedSecret = config.getClientSecretEncrypted();
        } else {
            throw new BadRequestException("Google OAuth Client Secret is required");
        }

        String redirectOverride = validateRedirectUri(trimToNull(request.getRedirectUri()));

        config.setClientId(clientId);
        config.setClientSecretEncrypted(encryptedSecret);
        config.setRedirectUri(redirectOverride);
        config.setConfiguredByUser(ctx.user());
        CalendarProviderConfig saved = providerConfigRepository.save(config);

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "GOOGLE_OAUTH_APP_CONFIGURED", "CALENDAR_PROVIDER_CONFIG", saved.getId(), null,
                Map.of("provider", "GOOGLE", "clientId", saved.getClientId(),
                        "hasRedirectOverride", saved.getRedirectUri() != null),
                null);

        return GoogleOAuthAppConfigDto.builder()
                .configured(true)
                .source("ORGANIZATION_DB")
                .canManage(true)
                .clientId(saved.getClientId())
                .hasClientSecret(true)
                .maskedClientSecret(maskSecret(rawSecret != null ? rawSecret : encryptionService.decrypt(encryptedSecret)))
                .redirectUri(saved.getRedirectUri() != null ? saved.getRedirectUri() : properties.getRedirectUri())
                .defaultRedirectUri(properties.getRedirectUri())
                .updatedAt(saved.getUpdatedAt())
                .build();
    }

    @Transactional
    public GoogleOAuthAppConfigDto deleteOAuthAppConfig() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.canManageOrganizationAdmin(ctx)) {
            throw new ForbiddenException("Only organization Owners or Admins can remove Google OAuth credentials");
        }
        providerConfigRepository.findByOrganizationIdAndProvider(ctx.organization().getId(), CalendarProvider.GOOGLE)
                .ifPresent(existing -> {
                    providerConfigRepository.delete(existing);
                    auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                            "GOOGLE_OAUTH_APP_CONFIG_REMOVED", "CALENDAR_PROVIDER_CONFIG", existing.getId(), null,
                            Map.of("provider", "GOOGLE"), null);
                });
        return getOAuthAppConfigStatus();
    }

    @Transactional
    public GoogleConnectInitResponseDto initiateConnection(
            boolean includeRead,
            boolean includeWrite,
            boolean includeDelete,
            String redirectAfterConnect) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        oauthStateRepository.deleteByExpiresAtBefore(Instant.now());

        ResolvedOAuthConfig appConfig = resolveOAuthAppConfig(ctx.organization());
        boolean canManage = accessService.canManageOrganizationAdmin(ctx);
        List<ScopeExplanationDto> scopeExplanations = buildScopeExplanations(includeRead, includeWrite, includeDelete);
        if (!appConfig.isConfigured()) {
            String message = canManage
                    ? "Google OAuth credentials are not configured yet. Enter your Google Cloud Client ID and Client Secret below (redirect URI "
                            + appConfig.redirectUri() + ") to connect."
                    : "Google OAuth credentials are not configured for this workspace. Ask your Workspace Owner or Admin to configure Google Calendar OAuth credentials.";
            return GoogleConnectInitResponseDto.builder()
                    .configured(false)
                    .canManageConfig(canManage)
                    .redirectUri(appConfig.redirectUri())
                    .authorizationUrl(null)
                    .state(null)
                    .message(message)
                    .scopes(scopeExplanations)
                    .build();
        }

        String stateToken = generateRandomUrlSafe(32);
        String codeVerifier = generateRandomUrlSafe(48);
        String codeChallenge = createS256CodeChallenge(codeVerifier);

        CalendarOAuthState stateEntity = CalendarOAuthState.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .provider(CalendarProvider.GOOGLE)
                .stateToken(stateToken)
                .codeVerifier(codeVerifier)
                .redirectAfterConnect(redirectAfterConnect != null && !redirectAfterConnect.isBlank()
                        ? redirectAfterConnect
                        : "/pages/calendar/calendar-page/calendar.html")
                .redirectUriUsed(appConfig.redirectUri())
                .requestedRead(includeRead)
                .requestedWrite(includeWrite)
                .requestedDelete(includeDelete)
                .expiresAt(Instant.now().plusSeconds(900))
                .build();
        oauthStateRepository.save(stateEntity);

        String scopesJoined = String.join(" ",
                scopeExplanations.stream().map(ScopeExplanationDto::getScope).distinct().toList());

        String authUrl = properties.getAuthBaseUrl()
                + "?client_id=" + urlEncode(appConfig.clientId())
                + "&redirect_uri=" + urlEncode(appConfig.redirectUri())
                + "&response_type=code"
                + "&scope=" + urlEncode(scopesJoined)
                + "&state=" + urlEncode(stateToken)
                + "&access_type=offline"
                + "&prompt=consent"
                + "&code_challenge=" + urlEncode(codeChallenge)
                + "&code_challenge_method=S256";

        return GoogleConnectInitResponseDto.builder()
                .configured(true)
                .canManageConfig(canManage)
                .redirectUri(appConfig.redirectUri())
                .authorizationUrl(authUrl)
                .state(stateToken)
                .message("Ready to connect Google Calendar")
                .scopes(scopeExplanations)
                .build();
    }

    @Transactional
    public CalendarIntegration completeOAuthCallback(String code, String stateToken) {
        if (code == null || code.isBlank() || stateToken == null || stateToken.isBlank()) {
            throw new BadRequestException("Missing Google authorization code or state parameter");
        }

        CalendarOAuthState oauthState = runInNewTransaction(() -> {
            CalendarOAuthState st = oauthStateRepository.findByStateToken(stateToken)
                    .orElseThrow(() -> new BadRequestException("Invalid or already-used Google OAuth state"));
            Hibernate.initialize(st.getOrganization());
            Hibernate.initialize(st.getUser());
            oauthStateRepository.delete(st);
            oauthStateRepository.flush();
            return st;
        });

        if (oauthState.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Google OAuth authorization session expired; please try connecting again");
        }

        Organization org = oauthState.getOrganization();
        User user = oauthState.getUser();
        ResolvedOAuthConfig appConfig = resolveOAuthAppConfig(org);
        if (!appConfig.isConfigured()) {
            throw new BadRequestException("Google OAuth credentials are not configured for this workspace");
        }

        String redirectUri = hasText(oauthState.getRedirectUriUsed())
                ? oauthState.getRedirectUriUsed()
                : appConfig.redirectUri();

        GoogleTokenResponse tokenResp = apiClient.exchangeAuthorizationCode(
                code,
                oauthState.getCodeVerifier(),
                redirectUri,
                appConfig.clientId(),
                appConfig.clientSecret());

        if (tokenResp == null || tokenResp.accessToken() == null || tokenResp.accessToken().isBlank()) {
            throw new BadRequestException("Google did not return an access token");
        }

        String accountEmail = apiClient.fetchUserEmail(tokenResp.accessToken());

        CalendarIntegration integration = integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(org.getId(), user.getId(), CalendarProvider.GOOGLE)
                .orElseGet(() -> CalendarIntegration.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .user(user)
                        .provider(CalendarProvider.GOOGLE)
                        .build());

        integration.setAccountEmail(accountEmail != null ? accountEmail : user.getEmail());
        integration.setAccessTokenEncrypted(encryptionService.encrypt(tokenResp.accessToken()));
        if (tokenResp.refreshToken() != null && !tokenResp.refreshToken().isBlank()) {
            integration.setRefreshTokenEncrypted(encryptionService.encrypt(tokenResp.refreshToken()));
        }
        long expiresIn = tokenResp.expiresInSeconds() != null ? tokenResp.expiresInSeconds() : 3600L;
        integration.setTokenExpiresAt(Instant.now().plusSeconds(expiresIn));
        integration.setOauthScope(tokenResp.scope());
        integration.setConnectionStatus(IntegrationConnectionStatus.CONNECTED);
        integration.setConnectedAt(Instant.now());
        integration.setDisconnectedAt(null);
        integration.setLastError(null);
        integration = integrationRepository.save(integration);

        ensureSyncSettings(integration, oauthState);
        syncExternalCalendarsList(integration, tokenResp.accessToken());
        upsertGoogleCalendarSource(org, integration);

        auditLogService.record(org, user, null, "GOOGLE_CALENDAR_CONNECTED", "CALENDAR_INTEGRATION",
                integration.getId(), null, Map.of("accountEmail", integration.getAccountEmail()), null);

        return integration;
    }

    @Transactional
    public void disconnectGoogleForCurrentUser() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarIntegration integration = integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE)
                .orElseThrow(() -> new BadRequestException("No Google Calendar integration found for this account"));

        String accessToken = encryptionService.decrypt(integration.getAccessTokenEncrypted());
        String refreshToken = encryptionService.decrypt(integration.getRefreshTokenEncrypted());
        apiClient.revokeToken(refreshToken != null ? refreshToken : accessToken);

        integration.setAccessTokenEncrypted(null);
        integration.setRefreshTokenEncrypted(null);
        integration.setTokenExpiresAt(null);
        integration.setConnectionStatus(IntegrationConnectionStatus.DISCONNECTED);
        integration.setDisconnectedAt(Instant.now());
        integration.setLastError(null);
        integrationRepository.save(integration);

        calendarSourceRepository.findByOrganizationIdAndCode(ctx.organization().getId(), "google")
                .ifPresent(src -> {
                    src.setIsActive(false);
                    src.setAccountEmail(null);
                    calendarSourceRepository.save(src);
                });

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "GOOGLE_CALENDAR_DISCONNECTED",
                "CALENDAR_INTEGRATION", integration.getId(), null, Map.of("provider", "GOOGLE"), null);
    }

    @Transactional
    public String getValidAccessToken(CalendarIntegration integration) {
        if (integration.getConnectionStatus() != IntegrationConnectionStatus.CONNECTED) {
            throw new BadRequestException("Google Calendar is not currently connected");
        }
        String accessToken = encryptionService.decrypt(integration.getAccessTokenEncrypted());
        Instant expiresAt = integration.getTokenExpiresAt();
        if (accessToken != null && expiresAt != null && expiresAt.isAfter(Instant.now().plusSeconds(60))) {
            return accessToken;
        }

        String refreshToken = encryptionService.decrypt(integration.getRefreshTokenEncrypted());
        if (refreshToken == null || refreshToken.isBlank()) {
            markTokenExpiredInNewTransaction(integration.getId(),
                    "Google authorization expired; please reconnect your account.");
            throw new BadRequestException("Google access token expired and no refresh token is available");
        }

        try {
            ResolvedOAuthConfig appConfig = resolveOAuthAppConfig(integration.getOrganization());
            if (!appConfig.isConfigured()) {
                throw new BadRequestException("Google OAuth credentials are not configured for this workspace");
            }
            GoogleTokenResponse refreshed = apiClient.refreshAccessToken(
                    refreshToken,
                    appConfig.clientId(),
                    appConfig.clientSecret());
            if (refreshed.accessToken() == null || refreshed.accessToken().isBlank()) {
                throw new BadRequestException("Empty access token received while refreshing");
            }
            integration.setAccessTokenEncrypted(encryptionService.encrypt(refreshed.accessToken()));
            if (refreshed.refreshToken() != null && !refreshed.refreshToken().isBlank()) {
                integration.setRefreshTokenEncrypted(encryptionService.encrypt(refreshed.refreshToken()));
            }
            long expiresIn = refreshed.expiresInSeconds() != null ? refreshed.expiresInSeconds() : 3600L;
            integration.setTokenExpiresAt(Instant.now().plusSeconds(expiresIn));
            integration.setLastError(null);
            integrationRepository.save(integration);
            return refreshed.accessToken();
        } catch (Exception e) {
            markTokenExpiredInNewTransaction(integration.getId(), "Token refresh failed: " + e.getMessage());
            throw new BadRequestException("Failed to refresh Google authorization: " + e.getMessage());
        }
    }

    private <T> T runInNewTransaction(java.util.function.Supplier<T> work) {
        TransactionTemplate tpl = new TransactionTemplate(transactionManager);
        tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tpl.execute(status -> work.get());
    }

    private void markTokenExpiredInNewTransaction(UUID integrationId, String message) {
        runInNewTransaction(() -> {
            integrationRepository.findById(integrationId).ifPresent(fresh -> {
                fresh.setConnectionStatus(IntegrationConnectionStatus.TOKEN_EXPIRED);
                fresh.setLastError(message);
                integrationRepository.save(fresh);
            });
            return null;
        });
    }

    public List<ExternalCalendar> syncExternalCalendarsList(CalendarIntegration integration, String accessToken) {
        List<GoogleCalendarListItem> googleCals = apiClient.listCalendars(accessToken);
        List<ExternalCalendar> existing = externalCalendarRepository
                .findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(integration.getId());
        boolean hasAnySelected = existing.stream().anyMatch(ExternalCalendar::isSelected);
        boolean hasPublishTarget = existing.stream().anyMatch(ExternalCalendar::isPublishTarget);

        List<ExternalCalendar> saved = new ArrayList<>();
        for (GoogleCalendarListItem item : googleCals) {
            ExternalCalendar cal = externalCalendarRepository
                    .findByIntegrationIdAndExternalCalendarId(integration.getId(), item.id())
                    .orElseGet(() -> ExternalCalendar.builder()
                            .id(UUID.randomUUID())
                            .integration(integration)
                            .organization(integration.getOrganization())
                            .externalCalendarId(item.id())
                            .build());
            cal.setCalendarName(item.summary() != null && !item.summary().isBlank() ? item.summary() : item.id());
            cal.setCalendarTimezone(item.timeZone() != null && !item.timeZone().isBlank() ? item.timeZone() : "UTC");
            cal.setColorHex(item.backgroundColor() != null && !item.backgroundColor().isBlank() ? item.backgroundColor() : "#3B82F6");
            cal.setPrimary(item.primary());
            if (!hasAnySelected && item.primary()) {
                cal.setSelected(true);
                cal.setVisible(true);
                cal.setSyncEnabled(true);
            }
            if (!hasPublishTarget && item.primary()) {
                cal.setPublishTarget(true);
            }
            saved.add(externalCalendarRepository.save(cal));
        }

        if (!saved.isEmpty() && saved.stream().noneMatch(ExternalCalendar::isPublishTarget)) {
            ExternalCalendar first = saved.get(0);
            first.setSelected(true);
            first.setPublishTarget(true);
            externalCalendarRepository.save(first);
        }
        return saved;
    }

    private void ensureSyncSettings(CalendarIntegration integration, CalendarOAuthState state) {
        CalendarSyncSettings settings = syncSettingsRepository.findByIntegrationId(integration.getId())
                .orElseGet(() -> CalendarSyncSettings.builder()
                        .id(UUID.randomUUID())
                        .integration(integration)
                        .syncProjects(true)
                        .syncTasks(true)
                        .syncMilestones(true)
                        .syncMeetings(true)
                        .syncPersonalEvents(false)
                        .syncLeave(false)
                        .syncTeamEvents(true)
                        .syncDirection(state.isRequestedRead() && state.isRequestedWrite()
                                ? SyncDirection.BIDIRECTIONAL
                                : (state.isRequestedRead() && !state.isRequestedWrite() ? SyncDirection.PULL : SyncDirection.PUSH))
                        .syncDeletions(state.isRequestedDelete())
                        .minimalDescriptions(true)
                        .autoSyncEnabled(true)
                        .build());
        syncSettingsRepository.save(settings);
    }

    private void upsertGoogleCalendarSource(Organization org, CalendarIntegration integration) {
        CalendarSource src = calendarSourceRepository.findByOrganizationIdAndCode(org.getId(), "google")
                .orElseGet(() -> CalendarSource.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .code("google")
                        .name("Google Calendar")
                        .colorDot("#3B82F6")
                        .isDefault(false)
                        .build());
        src.setName("Google Calendar");
        src.setAccountEmail(integration.getAccountEmail());
        src.setIsActive(true);
        calendarSourceRepository.save(src);
    }

    private List<ScopeExplanationDto> buildScopeExplanations(boolean read, boolean write, boolean del) {
        List<ScopeExplanationDto> list = new ArrayList<>();
        list.add(ScopeExplanationDto.builder()
                .scope(SCOPE_EMAIL)
                .label("Google account email")
                .reason("Displays which Google account is connected to your BRICK profile.")
                .build());
        if (write || del) {
            list.add(ScopeExplanationDto.builder()
                    .scope(SCOPE_CALENDAR_EVENTS)
                    .label("Create & update calendar events")
                    .reason(del
                            ? "Publishes BRICK projects, tasks, milestones, and meetings to Google Calendar and removes cancelled items when deletion sync is enabled."
                            : "Publishes BRICK projects, tasks, milestones, and meetings to your selected Google calendar.")
                    .build());
        } else if (read) {
            list.add(ScopeExplanationDto.builder()
                    .scope(SCOPE_CALENDAR_READONLY)
                    .label("Read calendar events")
                    .reason("Imports external Google Calendar events into BRICK as read-only external items.")
                    .build());
        }
        return list;
    }

    private String generateRandomUrlSafe(int numBytes) {
        byte[] bytes = new byte[numBytes];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String createS256CodeChallenge(String verifier) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to create PKCE challenge", e);
        }
    }

    private ResolvedOAuthConfig resolveOAuthAppConfig(Organization org) {
        if (org != null) {
            Optional<CalendarProviderConfig> dbCfgOpt = providerConfigRepository
                    .findByOrganizationIdAndProvider(org.getId(), CalendarProvider.GOOGLE);
            if (dbCfgOpt.isPresent()) {
                CalendarProviderConfig dbCfg = dbCfgOpt.get();
                String decryptedSecret = encryptionService.decrypt(dbCfg.getClientSecretEncrypted());
                if (hasText(dbCfg.getClientId()) && hasText(decryptedSecret)) {
                    String effectiveRedirect = hasText(dbCfg.getRedirectUri())
                            ? dbCfg.getRedirectUri().trim()
                            : properties.getRedirectUri();
                    return new ResolvedOAuthConfig(
                            dbCfg.getClientId().trim(),
                            decryptedSecret.trim(),
                            effectiveRedirect,
                            "ORGANIZATION_DB",
                            dbCfg.getUpdatedAt());
                }
            }
        }
        if (properties.isOAuthConfigured()) {
            return new ResolvedOAuthConfig(
                    properties.getClientId().trim(),
                    properties.getClientSecret().trim(),
                    properties.getRedirectUri(),
                    "SERVER_ENV",
                    null);
        }
        return new ResolvedOAuthConfig(null, null, properties.getRedirectUri(), "NONE", null);
    }

    private String validateRedirectUri(String redirectUri) {
        if (redirectUri == null) {
            return null;
        }
        try {
            URI parsed = URI.create(redirectUri);
            String scheme = parsed.getScheme() != null ? parsed.getScheme().toLowerCase(Locale.ROOT) : "";
            if ((!scheme.equals("http") && !scheme.equals("https")) || parsed.getHost() == null || parsed.getHost().isBlank()) {
                throw new BadRequestException("Redirect URI must be a valid http(s) URL");
            }
            return parsed.toString();
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Redirect URI must be a valid URL");
        }
    }

    private String maskSecret(String secret) {
        if (!hasText(secret)) {
            return null;
        }
        String trimmed = secret.trim();
        if (trimmed.length() <= 4) {
            return "••••";
        }
        return "••••••••" + trimmed.substring(trimmed.length() - 4);
    }

    private boolean hasText(String val) {
        return val != null && !val.isBlank();
    }

    private String trimToNull(String val) {
        if (val == null) {
            return null;
        }
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
