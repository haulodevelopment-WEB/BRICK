package com.brick.profile.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeePrivacyDto {
    private String phoneVisibility;
    private String bioVisibility;
    private String emailVisibility;
    private String dateOfBirthVisibility;
    private String addressVisibility;
    private String emergencyContactVisibility;
    private String performanceVisibility;
    private String documentsVisibility;
}
