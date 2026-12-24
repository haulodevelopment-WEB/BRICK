package com.brick.provisioning.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.dto.CompanyDetailsRequest;
import com.brick.organization.entity.*;
import com.brick.organization.validation.CompanyDetailsValidator;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.provisioning.dto.CreateOrganizationRequestDto;
import com.brick.provisioning.dto.RegisterRequestDto;
import com.brick.provisioning.dto.SetupRegisterMapper;
import com.brick.provisioning.dto.SetupRegisterRequest;
import com.brick.provisioning.dto.SetupRequest;
import com.brick.provisioning.dto.SetupStatusResponse;
import com.brick.provisioning.dto.ValidationGroups;
import com.brick.security.service.RoleManagementService;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SetupService implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final OrganizationAddressRepository organizationAddressRepository;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final LegalAcceptanceRepository legalAcceptanceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final EmployeeRepository employeeRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityService activityService;
    private final RoleManagementService roleManagementService;
    private final Validator validator;
    private final CompanyDetailsValidator companyDetailsValidator;
    private final TurnstileVerificationService turnstileVerificationService;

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

    public boolean isEmailAvailable(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new FieldValidationException("email", "Email address is required");
        }
        String normalized = rawEmail.trim().toLowerCase(Locale.ROOT);
        return !userRepository.existsByEmailIgnoreCase(normalized);
    }

    @Transactional
    public User register(SetupRegisterRequest request, String clientIp) {
        return registerInternal(request, clientIp, true);
    }

    @Deprecated
    @Transactional
    public void registerCompany(RegisterRequestDto request) {
        if (request.getPassword() == null || !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and confirm password do not match");
        }
        if (!Boolean.TRUE.equals(request.getTermsAccepted()) || !Boolean.TRUE.equals(request.getPrivacyAccepted())) {
            throw new BadRequestException("Terms & Conditions and Privacy Policy must be accepted");
        }
        SetupRegisterRequest mapped = SetupRegisterMapper.toSetupRegisterRequest(request);
        registerInternal(mapped, null, false);
    }

    private User registerInternal(SetupRegisterRequest request, String clientIp, boolean requireAddressForOrg) {
        if (request.getHoneypot() != null && !request.getHoneypot().isBlank()) {
            throw new BadRequestException("Unable to process registration request");
        }

        turnstileVerificationService.verifyIfEnabled(request.getTurnstileToken(), clientIp);

        boolean isPersonal = "PERSONAL".equalsIgnoreCase(request.getAccountType());
        if (!isPersonal && !"ORGANIZATION".equalsIgnoreCase(request.getAccountType())) {
            throw new FieldValidationException("accountType", "Account type must be PERSONAL or ORGANIZATION");
        }

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        if (isPersonal || requireAddressForOrg) {
            Class<?> group = isPersonal ? ValidationGroups.Personal.class : ValidationGroups.Organization.class;
            Set<ConstraintViolation<SetupRegisterRequest>> violations = validator.validate(request, group);
            for (ConstraintViolation<SetupRegisterRequest> v : violations) {
                fieldErrors.putIfAbsent(v.getPropertyPath().toString(), v.getMessage());
            }
        }

        SetupRegisterRequest.AccountSection acc = request.getAccount();
        String password = acc != null ? acc.getPassword() : null;
        String pwErr = PasswordPolicyValidator.validateAndGetMessage(password);
        if (pwErr != null) {
            fieldErrors.putIfAbsent("account.password", pwErr);
        }
        if (acc != null && acc.getConfirmPassword() != null && !acc.getConfirmPassword().equals(password)) {
            fieldErrors.putIfAbsent("account.confirmPassword", "Password and confirm password do not match");
        }

        CompanyDetailsRequest comp = request.getCompany();
        if (!isPersonal) {
            Map<String, String> companyErrors = companyDetailsValidator.validate(comp, "company");
            companyErrors.forEach(fieldErrors::putIfAbsent);
        }

        if (!fieldErrors.isEmpty()) {
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        String normalizedEmail = cap(acc.getEmail().trim().toLowerCase(Locale.ROOT), 180);
        String dupMsg = "An account with this email already exists. Please log in instead.";
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException(dupMsg, Map.of("account.email", dupMsg, "email", dupMsg));
        }

        String sanitizedProfilePic = sanitizeAndValidateImageReference(acc.getProfilePicture(), "Profile picture");

        User ownerUser = User.builder()
                .fullName(cap(acc.getFullName().trim(), 150))
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(password))
                .status(UserStatus.ACTIVE)
                .mustChangePassword(false)
                .onboardingProfileRequired(false)
                .build();
        try {
            ownerUser = userRepository.saveAndFlush(ownerUser);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(dupMsg, Map.of("account.email", dupMsg, "email", dupMsg));
        }

        UserProfile userProfile = UserProfile.builder()
                .user(ownerUser)
                .jobTitle(capOrNull(trimOrNull(acc.getJobTitle()), 120))
                .phoneNumber(capOrNull(trimOrNull(acc.getPhoneNumber()), 50))
                .avatarUrl(sanitizedProfilePic)
                .build();
        userProfileRepository.save(userProfile);

        SetupRegisterRequest.WorkspaceSection ws = request.getWorkspace();
        SetupRegisterRequest.AddressSection addr = isPersonal ? null : request.getAddress();
        SetupRegisterRequest.PreferencesSection prefs = request.getPreferences();

        String resolvedWsName = isPersonal
                ? cap(ws.getName().trim(), 150)
                : (ws != null && trimOrNull(ws.getName()) != null
                        ? cap(ws.getName().trim(), 150)
                        : cap(comp.getName().trim(), 150));
        String resolvedTz = isPersonal
                ? cap(ws.getTimezone().trim(), 100)
                : (comp != null && trimOrNull(comp.getTimezone()) != null
                        ? cap(comp.getTimezone().trim(), 100)
                        : (ws != null && trimOrNull(ws.getTimezone()) != null ? cap(ws.getTimezone().trim(), 100) : "UTC"));

        RegisterRequestDto legacyDto = RegisterRequestDto.builder()
                .accountType(isPersonal ? "PERSONAL" : "ORGANIZATION")
                .fullName(ownerUser.getFullName())
                .email(normalizedEmail)
                .jobTitle(capOrNull(trimOrNull(acc.getJobTitle()), 120))
                .phoneNumber(capOrNull(trimOrNull(acc.getPhoneNumber()), 50))
                .profilePicture(sanitizedProfilePic)
                .timeZone(resolvedTz)
                .workspaceName(resolvedWsName)
                .workspaceIcon(ws != null ? capOrNull(trimOrNull(ws.getIcon()), 120) : null)
                .workspaceColor(isPersonal ? (ws != null && trimOrNull(ws.getColor()) != null ? cap(ws.getColor().trim(), 40) : "Purple") : "Purple")
                .workspaceDescription(ws != null ? capOrNull(trimOrNull(ws.getDescription()), 500) : null)
                .organizationName(!isPersonal && comp != null ? cap(comp.getName().trim(), 150) : null)
                .legalName(!isPersonal && comp != null ? capOrNull(trimOrNull(comp.getLegalName()), 200) : null)
                .industry(!isPersonal && comp != null && trimOrNull(comp.getIndustry()) != null ? cap(comp.getIndustry().trim(), 100) : "General")
                .yearEstablished(!isPersonal && comp != null ? comp.getYearEstablished() : null)
                .organizationEmail(!isPersonal && comp != null && trimOrNull(comp.getEmail()) != null
                        ? cap(comp.getEmail().trim().toLowerCase(Locale.ROOT), 180)
                        : normalizedEmail)
                .contactNumber(!isPersonal && comp != null ? capOrNull(trimOrNull(comp.getContactNumber()), 50) : null)
                .registeredAddress(addr != null ? capOrNull(trimOrNull(addr.getStreet()), 255) : null)
                .addressLine2(addr != null ? capOrNull(trimOrNull(addr.getLine2()), 255) : null)
                .city(addr != null ? capOrNull(trimOrNull(addr.getCity()), 100) : null)
                .state(addr != null ? capOrNull(trimOrNull(addr.getState()), 100) : null)
                .postalCode(addr != null ? capOrNull(trimOrNull(addr.getPostalCode()), 30) : null)
                .businessRegNumber(addr != null ? capOrNull(trimOrNull(addr.getBusinessRegNo()), 100) : null)
                .taxId(addr != null ? capOrNull(trimOrNull(addr.getTaxId()), 100) : null)
                .theme(prefs != null ? trimOrNull(prefs.getTheme()) : null)
                .dateFormat(prefs != null ? trimOrNull(prefs.getDateFormat()) : null)
                .weekStartDay(prefs != null ? trimOrNull(prefs.getWeekStartDay()) : null)
                .defaultView(prefs != null ? trimOrNull(prefs.getDefaultView()) : null)
                .termsAccepted(true)
                .privacyAccepted(request.getAcceptPrivacy() == null || Boolean.TRUE.equals(request.getAcceptPrivacy()))
                .build();

        provisionTenantForUser(ownerUser, legacyDto, capOrNull(trimOrNull(clientIp), 64));
        return ownerUser;
    }

    private String cap(String value, int maxLen) {
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    private String capOrNull(String value, int maxLen) {
        return value == null ? null : cap(value, maxLen);
    }

    @Transactional
    public Organization createOrganizationForAuthenticatedUser(java.util.UUID userId, CreateOrganizationRequestDto req) {
        if (!Boolean.TRUE.equals(req.getTermsAccepted()) || !Boolean.TRUE.equals(req.getPrivacyAccepted())) {
            throw new BadRequestException("Terms & Conditions and Privacy Policy must be accepted");
        }
        User existingUser = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("User record not found"));

        RegisterRequestDto mapped = RegisterRequestDto.builder()
                .accountType(req.getAccountType())
                .organizationName(req.getOrganizationName())
                .legalName(req.getLegalName())
                .organizationLogo(req.getOrganizationLogo())
                .organizationEmail(req.getOrganizationEmail())
                .contactNumber(req.getContactNumber())
                .organizationType(req.getOrganizationType())
                .industry(req.getIndustry())
                .organizationSize(req.getOrganizationSize())
                .websiteUrl(req.getWebsiteUrl())
                .yearEstablished(req.getYearEstablished())
                .organizationDescription(req.getOrganizationDescription())
                .registeredAddress(req.getRegisteredAddress())
                .addressLine2(req.getAddressLine2())
                .city(req.getCity())
                .state(req.getState())
                .postalCode(req.getPostalCode())
                .businessRegNumber(req.getBusinessRegNumber())
                .taxId(req.getTaxId())
                .workspaceName(req.getWorkspaceName())
                .workspaceIcon(req.getWorkspaceIcon())
                .workspaceColor(req.getWorkspaceColor())
                .workspaceDescription(req.getWorkspaceDescription())
                .timeZone(req.getTimeZone())
                .termsAccepted(req.getTermsAccepted())
                .privacyAccepted(req.getPrivacyAccepted())
                .build();

        return provisionTenantForUser(existingUser, mapped, null);
    }

    @Transactional
    public Organization provisionTenantForUser(User ownerUser, RegisterRequestDto request) {
        return provisionTenantForUser(ownerUser, request, null);
    }

    @Transactional
    public Organization provisionTenantForUser(User ownerUser, RegisterRequestDto request, String ipAddress) {
        String normalizedAccountType = "PERSONAL".equalsIgnoreCase(request.getAccountType())
                ? "PERSONAL"
                : "ORGANIZATION";
        boolean isPersonal = "PERSONAL".equals(normalizedAccountType);

        if (isPersonal) {
            boolean alreadyHasPersonal = membershipRepository
                    .findActiveMembershipsByUserId(ownerUser.getId(), MembershipStatus.ACTIVE)
                    .stream()
                    .anyMatch(m -> m.getOrganization() != null
                            && "PERSONAL".equalsIgnoreCase(m.getOrganization().getAccountType()));
            if (alreadyHasPersonal) {
                throw new BadRequestException("You already have a personal workspace.");
            }
        }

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
            orgName = request.getOrganizationName().trim();
        }

        String sanitizedOrgLogo = sanitizeAndValidateImageReference(request.getOrganizationLogo(), "Organization logo");
        String sanitizedWsIcon = sanitizeAndValidateIconOrImage(request.getWorkspaceIcon(), "Workspace icon");
        String sanitizedProfilePic = sanitizeAndValidateImageReference(request.getProfilePicture(), "Profile picture");

        Organization organization = Organization.builder()
                .name(orgName)
                .legalName(!isPersonal && trimOrNull(request.getLegalName()) != null
                        ? request.getLegalName().trim()
                        : orgName)
                .accountType(normalizedAccountType)
                .organizationEmail(isPersonal
                        ? ownerUser.getEmail()
                        : request.getOrganizationEmail().trim().toLowerCase(Locale.ROOT))
                .contactNumber(isPersonal ? null : trimOrNull(request.getContactNumber()))
                .companyType(isPersonal ? "Personal" : trimOrNull(request.getOrganizationType()))
                .industry(isPersonal ? "Personal Productivity" : (trimOrNull(request.getIndustry()) != null ? request.getIndustry().trim() : "General"))
                .companySize(isPersonal ? "1" : trimOrNull(request.getOrganizationSize()))
                .websiteUrl(isPersonal ? null : trimOrNull(request.getWebsiteUrl()))
                .yearEstablished(isPersonal ? null : request.getYearEstablished())
                .description(isPersonal ? trimOrNull(request.getWorkspaceDescription()) : trimOrNull(request.getOrganizationDescription()))
                .logoUrl(sanitizedOrgLogo)
                .status(OrganizationStatus.ACTIVE)
                .build();
        organization = organizationRepository.save(organization);

        if (!isPersonal && hasAnyAddressField(request)) {
            OrganizationAddress address = OrganizationAddress.builder()
                    .organization(organization)
                    .registeredAddress(trimOrNull(request.getRegisteredAddress()))
                    .addressLine2(trimOrNull(request.getAddressLine2()))
                    .city(trimOrNull(request.getCity()))
                    .state(trimOrNull(request.getState()))
                    .postalCode(trimOrNull(request.getPostalCode()))
                    .businessRegNumber(trimOrNull(request.getBusinessRegNumber()))
                    .taxId(trimOrNull(request.getTaxId()))
                    .billingSameAsRegistered(true)
                    .build();
            organizationAddressRepository.save(address);
        }

        OrganizationMembership membership = OrganizationMembership.builder()
                .organization(organization)
                .user(ownerUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build();
        membershipRepository.save(membership);

        roleManagementService.ensureStandardRolesSeeded(organization, ownerUser);

        if (employeeRepository.findByOrganizationIdAndUserId(organization.getId(), ownerUser.getId()).isEmpty()) {
            String jobTitle = trimOrNull(request.getJobTitle());
            if (jobTitle == null) {
                jobTitle = isPersonal ? "" : "Organization Owner";
            }
            Employee ownerEmployee = Employee.builder()
                    .organization(organization)
                    .user(ownerUser)
                    .employeeIdNumber("OWNER-01")
                    .fullName(ownerUser.getFullName())
                    .initials(computeInitials(ownerUser.getFullName()))
                    .email(ownerUser.getEmail())
                    .phone(trimOrNull(request.getPhoneNumber()))
                    .avatarUrl(sanitizedProfilePic)
                    .jobTitle(jobTitle)
                    .roleTitle("Owner")
                    .companyName(orgName)
                    .departmentName("Unassigned")
                    .status("ACTIVE")
                    .joiningDate(LocalDate.now())
                    .build();
            employeeRepository.save(ownerEmployee);
        }

        String rawTimezone = (request.getTimeZone() != null && !request.getTimeZone().isBlank())
                ? request.getTimeZone().trim()
                : "UTC";
        String resolvedTimezone = UserTimezoneResolver.normalizeTimezoneId(rawTimezone);

        UserPreference existingPref = userPreferenceRepository.findByUserId(ownerUser.getId()).orElse(null);
        if (existingPref == null) {
            UserPreference pref = UserPreference.builder()
                    .user(ownerUser)
                    .theme(trimOrNull(request.getTheme()) != null ? request.getTheme().trim() : "system")
                    .timezone(resolvedTimezone)
                    .dateFormat(trimOrNull(request.getDateFormat()) != null ? request.getDateFormat().trim() : "DD/MM/YYYY")
                    .firstDayOfWeek(trimOrNull(request.getWeekStartDay()) != null ? request.getWeekStartDay().trim() : "Monday")
                    .calendarView(trimOrNull(request.getDefaultView()) != null ? request.getDefaultView().trim() : "week")
                    .build();
            userPreferenceRepository.save(pref);
        } else if (isPersonal && (existingPref.getTimezone() == null || existingPref.getTimezone().isBlank())) {
            existingPref.setTimezone(resolvedTimezone);
            userPreferenceRepository.save(existingPref);
        }

        String slug = wsName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (slug.isEmpty()) {
            slug = "workspace";
        }
        String initials = computeInitials(wsName);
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
                .weekStartsOn(trimOrNull(request.getWeekStartDay()) != null ? request.getWeekStartDay().trim() : "Monday")
                .build();
        workspaceSettingRepository.save(workspaceSetting);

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

        activityService.recordEvent(
                organization,
                ownerUser,
                ActivityEventType.WORKSPACE_PROVISIONED,
                "ORGANIZATION",
                organization.getId(),
                isPersonal ? "Personal Workspace Created" : "Organization Registered",
                (isPersonal ? "Personal workspace '" : "Organization workspace '") + wsName + "' created with Owner " + ownerUser.getFullName()
        );

        log.info("Provisioned {} tenant (org='{}', workspace='{}', owner='{}') successfully.",
                normalizedAccountType, orgName, wsName, ownerUser.getEmail());
        return organization;
    }

    private boolean hasAnyAddressField(RegisterRequestDto r) {
        return trimOrNull(r.getRegisteredAddress()) != null
                || trimOrNull(r.getAddressLine2()) != null
                || trimOrNull(r.getCity()) != null
                || trimOrNull(r.getState()) != null
                || trimOrNull(r.getPostalCode()) != null
                || trimOrNull(r.getBusinessRegNumber()) != null
                || trimOrNull(r.getTaxId()) != null;
    }

    private String computeInitials(String name) {
        if (name == null || name.isBlank()) return "BR";
        String cleaned = name.trim().replaceAll("\\s+", "");
        return cleaned.substring(0, Math.min(2, cleaned.length())).toUpperCase(Locale.ROOT);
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
            registerNewCompany(autoSetup);
        }
    }
}
