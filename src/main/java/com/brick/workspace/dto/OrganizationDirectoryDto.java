package com.brick.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationDirectoryDto {

    private OrganizationSummary organization;
    private AddressSummary address;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationSummary {
        private UUID id;
        private String name;
        private String legalName;
        private String companyType;
        private String industry;
        private String companySize;
        private String websiteUrl;
        private Integer yearEstablished;
        private String timezone;
        private String status;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddressSummary {
        private String registeredAddress;
        private String addressLine2;
        private String city;
        private String state;
        private String postalCode;
        private String country;
        private String businessRegNumber;
        private String taxId;
    }
}
