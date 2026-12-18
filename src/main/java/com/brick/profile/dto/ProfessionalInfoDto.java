package com.brick.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfessionalInfoDto {

    private UUID employeeId;
    private String employeeCode;
    private String jobTitle;
    private String employmentType;
    private String workLocation;
    private LocalDate joiningDate;
    private UUID departmentId;
    private String departmentName;
    private String departmentHeadName;
    private String reportingManagerName;
    private UUID organizationId;
    private String organizationName;
    private String organizationRole;
    private List<MyProfileDto.TeamMembershipSummaryDto> teams;
    private OrganizationHierarchyDto hierarchy;

    private List<SkillDto> skills;
    private List<CertificationDto> certifications;
    private List<EducationDto> education;
    private List<WorkExperienceDto> workExperience;
    private List<LanguageDto> languages;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationHierarchyDto {
        private String organizationName;
        private String departmentName;
        private String departmentHeadName;
        private String primaryTeamName;
        private String primaryTeamLeadName;
        private String employeeName;
        private String employeeJobTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkillDto {
        private UUID id;
        private String skillName;
        private String proficiencyLevel;
        private Integer yearsOfExperience;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CertificationDto {
        private UUID id;
        private String name;
        private String issuingOrganization;
        private String credentialId;
        private String credentialUrl;
        private LocalDate issuedDate;
        private LocalDate expiryDate;
        private String verificationStatus;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EducationDto {
        private UUID id;
        private String institution;
        private String degree;
        private String fieldOfStudy;
        private Integer startYear;
        private Integer endYear;
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkExperienceDto {
        private UUID id;
        private String companyName;
        private String jobTitle;
        private String location;
        private LocalDate startDate;
        private LocalDate endDate;
        private boolean current;
        private String summary;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LanguageDto {
        private UUID id;
        private String languageName;
        private String proficiency;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkillRequest {
        @NotBlank(message = "Skill name is required")
        @Size(max = 120)
        private String skillName;
        @Size(max = 40)
        private String proficiencyLevel;
        private Integer yearsOfExperience;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CertificationRequest {
        @NotBlank(message = "Certification name is required")
        @Size(max = 180)
        private String name;
        @Size(max = 180)
        private String issuingOrganization;
        @Size(max = 120)
        private String credentialId;
        @Size(max = 500)
        private String credentialUrl;
        private LocalDate issuedDate;
        private LocalDate expiryDate;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EducationRequest {
        @NotBlank(message = "Institution is required")
        @Size(max = 180)
        private String institution;
        @Size(max = 150)
        private String degree;
        @Size(max = 150)
        private String fieldOfStudy;
        private Integer startYear;
        private Integer endYear;
        @Size(max = 1500)
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkExperienceRequest {
        @NotBlank(message = "Company name is required")
        @Size(max = 180)
        private String companyName;
        @NotBlank(message = "Job title is required")
        @Size(max = 150)
        private String jobTitle;
        @Size(max = 120)
        private String location;
        private LocalDate startDate;
        private LocalDate endDate;
        private Boolean current;
        @Size(max = 1500)
        private String summary;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LanguageRequest {
        @NotBlank(message = "Language name is required")
        @Size(max = 80)
        private String languageName;
        @Size(max = 50)
        private String proficiency;
    }
}
