package com.brick.provisioning.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.organization.entity.*;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.provisioning.dto.CompleteRegistrationRequestDto;
import com.brick.provisioning.dto.SetupRequest;
import com.brick.provisioning.dto.SetupStatusResponse;
import com.brick.provisioning.entity.EmailVerification;
import com.brick.provisioning.repository.EmailVerificationRepository;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.security.service.RoleManagementService;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SetupService implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final OrganizationAddressRepository organizationAddressRepository;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmailVerificationRepository emailVerificationRepository;
    private final LegalAcceptanceRepository legalAcceptanceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityService activityService;
    private final RoleManagementService roleManagementService;
    private final ApplicationContext applicationContext;

    @Value("${app.mail.from:no-reply@brick.local}")
    private String fromAddress;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${SETUP_ORG_NAME:}")
    private String envOrgName;

    @Value("${SETUP_ADMIN_NAME:}")
    private String envAdminName;

    @Value("${SETUP_ADMIN_EMAIL:}")
    private String envAdminEmail;

    @Value("${SETUP_ADMIN_PASSWORD:}")
    private String envAdminPassword;

    @Value("${brick.setup.require-otp:true}")
    private boolean requireOtp;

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
    public Map<String, String> sendVerificationCode(String rawEmail) {
        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            throw new BadRequestException("Work email is required");
        }
        String normalizedEmail = rawEmail.trim().toLowerCase();

        emailVerificationRepository.findTopByEmailOrderByCreatedAtDesc(normalizedEmail)
                .filter(prev -> !Boolean.TRUE.equals(prev.getIsVerified())
                        && prev.getCreatedAt() != null
                        && prev.getCreatedAt().isAfter(Instant.now().minusSeconds(30)))
                .ifPresent(prev -> {
                    throw new BadRequestException("Please wait 30 seconds before requesting another verification code.");
                });

        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);

        EmailVerification verification = EmailVerification.builder()
                .email(normalizedEmail)
                .verificationCode(code)
                .isVerified(false)
                .expiresAt(expiresAt)
                .build();

        emailVerificationRepository.save(verification);

        boolean dispatched = false;
        try {
            Class<?> mailSenderClass = Class.forName("org.springframework.mail.javamail.JavaMailSender");
            Object mailSender = applicationContext.getBeanProvider(mailSenderClass).getIfAvailable();
            if (mailSender != null) {
                Class<?> msgClass = Class.forName("org.springframework.mail.SimpleMailMessage");
                Object msg = msgClass.getDeclaredConstructor().newInstance();
                msgClass.getMethod("setFrom", String.class).invoke(msg, fromAddress);
                msgClass.getMethod("setTo", String[].class).invoke(msg, (Object) new String[]{normalizedEmail});
                msgClass.getMethod("setSubject", String.class).invoke(msg, "Your BRICK verification code");
                msgClass.getMethod("setText", String.class).invoke(msg,
                        "Your 6-digit BRICK workspace verification code is: " + code + "\n\nThis code expires in 15 minutes.");
                mailSenderClass.getMethod("send", msgClass).invoke(mailSender, msg);
                dispatched = true;
            }
        } catch (ClassNotFoundException ignored) {
            // Mail starter not on classpath
        } catch (Exception ex) {
            log.warn("[OTP VERIFICATION] Failed to send email to {}: {}", normalizedEmail, ex.getMessage());
        }

        log.info("[OTP VERIFICATION] Generated 6-digit code for {} (mailDispatched={})", normalizedEmail, dispatched);

        return Map.of(
                "email", normalizedEmail,
                "deliveryStatus", dispatched ? "SENT" : "NOT_CONFIGURED",
                "message", dispatched
                        ? "Verification code sent to " + normalizedEmail
                        : "Verification code generated for " + normalizedEmail + " (SMTP mail transport not configured)"
        );
    }

    @Transactional
    public boolean verifyCode(String rawEmail, String rawCode) {
        if (rawEmail == null || rawCode == null) {
            throw new BadRequestException("Email and verification code are required");
        }
        String normalizedEmail = rawEmail.trim().toLowerCase();
        String code = rawCode.trim();

        EmailVerification verification = emailVerificationRepository
                .findTopByEmailAndVerificationCodeOrderByCreatedAtDesc(normalizedEmail, code)
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification code"));

        if (verification.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Verification code has expired. Please request a new code.");
        }

        verification.setIsVerified(true);
        verification.setVerifiedAt(Instant.now());
        emailVerificationRepository.save(verification);
        log.info("[OTP VERIFICATION] Successfully verified email {}", normalizedEmail);

        return true;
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
        CompleteRegistrationRequestDto dto = CompleteRegistrationRequestDto.builder()
                .organizationName(request.getOrganizationName())
                .adminName(request.getAdminName())
                .adminEmail(request.getAdminEmail())
                .adminPassword(request.getAdminPassword())
                .termsAccepted(true)
                .privacyAccepted(true)
                .authorizedToRegister(true)
                .build();
        registerCompanyInternal(dto, false);
    }

    @Transactional
    public void registerCompany(CompleteRegistrationRequestDto request) {
        registerCompanyInternal(request, requireOtp);
    }

    private void registerCompanyInternal(CompleteRegistrationRequestDto request, boolean enforceOtp) {
        String normalizedEmail = request.getAdminEmail().trim().toLowerCase();

        if (!Boolean.TRUE.equals(request.getTermsAccepted())
                || !Boolean.TRUE.equals(request.getPrivacyAccepted())
                || !Boolean.TRUE.equals(request.getAuthorizedToRegister())) {
            throw new BadRequestException("Terms, privacy policy, and authorization confirmations must be accepted");
        }

        PasswordPolicyValidator.validate(request.getAdminPassword());
        String sanitizedLogo = sanitizeAndValidateImageReference(request.getCompanyLogo(), "Company logo");
        String sanitizedProfilePic = sanitizeAndValidateImageReference(request.getProfilePicture(), "Profile picture");

        if (enforceOtp) {
            boolean verified = false;
            if (request.getVerificationCode() != null && !request.getVerificationCode().isBlank()) {
                EmailVerification byCode = emailVerificationRepository
                        .findTopByEmailAndVerificationCodeOrderByCreatedAtDesc(
                                normalizedEmail, request.getVerificationCode().trim())
                        .orElse(null);
                if (byCode != null && !byCode.getExpiresAt().isBefore(Instant.now())) {
                    if (!Boolean.TRUE.equals(byCode.getIsVerified())) {
                        byCode.setIsVerified(true);
                        byCode.setVerifiedAt(Instant.now());
                        emailVerificationRepository.save(byCode);
                    }
                    verified = true;
                }
            } else {
                verified = emailVerificationRepository.findTopByEmailOrderByCreatedAtDesc(normalizedEmail)
                        .filter(v -> Boolean.TRUE.equals(v.getIsVerified())
                                && v.getVerifiedAt() != null
                                && v.getVerifiedAt().isAfter(Instant.now().minus(60, ChronoUnit.MINUTES)))
                        .isPresent();
            }
            if (!verified) {
                throw new BadRequestException("Please verify your work email with a valid 6-digit OTP code before registering.");
            }
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists. Please sign in or use another work email.");
        }

        // 1. Create Organization (Step 1)
        Organization organization = Organization.builder()
                .name(request.getOrganizationName().trim())
                .legalName(request.getLegalName() != null && !request.getLegalName().isBlank() ? request.getLegalName().trim() : request.getOrganizationName().trim())
                .companyType(request.getCompanyType() != null ? request.getCompanyType() : "Private Limited Company")
                .industry(request.getIndustry() != null ? request.getIndustry() : "IT & Software")
                .industryOther(request.getIndustryOther())
                .companySize(request.getCompanySize() != null ? request.getCompanySize() : "1–5 employees")
                .websiteUrl(request.getWebsiteUrl())
                .yearEstablished(request.getYearEstablished())
                .logoUrl(sanitizedLogo)
                .status(OrganizationStatus.ACTIVE)
                .build();
        organization = organizationRepository.save(organization);

        // 2. Create Organization Address (Step 2)
        boolean sameBilling = request.getBillingSameAsRegistered() == null || request.getBillingSameAsRegistered();
        OrganizationAddress address = OrganizationAddress.builder()
                .organization(organization)
                .country(request.getCountry() != null ? request.getCountry() : "United States")
                .registeredAddress(request.getRegisteredAddress() != null ? request.getRegisteredAddress() : "100 Innovation Way")
                .addressLine2(request.getAddressLine2())
                .city(request.getCity() != null ? request.getCity() : "San Francisco")
                .state(request.getState())
                .postalCode(request.getPostalCode())
                .businessRegNumber(request.getBusinessRegNumber())
                .taxId(request.getTaxId())
                .billingSameAsRegistered(sameBilling)
                .billingAddress(sameBilling ? request.getRegisteredAddress() : request.getBillingAddress())
                .billingAddressLine2(sameBilling ? request.getAddressLine2() : request.getBillingAddressLine2())
                .billingCity(sameBilling ? request.getCity() : request.getBillingCity())
                .billingState(sameBilling ? request.getState() : request.getBillingState())
                .billingPostalCode(sameBilling ? request.getPostalCode() : request.getBillingPostalCode())
                .billingCountry(sameBilling ? request.getCountry() : request.getBillingCountry())
                .build();
        organizationAddressRepository.save(address);

        // 3. Create Administrator User (Step 3)
        User adminUser = User.builder()
                .fullName(request.getAdminName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getAdminPassword()))
                .status(UserStatus.ACTIVE)
                .build();
        try {
            adminUser = userRepository.saveAndFlush(adminUser);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists.");
        }

        // 4. Create User Profile
        UserProfile userProfile = UserProfile.builder()
                .user(adminUser)
                .jobTitle(request.getJobTitle())
                .phoneNumber(request.getPhoneNumber())
                .avatarUrl(sanitizedProfilePic)
                .build();
        userProfileRepository.save(userProfile);

        // 5. Create Owner Membership (No role selector allowed - first admin is Owner)
        OrganizationMembership membership = OrganizationMembership.builder()
                .organization(organization)
                .user(adminUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build();
        membershipRepository.save(membership);

        roleManagementService.ensureStandardRolesSeeded(organization, adminUser);

        // 6. Create Workspace Setting (Timezone & Currency defaults)
        String tz = (request.getTimezone() != null && !request.getTimezone().isBlank()) ? request.getTimezone() : "UTC";
        WorkspaceSetting workspaceSetting = WorkspaceSetting.builder()
                .organization(organization)
                .workspaceName(organization.getName())
                .workspaceType("Organisation workspace")
                .workspaceUrl(organization.getName().toLowerCase().replaceAll("[^a-z0-9]", "") + ".brick.app")
                .logoInitials(organization.getName().substring(0, Math.min(2, organization.getName().length())).toUpperCase())
                .timezone(tz)
                .language("English")
                .weekStartsOn("Monday")
                .build();
        workspaceSettingRepository.save(workspaceSetting);

        // 7. Create Legal Acceptance Record
        LegalAcceptance legalAcceptance = LegalAcceptance.builder()
                .user(adminUser)
                .organization(organization)
                .termsAccepted(!Boolean.FALSE.equals(request.getTermsAccepted()))
                .privacyAccepted(!Boolean.FALSE.equals(request.getPrivacyAccepted()))
                .authorizedToRegister(!Boolean.FALSE.equals(request.getAuthorizedToRegister()))
                .termsVersion("v1.0")
                .privacyVersion("v1.0")
                .build();
        legalAcceptanceRepository.save(legalAcceptance);

        // 8. Record Activity Event
        activityService.recordEvent(
                organization,
                adminUser,
                ActivityEventType.WORKSPACE_PROVISIONED,
                "ORGANIZATION",
                organization.getId(),
                "Company Registered",
                "New company workspace '" + organization.getName() + "' registered with Owner " + adminUser.getFullName()
        );

        log.info("Complete organization '{}' registered with Owner '{}' successfully.",
                organization.getName(), normalizedEmail);
    }

    private String sanitizeAndValidateImageReference(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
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
        // Controlled provisioning via environment variables at startup if configured and DB has 0 users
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
