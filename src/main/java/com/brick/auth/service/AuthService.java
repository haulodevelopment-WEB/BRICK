package com.brick.auth.service;

import com.brick.auth.dto.AuthResponse;
import com.brick.auth.dto.FirstLoginPasswordRequest;
import com.brick.auth.dto.LoginRequest;
import com.brick.auth.dto.OrganizationMembershipDto;
import com.brick.auth.dto.UserProfileDto;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.common.validation.PasswordPolicyValidator;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.service.ProfileSecurityService;
import com.brick.security.AccessScopeService;
import com.brick.security.AccessScopeService.ResolvedAccessLevel;
import com.brick.security.CustomUserDetails;
import com.brick.security.OrganizationAccessService;
import com.brick.security.SecurityUtils;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final EmployeeRepository employeeRepository;
    private final ProfileSecurityService profileSecurityService;
    private final OrganizationAccessService accessService;
    private final AccessScopeService accessScopeService;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;

    public UserProfileDto authenticateAfterRegistration(
            String email,
            String rawPassword,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResponse response = login(
                LoginRequest.builder().email(email).password(rawPassword).build(),
                httpRequest,
                httpResponse
        );
        return response.getUser();
    }

    private void rotateCsrfToken(HttpServletRequest request, HttpServletResponse response) {
        CookieCsrfTokenRepository repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        CsrfToken newToken = repo.generateToken(request);
        repo.saveToken(newToken, request, response);
        request.setAttribute(CsrfToken.class.getName(), newToken);
    }

    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        log.info("Processing login request for email: {}", normalizedEmail);

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
            );

            httpRequest.getSession(true);
            httpRequest.changeSessionId();
            rotateCsrfToken(httpRequest, httpResponse);

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, httpRequest, httpResponse);

            CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

            // Update last login timestamp & record session/login history
            Organization activeOrg = userDetails.getActiveOrganizationId() != null
                    ? organizationRepository.findById(userDetails.getActiveOrganizationId()).orElse(null)
                    : null;
            User dbUser = userRepository.findById(userDetails.getId()).orElse(null);
            if (dbUser != null) {
                dbUser.setLastLoginAt(Instant.now());
                userRepository.save(dbUser);
                profileSecurityService.recordSuccessfulLogin(dbUser, activeOrg, "PASSWORD", null, httpRequest);
            }

            ResolvedIdentity identity = resolveUserIdentity(userDetails.getId(), userDetails.getActiveOrganizationId());
            String accountType = activeOrg != null && activeOrg.getAccountType() != null ? activeOrg.getAccountType() : "ORGANIZATION";
            boolean isPersonal = "PERSONAL".equalsIgnoreCase(accountType);
            ResolvedAccessLevel resolvedLevel = isPersonal ? null
                    : resolveAccessLevelForUser(userDetails.getActiveOrganizationId(), userDetails.getId(), userDetails.isPlatformAdmin());

            UserProfileDto profile = UserProfileDto.builder()
                    .id(userDetails.getId())
                    .fullName(userDetails.getFullName())
                    .email(userDetails.getEmail())
                    .status(userDetails.getStatus())
                    .activeOrganizationId(userDetails.getActiveOrganizationId())
                    .activeOrganizationName(userDetails.getActiveOrganizationName())
                    .accountType(accountType)
                    .role(isPersonal ? null : userDetails.getActiveRole())
                    .accessLevelCode(isPersonal ? null : resolvedLevel.code())
                    .accessLevelName(isPersonal ? null : resolvedLevel.name())
                    .roleTitle(isPersonal ? null : identity.roleTitle())
                    .jobTitle(isPersonal && isInternalOwnerTitle(identity.jobTitle()) ? null : identity.jobTitle())
                    .platformAdmin(userDetails.isPlatformAdmin())
                    .mustChangePassword(dbUser != null && dbUser.isMustChangePassword())
                    .mustCompleteProfile(dbUser != null && dbUser.isOnboardingProfileRequired())
                    .initials(UserProfileDto.computeInitials(userDetails.getFullName()))
                    .avatarUrl(identity.avatarUrl())
                    .build();

            log.info("User {} successfully authenticated in org {}", userDetails.getId(), userDetails.getActiveOrganizationId());
            return AuthResponse.builder()
                    .authenticated(true)
                    .user(profile)
                    .build();

        } catch (BadCredentialsException e) {
            log.warn("Invalid credentials for email: {}", normalizedEmail);
            profileSecurityService.recordFailedLogin(normalizedEmail, null, "INVALID_CREDENTIALS", "PASSWORD", httpRequest);
            throw new BadCredentialsException("Invalid email or password");
        } catch (DisabledException | LockedException e) {
            log.warn("Login blocked for disabled/locked account {}: {}", normalizedEmail, e.getMessage());
            String code = (e instanceof LockedException) ? "ACCOUNT_LOCKED" : "ACCOUNT_DISABLED";
            profileSecurityService.recordFailedLogin(normalizedEmail, null, code, "PASSWORD", httpRequest);
            throw e;
        } catch (AuthenticationException e) {
            log.warn("Authentication failed for email {}: {}", normalizedEmail, e.getMessage());
            profileSecurityService.recordFailedLogin(normalizedEmail, null, "AUTH_FAILED", "PASSWORD", httpRequest);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public UserProfileDto getCurrentUserProfile() {
        CustomUserDetails userDetails = SecurityUtils.getRequiredAuthenticatedUser();

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new UnauthorizedException("User record not found"));

        if (!accessService.isUserSessionAccountActive(user.getId(), userDetails.getActiveOrganizationId())) {
            throw new ForbiddenException("Your account or workspace membership is suspended or deactivated");
        }

        ResolvedIdentity identity = resolveUserIdentity(user.getId(), userDetails.getActiveOrganizationId());
        Organization activeOrg = userDetails.getActiveOrganizationId() != null
                ? organizationRepository.findById(userDetails.getActiveOrganizationId()).orElse(null)
                : null;
        String accountType = activeOrg != null && activeOrg.getAccountType() != null ? activeOrg.getAccountType() : "ORGANIZATION";
        boolean isPersonal = "PERSONAL".equalsIgnoreCase(accountType);
        ResolvedAccessLevel resolvedLevel = isPersonal ? null
                : resolveAccessLevelForUser(userDetails.getActiveOrganizationId(), user.getId(), user.isPlatformAdmin());

        return UserProfileDto.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .status(user.getStatus())
                .activeOrganizationId(userDetails.getActiveOrganizationId())
                .activeOrganizationName(activeOrg != null && activeOrg.getName() != null ? activeOrg.getName() : userDetails.getActiveOrganizationName())
                .accountType(accountType)
                .role(isPersonal ? null : userDetails.getActiveRole())
                .accessLevelCode(isPersonal ? null : resolvedLevel.code())
                .accessLevelName(isPersonal ? null : resolvedLevel.name())
                .roleTitle(isPersonal ? null : identity.roleTitle())
                .jobTitle(isPersonal && isInternalOwnerTitle(identity.jobTitle()) ? null : identity.jobTitle())
                .platformAdmin(user.isPlatformAdmin())
                .mustChangePassword(user.isMustChangePassword())
                .mustCompleteProfile(user.isOnboardingProfileRequired())
                .initials(UserProfileDto.computeInitials(user.getFullName()))
                .avatarUrl(identity.avatarUrl())
                .build();
    }

    @Transactional
    public UserProfileDto updateFirstLoginPassword(FirstLoginPasswordRequest request) {
        CustomUserDetails userDetails = SecurityUtils.getRequiredAuthenticatedUser();
        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new UnauthorizedException("User record not found"));

        if (request == null || request.getNewPassword() == null || !request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirmation do not match");
        }
        PasswordPolicyValidator.validate(request.getNewPassword());
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Please choose a new password different from your temporary password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        return getCurrentUserProfile();
    }

    @Transactional(readOnly = true)
    public java.util.List<OrganizationMembershipDto> listActiveOrganizations() {
        CustomUserDetails userDetails = SecurityUtils.getRequiredAuthenticatedUser();
        UUID activeOrgId = userDetails.getActiveOrganizationId();
        return membershipRepository.findActiveMembershipsByUserId(userDetails.getId(), MembershipStatus.ACTIVE)
                .stream()
                .map(m -> OrganizationMembershipDto.builder()
                        .organizationId(m.getOrganization().getId())
                        .name(m.getOrganization().getName())
                        .accountType(m.getOrganization().getAccountType() != null ? m.getOrganization().getAccountType() : "ORGANIZATION")
                        .role(m.getRole())
                        .active(m.getOrganization().getId().equals(activeOrgId))
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationMembershipDto switchOrganization(UUID targetOrgId, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        if (targetOrgId == null) {
            throw new BadRequestException("Organization ID is required");
        }
        CustomUserDetails current = SecurityUtils.getRequiredAuthenticatedUser();
        User user = userRepository.findById(current.getId())
                .orElseThrow(() -> new UnauthorizedException("User record not found"));

        OrganizationMembership membership = membershipRepository.findByOrganizationIdAndUserId(targetOrgId, user.getId())
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE
                        && m.getOrganization() != null
                        && m.getOrganization().getStatus() == OrganizationStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenException("You do not have an active membership in this organization"));

        Organization targetOrg = membership.getOrganization();
        CustomUserDetails updatedDetails = CustomUserDetails.create(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getStatus(),
                targetOrg.getId(),
                targetOrg.getName(),
                membership.getRole(),
                user.isPlatformAdmin()
        );

        Authentication updatedAuth = new UsernamePasswordAuthenticationToken(
                updatedDetails,
                null,
                updatedDetails.getAuthorities()
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(updatedAuth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        return OrganizationMembershipDto.builder()
                .organizationId(targetOrg.getId())
                .name(targetOrg.getName())
                .accountType(targetOrg.getAccountType() != null ? targetOrg.getAccountType() : "ORGANIZATION")
                .role(membership.getRole())
                .active(true)
                .build();
    }

    private ResolvedAccessLevel resolveAccessLevelForUser(UUID orgId, UUID userId, boolean platformAdmin) {
        if (orgId != null) {
            Organization org = organizationRepository.findById(orgId).orElse(null);
            User user = userRepository.findById(userId).orElse(null);
            if (org != null && user != null) {
                return accessScopeService.resolveAccessLevel(org, user);
            }
        }
        if (platformAdmin) {
            return new ResolvedAccessLevel("PLATFORM_ADMIN", "Platform Administrator", 99);
        }
        return new ResolvedAccessLevel("L1", "BRICK Member", 1);
    }

    private static boolean isInternalOwnerTitle(String title) {
        if (title == null) return false;
        String t = title.trim();
        return t.isEmpty() || t.equalsIgnoreCase("Owner") || t.equalsIgnoreCase("Organization Owner");
    }

    private record ResolvedIdentity(String avatarUrl, String roleTitle, String jobTitle) {}

    private ResolvedIdentity resolveUserIdentity(UUID userId, UUID orgId) {
        String profileAvatar = userProfileRepository.findByUserId(userId)
                .map(UserProfile::getAvatarUrl)
                .filter(url -> url != null && !url.isBlank())
                .orElse(null);
        Employee emp = (orgId != null)
                ? employeeRepository.findByOrganizationIdAndUserId(orgId, userId).orElse(null)
                : null;
        String avatarUrl = profileAvatar;
        if (avatarUrl == null && emp != null && emp.getAvatarUrl() != null && !emp.getAvatarUrl().isBlank()) {
            avatarUrl = emp.getAvatarUrl();
        }
        String roleTitle = emp != null ? emp.getRoleTitle() : null;
        String jobTitle = emp != null ? emp.getJobTitle() : null;
        return new ResolvedIdentity(avatarUrl, roleTitle, jobTitle);
    }
}
