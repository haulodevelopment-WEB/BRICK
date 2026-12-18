package com.brick.department.dto;

import com.brick.employee.dto.DepartmentDto;
import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentListingResponseDto {
    private SummaryStats summary;
    private List<DepartmentDto> items;
    private long totalElements;
    private int totalPages;
    private int page;
    private int size;
    private boolean canCreateDepartment;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryStats {
        private long totalDepartments;
        private long activeDepartments;
        private long totalTeams;
        private long totalEmployees;
        private long activeProjects;
    }
}
