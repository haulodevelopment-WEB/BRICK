package com.brick.provisioning.dto;

import com.brick.organization.dto.CompanyDetailsRequest;
/**
 * Maps legacy flat RegisterRequestDto payloads to SetupRegisterRequest.
 */
public final class SetupRegisterMapper {

    private SetupRegisterMapper() {
    }

    public static SetupRegisterRequest toSetupRegisterRequest(RegisterRequestDto legacy) {
        if (legacy == null) {
            return null;
        }
        String accountType = (legacy.getAccountType() == null || legacy.getAccountType().isBlank())
                ? "ORGANIZATION"
                : legacy.getAccountType().trim().toUpperCase();

        SetupRegisterRequest.AccountSection account = SetupRegisterRequest.AccountSection.builder()
                .fullName(legacy.getFullName())
                .email(legacy.getEmail())
                .password(legacy.getPassword())
                .confirmPassword(legacy.getConfirmPassword())
                .jobTitle(legacy.getJobTitle())
                .phoneNumber(legacy.getPhoneNumber())
                .profilePicture(legacy.getProfilePicture())
                .build();

        SetupRegisterRequest.WorkspaceSection workspace = SetupRegisterRequest.WorkspaceSection.builder()
                .name(legacy.getWorkspaceName())
                .timezone(legacy.getTimeZone() != null && !legacy.getTimeZone().isBlank() ? legacy.getTimeZone() : "UTC")
                .icon(legacy.getWorkspaceIcon())
                .color(legacy.getWorkspaceColor())
                .description(legacy.getWorkspaceDescription())
                .build();

        CompanyDetailsRequest company = null;
        SetupRegisterRequest.AddressSection address = null;
        if ("ORGANIZATION".equals(accountType)) {
            company = CompanyDetailsRequest.builder()
                    .name(legacy.getOrganizationName())
                    .legalName(legacy.getLegalName())
                    .industry(legacy.getIndustry())
                    .yearEstablished(legacy.getYearEstablished())
                    .email(legacy.getOrganizationEmail())
                    .contactNumber(legacy.getContactNumber())
                    .timezone(legacy.getTimeZone())
                    .build();

            if (hasAnyAddress(legacy)) {
                address = SetupRegisterRequest.AddressSection.builder()
                        .street(legacy.getRegisteredAddress())
                        .line2(legacy.getAddressLine2())
                        .city(legacy.getCity())
                        .state(legacy.getState())
                        .postalCode(legacy.getPostalCode())
                        .businessRegNo(legacy.getBusinessRegNumber())
                        .taxId(legacy.getTaxId())
                        .build();
            }
        }

        SetupRegisterRequest.PreferencesSection preferences = SetupRegisterRequest.PreferencesSection.builder()
                .theme(legacy.getTheme())
                .dateFormat(legacy.getDateFormat())
                .weekStartDay(legacy.getWeekStartDay())
                .defaultView(legacy.getDefaultView())
                .build();

        return SetupRegisterRequest.builder()
                .accountType(accountType)
                .account(account)
                .workspace(workspace)
                .company(company)
                .address(address)
                .acceptTerms(Boolean.TRUE.equals(legacy.getTermsAccepted()))
                .acceptPrivacy(legacy.getPrivacyAccepted())
                .honeypot(legacy.getHoneypot())
                .preferences(preferences)
                .build();
    }

    private static boolean hasAnyAddress(RegisterRequestDto legacy) {
        return isNotBlank(legacy.getRegisteredAddress())
                || isNotBlank(legacy.getAddressLine2())
                || isNotBlank(legacy.getCity())
                || isNotBlank(legacy.getState())
                || isNotBlank(legacy.getPostalCode())
                || isNotBlank(legacy.getBusinessRegNumber())
                || isNotBlank(legacy.getTaxId());
    }

    private static boolean isNotBlank(String v) {
        return v != null && !v.isBlank();
    }
}
