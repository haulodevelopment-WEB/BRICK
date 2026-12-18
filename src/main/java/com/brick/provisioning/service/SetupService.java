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
                .organizationName(request.getOrganizationName())
                .workspaceName(request.getOrganizationName())
                .industry("IT & Software")
                .teamSize("1–5 employees")
                .intendedUsage("Project Management")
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

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists. Please sign in or use another email.");
        }

        String orgName = request.getOrganizationName().trim();
        String wsName = request.getWorkspaceName().trim();

        // 1. Create Organization
        Organization organization = Organization.builder()
                .name(orgName)
                .legalName(orgName)
                .industry(request.getIndustry().trim())
                .companySize(request.getTeamSize().trim())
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
        String slug = wsName.toLowerCase().replaceAll("[^a-z0-9]", "");
        if (slug.isEmpty()) {
            slug = "workspace";
        }
        String initials = wsName.replaceAll("\\s+", "").toUpperCase();
        initials = initials.substring(0, Math.min(2, initials.length()));
        if (initials.isEmpty()) {
            initials = "WS";
        }

        WorkspaceSetting workspaceSetting = WorkspaceSetting.builder()
                .organization(organization)
                .workspaceName(wsName)
                .workspaceType(request.getIntendedUsage().trim())
                .workspaceUrl(slug + ".brick.app")
                .logoInitials(initials)
                .timezone("UTC")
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
                "Company Registered",
                "Workspace '" + wsName + "' for '" + orgName + "' registered with Owner " + ownerUser.getFullName()
        );

        log.info("Registered organization '{}' / workspace '{}' with Owner '{}' successfully.",
                orgName, wsName, normalizedEmail);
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
