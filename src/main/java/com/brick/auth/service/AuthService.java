package com.brick.auth.service;

import com.brick.auth.dto.AuthResponse;
import com.brick.auth.dto.FirstLoginPasswordRequest;
import com.brick.auth.dto.LoginRequest;
import com.brick.auth.dto.UserProfileDto;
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

    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        log.info("Processing login request for email: {}", normalizedEmail);

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
            );

            httpRequest.getSession(true);
            httpRequest.changeSessionId();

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
            ResolvedAccessLevel resolvedLevel = resolveAccessLevelForUser(userDetails.getActiveOrganizationId(), userDetails.getId(), userDetails.isPlatformAdmin());

            UserProfileDto profile = UserProfileDto.builder()
                    .id(userDetails.getId())
                    .fullName(userDetails.getFullName())
                    .email(userDetails.getEmail())
                    .status(userDetails.getStatus())
                    .activeOrganizationId(userDetails.getActiveOrganizationId())
                    .activeOrganizationName(userDetails.getActiveOrganizationName())
                    .accountType(activeOrg != null && activeOrg.getAccountType() != null ? activeOrg.getAccountType() : "ORGANIZATION")
                    .role(userDetails.getActiveRole())
                    .accessLevelCode(resolvedLevel.code())
                    .accessLevelName(resolvedLevel.name())
                    .roleTitle(identity.roleTitle())
                    .jobTitle(identity.jobTitle())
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
        ResolvedAccessLevel resolvedLevel = resolveAccessLevelForUser(userDetails.getActiveOrganizationId(), user.getId(), user.isPlatformAdmin());
        Organization activeOrg = userDetails.getActiveOrganizationId() != null
                ? organizationRepository.findById(userDetails.getActiveOrganizationId()).orElse(null)
                : null;

        return UserProfileDto.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .status(user.getStatus())
                .activeOrganizationId(userDetails.getActiveOrganizationId())
                .activeOrganizationName(userDetails.getActiveOrganizationName())
                .accountType(activeOrg != null && activeOrg.getAccountType() != null ? activeOrg.getAccountType() : "ORGANIZATION")
                .role(userDetails.getActiveRole())
                .accessLevelCode(resolvedLevel.code())
                .accessLevelName(resolvedLevel.name())
                .roleTitle(identity.roleTitle())
                .jobTitle(identity.jobTitle())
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
