package com.brick.organization.service;

import com.brick.activity.service.AuditLogService;
import com.brick.auth.dto.UserProfileDto;
import com.brick.auth.service.AuthService;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.dto.CompanyDetailsRequest;
import com.brick.organization.dto.ConvertOrganizationRequest;
import com.brick.organization.entity.*;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.organization.validation.CompanyDetailsValidator;
import com.brick.provisioning.dto.SetupRegisterRequest.AddressSection;
import com.brick.security.CustomUserDetails;
import com.brick.security.SecurityUtils;
import com.brick.security.service.RoleManagementService;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrganizationConversionService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationAddressRepository addressRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final LegalAcceptanceRepository legalAcceptanceRepository;
    private final RoleManagementService roleManagementService;
    private final AuditLogService auditLogService;
    private final CompanyDetailsValidator companyDetailsValidator;
    private final Validator validator;
    private final AuthService authService;

    @Transactional
    public UserProfileDto convertToOrganization(ConvertOrganizationRequest request) {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        UUID orgId = cud.getActiveOrganizationId();
        UUID userId = cud.getId();
        if (orgId == null) {
            throw new UnauthorizedException("No active workspace found");
        }

        // 1. Pessimistic lock on the organization row to serialize concurrent conversions
        Organization org = organizationRepository.findByIdForUpdate(orgId)
                .orElseThrow(() -> new UnauthorizedException("Active workspace not found"));

        // 2. Caller must be the active OWNER
        OrganizationMembership membership = membershipRepository.findByOrganizationIdAndUserId(orgId, userId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenException("Active workspace membership required"));
        if (membership.getRole() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only the workspace owner can convert a personal workspace to an organization");
        }

        // 3. One-way PERSONAL -> ORGANIZATION only (409 if already ORGANIZATION)
        if (!"PERSONAL".equalsIgnoreCase(org.getAccountType())) {
            throw new ConflictException("This workspace is already an organization workspace");
        }

        // 4. Shared validation identical to ORGANIZATION registration
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        if (request == null) {
            fieldErrors.put("company", "Company details are required");
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        fieldErrors.putAll(companyDetailsValidator.validate(request.getCompany(), "company"));

        if (request.getAddress() != null) {
            Set<ConstraintViolation<AddressSection>> addrViolations = validator.validate(request.getAddress());
            for (ConstraintViolation<AddressSection> v : addrViolations) {
                fieldErrors.putIfAbsent("address." + v.getPropertyPath().toString(), v.getMessage());
            }
        }

        if (request.getJobTitle() != null && request.getJobTitle().trim().length() > 120) {
            fieldErrors.putIfAbsent("jobTitle", "Job title must not exceed 120 characters");
        }

        if (!Boolean.TRUE.equals(request.getConfirmPermanent())) {
            fieldErrors.putIfAbsent("confirmPermanent", "Please confirm that conversion to an organization is permanent");
        }

        if (!fieldErrors.isEmpty()) {
            throw new FieldValidationException("Validation failed", fieldErrors);
        }

        User ownerUser = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("User record not found"));

        CompanyDetailsRequest comp = request.getCompany();
        String newOrgName = comp.getName().trim();
        org.setAccountType("ORGANIZATION");
        org.setName(newOrgName);
        org.setLegalName(trimOrNull(comp.getLegalName()) != null ? comp.getLegalName().trim() : newOrgName);
        org.setIndustry(trimOrNull(comp.getIndustry()) != null ? comp.getIndustry().trim() : "General");
        org.setYearEstablished(comp.getYearEstablished());
        org.setOrganizationEmail(trimOrNull(comp.getEmail()) != null
                ? comp.getEmail().trim().toLowerCase(Locale.ROOT)
                : ownerUser.getEmail());
        org.setContactNumber(trimOrNull(comp.getContactNumber()));
        org.setCompanyType(null);
        org.setCompanySize(null);
        org = organizationRepository.saveAndFlush(org);

        // 5. Optional registered address & legal fields
        if (hasAnyAddressField(request.getAddress())) {
            AddressSection a = request.getAddress();
            OrganizationAddress address = OrganizationAddress.builder()
                    .organization(org)
                    .registeredAddress(trimOrNull(a.getStreet()))
                    .addressLine2(trimOrNull(a.getLine2()))
                    .city(trimOrNull(a.getCity()))
                    .state(trimOrNull(a.getState()))
                    .postalCode(trimOrNull(a.getPostalCode()))
                    .businessRegNumber(trimOrNull(a.getBusinessRegNo()))
                    .taxId(trimOrNull(a.getTaxId()))
                    .billingSameAsRegistered(true)
                    .build();
            addressRepository.save(address);
        }

        // 6. Update workspace settings (preserving existing data)
        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);
        if (ws != null) {
            ws.setWorkspaceName(newOrgName);
            ws.setWorkspaceType("Organization");
            if (trimOrNull(comp.getTimezone()) != null) {
                ws.setTimezone(UserTimezoneResolver.normalizeTimezoneId(comp.getTimezone()));
            }
            workspaceSettingRepository.save(ws);
        }

        // 7. Ensure standard OrgRoles and Owner assignment exist (idempotent)
        roleManagementService.ensureStandardRolesSeeded(org, ownerUser);

        // 8. Owner job title: update only if explicitly provided; never invent a title
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(orgId, userId).orElse(null);
        if (emp != null) {
            emp.setCompanyName(newOrgName);
            String providedTitle = trimOrNull(request.getJobTitle());
            if (providedTitle != null) {
                emp.setJobTitle(providedTitle);
            } else if (emp.getJobTitle() == null) {
                emp.setJobTitle("");
            }
            employeeRepository.save(emp);
        }

        if (Boolean.TRUE.equals(request.getAcceptTerms())) {
            legalAcceptanceRepository.save(LegalAcceptance.builder()
                    .user(ownerUser)
                    .organization(org)
                    .termsAccepted(true)
                    .privacyAccepted(true)
                    .authorizedToRegister(true)
                    .termsVersion("v1.0")
                    .privacyVersion("v1.0")
                    .build());
        }

        // 9. Audit log entry ORGANIZATION_CONVERTED
        auditLogService.record(
                org,
                ownerUser,
                MembershipRole.OWNER,
                "ORGANIZATION_CONVERTED",
                "ORGANIZATION",
                org.getId(),
                Map.of("accountType", "PERSONAL"),
                Map.of("accountType", "ORGANIZATION", "name", newOrgName),
                "Converted personal workspace to organization workspace"
        );

        log.info("Converted PERSONAL workspace {} to ORGANIZATION '{}' by owner {}", orgId, newOrgName, ownerUser.getEmail());

        // 10. Return refreshed profile DTO (exact /api/auth/me shape for ORGANIZATION)
        return authService.getCurrentUserProfile();
    }

    private boolean hasAnyAddressField(AddressSection a) {
        if (a == null) return false;
        return trimOrNull(a.getStreet()) != null
                || trimOrNull(a.getLine2()) != null
                || trimOrNull(a.getCity()) != null
                || trimOrNull(a.getState()) != null
                || trimOrNull(a.getPostalCode()) != null
                || trimOrNull(a.getBusinessRegNo()) != null
                || trimOrNull(a.getTaxId()) != null;
    }

    private String trimOrNull(String v) {
        if (v == null) return null;
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }
}
