package com.brick.department.dto;

import com.brick.security.OrganizationAccessService.CandidateEmployee;
import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentOptionsDto {
    private List<String> categories;
    private List<String> icons;
    private List<String> visibilityOptions;
    private List<ParentDepartmentOption> parentDepartments;
    private List<CandidateEmployee> employees;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ParentDepartmentOption {
        private UUID id;
        private String code;
        private String name;
        private String status;
    }
}
