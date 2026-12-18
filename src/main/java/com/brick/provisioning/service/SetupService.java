package com.brick.provisioning.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.organization.entity.*;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.provisioning.dto.RegisterRequestDto;
import com.brick.provisioning.dto.SetupRequest;
import com.brick.provisioning.dto.SetupStatusResponse;
import com.brick.security.service.RoleManagementService;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class SetupService implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final LegalAcceptanceRepository legalAcceptanceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityService activityService;
    private final RoleManagementService roleManagementService;

    @Value("${SETUP_ORG_NAME:}")
    private String envOrgName;

    @Value("${SETUP_ADMIN_NAME:}")
    private String envAdminName;

    @Value("${SETUP_ADMIN_EMAIL:}")
    private String envAdminEmail;

    @Value("${SETUP_ADMIN_PASSWORD:}")
    private String envAdminPassword;

    public SetupStatusResponse getSetupStatus() {
        long userCount = userRepository.count();
        long orgCount = organizationRepository.count();
        return SetupStatusResponse.builder()
                .provisioned(userCount > 0)
                .userCount(userCount)
                .organizationCount(orgCount)
                .build();
    }

    public boolean isProvisioned() {
        return userRepository.count() > 0;
    }

    @Transactional
    public void provisionInitialWorkspace(SetupRequest request) {
        if (isProvisioned()) {
            throw new ConflictException("Initial workspace has already been provisioned");
        }
        registerNewCompany(request);
    }

    @Transactional
    public void registerNewCompany(SetupRequest request) {
        RegisterRequestDto dto = RegisterRequestDto.builder()
                .accountType("ORGANIZATION")
                .organizationName(request.getOrganizationName())
                .organizationEmail(request.getAdminEmail())
                .organizationType("Private Limited")
                .industry("Information Technology")
                .organizationSize("1-10 Employees")
                .workspaceName(request.getOrganizationName())
                .fullName(request.getAdminName())
                .email(request.getAdminEmail())
                .password(request.getAdminPassword())
                .confirmPassword(request.getAdminPassword())
                .termsAccepted(true)
                .privacyAccepted(true)
                .build();
        registerCompany(dto);
    }

    @Transactional
    public void registerCompany(RegisterRequestDto request) {
        if (!Boolean.TRUE.equals(request.getTermsAccepted())
                || !Boolean.TRUE.equals(request.getPrivacyAccepted())) {
            throw new BadRequestException("Terms & Conditions and Privacy Policy must be accepted");
        }

        if (request.getPassword() == null || !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and confirm password do not match");
        }

        PasswordPolicyValidator.validate(request.getPassword());

        String normalizedAccountType = "PERSONAL".equalsIgnoreCase(request.getAccountType())
                ? "PERSONAL"
                : "ORGANIZATION";
        boolean isPersonal = "PERSONAL".equals(normalizedAccountType);

        String wsName = request.getWorkspaceName().trim();
        String orgName;
        if (isPersonal) {
            orgName = wsName;
            if (request.getWorkspaceColor() == null || request.getWorkspaceColor().isBlank()) {
                throw new BadRequestException("Workspace color is required for a personal workspace");
            }
        } else {
            if (request.getOrganizationName() == null || request.getOrganizationName().trim().length() < 2) {
                throw new BadRequestException("Organization name is required");
            }
            if (request.getOrganizationEmail() == null || request.getOrganizationEmail().isBlank()) {
                throw new BadRequestException("Organization email is required");
            }
            if (request.getOrganizationType() == null || request.getOrganizationType().isBlank()) {
                throw new BadRequestException("Organization type is required");
            }
            if (request.getIndustry() == null || request.getIndustry().isBlank()) {
                throw new BadRequestException("Industry is required");
            }
            if (request.getOrganizationSize() == null || request.getOrganizationSize().isBlank()) {
                throw new BadRequestException("Organization size is required");
            }
            orgName = request.getOrganizationName().trim();
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists. Please sign in or use another email.");
        }

        String sanitizedProfilePic = sanitizeAndValidateImageReference(request.getProfilePicture(), "Profile picture");
        String sanitizedOrgLogo = sanitizeAndValidateImageReference(request.getOrganizationLogo(), "Organization logo");
        String sanitizedWsIcon = sanitizeAndValidateIconOrImage(request.getWorkspaceIcon(), "Workspace icon");

        // 1. Create Organization (Personal container or Organization entity)
        Organization organization = Organization.builder()
                .name(orgName)
                .legalName(orgName)
                .accountType(normalizedAccountType)
                .organizationEmail(isPersonal ? normalizedEmail : request.getOrganizationEmail().trim().toLowerCase(Locale.ROOT))
                .contactNumber(isPersonal ? null : trimOrNull(request.getContactNumber()))
                .companyType(isPersonal ? "Personal" : request.getOrganizationType().trim())
                .industry(isPersonal ? "Personal Productivity" : request.getIndustry().trim())
                .companySize(isPersonal ? "1" : request.getOrganizationSize().trim())
                .logoUrl(sanitizedOrgLogo)
                .status(OrganizationStatus.ACTIVE)
                .build();
        organization = organizationRepository.save(organization);

        // 2. Create Owner User
        User ownerUser = User.builder()
                .fullName(request.getFullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .status(UserStatus.ACTIVE)
                .build();
        try {
            ownerUser = userRepository.saveAndFlush(ownerUser);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists.");
        }

        // 3. Create User Profile
        UserProfile userProfile = UserProfile.builder()
                .user(ownerUser)
                .avatarUrl(sanitizedProfilePic)
                .build();
        userProfileRepository.save(userProfile);

        // 4. Create Owner Membership & Seed Standard Roles
        OrganizationMembership membership = OrganizationMembership.builder()
                .organization(organization)
                .user(ownerUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build();
        membershipRepository.save(membership);
        roleManagementService.ensureStandardRolesSeeded(organization, ownerUser);

        // 5. Create Workspace Setting
        String slug = wsName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (slug.isEmpty()) {
            slug = "workspace";
        }
        String initials = wsName.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        initials = initials.substring(0, Math.min(2, initials.length()));
        if (initials.isEmpty()) {
            initials = "WS";
        }

        String resolvedTimezone = (request.getTimeZone() != null && !request.getTimeZone().isBlank())
                ? request.getTimeZone().trim()
                : "Asia/Kolkata";
        String resolvedColor = (request.getWorkspaceColor() != null && !request.getWorkspaceColor().isBlank())
                ? request.getWorkspaceColor().trim()
                : "Purple";

        WorkspaceSetting workspaceSetting = WorkspaceSetting.builder()
                .organization(organization)
                .workspaceName(wsName)
                .workspaceType(isPersonal ? "Personal" : "Organization")
                .workspaceVisibility("PRIVATE")
                .workspaceIcon(sanitizedWsIcon != null ? sanitizedWsIcon : (sanitizedOrgLogo != null ? sanitizedOrgLogo : initials))
                .workspaceColor(resolvedColor)
                .workspaceDescription(trimOrNull(request.getWorkspaceDescription()))
                .workspaceUrl(slug + ".brick.app")
                .logoInitials(initials)
                .timezone(resolvedTimezone)
                .language("English")
                .weekStartsOn("Monday")
                .build();
        workspaceSettingRepository.save(workspaceSetting);

        // 6. Record Legal Acceptance
        LegalAcceptance legalAcceptance = LegalAcceptance.builder()
                .user(ownerUser)
                .organization(organization)
                .termsAccepted(true)
                .privacyAccepted(true)
                .authorizedToRegister(true)
                .termsVersion("v1.0")
                .privacyVersion("v1.0")
                .build();
        legalAcceptanceRepository.save(legalAcceptance);

        // 7. Record Activity Event
        activityService.recordEvent(
                organization,
                ownerUser,
                ActivityEventType.WORKSPACE_PROVISIONED,
                "ORGANIZATION",
                organization.getId(),
                isPersonal ? "Personal Workspace Created" : "Organization Registered",
                (isPersonal ? "Personal workspace '" : "Organization workspace '") + wsName + "' created with Owner " + ownerUser.getFullName()
        );

        log.info("Registered {} account (org='{}', workspace='{}', owner='{}') successfully.",
                normalizedAccountType, orgName, wsName, normalizedEmail);
    }

    private String trimOrNull(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }

    private String sanitizeAndValidateIconOrImage(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() <= 16 && !trimmed.contains("<") && !trimmed.contains(">")) {
            return trimmed;
        }
        return sanitizeAndValidateImageReference(trimmed, fieldLabel);
    }

    private String sanitizeAndValidateImageReference(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("/uploads/")) {
            if (trimmed.length() > 2048) {
                throw new BadRequestException(fieldLabel + " URL is too long.");
            }
            return trimmed;
        }
        if (lower.startsWith("data:image/")) {
            if (lower.startsWith("data:image/svg+xml")) {
                throw new BadRequestException(fieldLabel + " SVG images are not permitted. Please upload PNG, JPEG, WEBP, or GIF.");
            }
            boolean validRaster = lower.startsWith("data:image/png;base64,")
                    || lower.startsWith("data:image/jpeg;base64,")
                    || lower.startsWith("data:image/jpg;base64,")
                    || lower.startsWith("data:image/webp;base64,")
                    || lower.startsWith("data:image/gif;base64,");
            if (!validRaster) {
                throw new BadRequestException(fieldLabel + " must be a valid PNG, JPEG, WEBP, or GIF image.");
            }
            if (trimmed.length() > 3_000_000) {
                throw new BadRequestException(fieldLabel + " exceeds the 2MB image size limit.");
            }
            return trimmed;
        }
        throw new BadRequestException(fieldLabel + " contains an unsupported image reference.");
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!isProvisioned() && envAdminEmail != null && !envAdminEmail.isBlank() && envAdminPassword != null && !envAdminPassword.isBlank()) {
            if (envAdminPassword.length() < 8) {
                log.warn("Skipping env workspace provisioning because SETUP_ADMIN_PASSWORD is shorter than 8 characters");
                return;
            }
            log.info("Discovered initial setup environment variables. Provisioning initial administrator...");
            String orgName = (envOrgName != null && !envOrgName.isBlank()) ? envOrgName : "Brick Workspace";
            String adminName = (envAdminName != null && !envAdminName.isBlank()) ? envAdminName : "Workspace Owner";
            SetupRequest autoSetup = SetupRequest.builder()
                    .organizationName(orgName)
                    .adminName(adminName)
                    .adminEmail(envAdminEmail)
                    .adminPassword(envAdminPassword)
                    .build();
            provisionInitialWorkspace(autoSetup);
        }
    }
}
