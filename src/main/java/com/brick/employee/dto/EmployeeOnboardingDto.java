package com.brick.employee.dto;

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
public class EmployeeOnboardingDto {

    private Summary summary;
    private List<Item> items;
    private int page;
    private int size;
    private long totalItems;
    private int totalPages;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {
        private long totalEmployees;
        private long passwordPending;
        private long profilePending;
        private long completed;
        private boolean canCreate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private UUID employeeId;
        private UUID userId;
        private String fullName;
        private String email;
        private String jobTitle;
        private String departmentName;
        private String teamName;
        private String roleLabel;
        private LocalDate joiningDate;
        private String accountStatus;
        private boolean mustChangePassword;
        private boolean onboardingProfileRequired;
        private String onboardingStatus;
    }
}
