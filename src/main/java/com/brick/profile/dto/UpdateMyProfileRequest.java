package com.brick.profile.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMyProfileRequest {

    @Size(max = 100, message = "First name cannot exceed 100 characters")
    private String firstName;

    @Size(max = 100, message = "Middle name cannot exceed 100 characters")
    private String middleName;

    @Size(max = 100, message = "Last name cannot exceed 100 characters")
    private String lastName;

    @Size(max = 150, message = "Display name cannot exceed 150 characters")
    private String displayName;

    private LocalDate dateOfBirth;

    @Size(max = 50, message = "Gender cannot exceed 50 characters")
    private String gender;

    @Email(message = "Personal email must be a valid email address")
    @Size(max = 255)
    private String personalEmail;

    @Size(max = 50, message = "Phone number cannot exceed 50 characters")
    private String phoneNumber;

    @Size(max = 50, message = "Alternate phone cannot exceed 50 characters")
    private String alternatePhone;

    @Size(max = 2000, message = "About me bio cannot exceed 2000 characters")
    private String bio;

    @Valid
    private AddressInput address;

    @Valid
    private EmergencyContactInput emergencyContact;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddressInput {
        @Size(max = 255)
        private String streetAddress;
        @Size(max = 100)
        private String city;
        @Size(max = 100)
        private String state;
        @Size(max = 100)
        private String country;
        @Size(max = 30)
        private String postalCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmergencyContactInput {
        @Size(max = 150)
        private String contactName;
        @Size(max = 80)
        private String relationship;
        @Size(max = 50)
        private String phoneNumber;
        @Size(max = 50)
        private String alternatePhone;
        private Boolean clear;
    }
}
