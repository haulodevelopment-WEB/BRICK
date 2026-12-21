package com.brick.workspace.service;

import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationAddress;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.workspace.dto.OrganizationDirectoryDto;
import com.brick.workspace.dto.OrganizationDirectoryDto.AddressSummary;
import com.brick.workspace.dto.OrganizationDirectoryDto.OrganizationSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationDirectoryService {

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final OrganizationAccessService accessService;
    private final OrganizationAddressRepository organizationAddressRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;

    @Transactional(readOnly = true)
    public OrganizationDirectoryDto getOrganizationDirectory() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Organization directory");
        UUID orgId = org.getId();

        OrganizationAddress addr = organizationAddressRepository.findByOrganizationId(orgId).orElse(null);
        WorkspaceSetting setting = workspaceSettingRepository.findByOrganizationId(orgId).orElse(null);

        return OrganizationDirectoryDto.builder()
                .organization(OrganizationSummary.builder()
                        .id(org.getId())
                        .name(org.getName())
                        .legalName(org.getLegalName())
                        .companyType(org.getCompanyType())
                        .industry(org.getIndustry())
                        .companySize(org.getCompanySize())
                        .websiteUrl(org.getWebsiteUrl())
                        .yearEstablished(org.getYearEstablished())
                        .timezone(setting != null ? setting.getTimezone() : null)
                        .status(org.getStatus() != null ? org.getStatus().name() : STATUS_ACTIVE)
                        .createdAt(org.getCreatedAt())
                        .build())
                .address(addr != null ? AddressSummary.builder()
                        .registeredAddress(addr.getRegisteredAddress())
                        .addressLine2(addr.getAddressLine2())
                        .city(addr.getCity())
                        .state(addr.getState())
                        .postalCode(addr.getPostalCode())
                        .country(addr.getCountry())
                        .businessRegNumber(addr.getBusinessRegNumber())
                        .taxId(addr.getTaxId())
                        .build() : null)
                .build();
    }
}
