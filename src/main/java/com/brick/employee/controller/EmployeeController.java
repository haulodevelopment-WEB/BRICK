package com.brick.employee.controller;

import com.brick.department.dto.ChangeEmployeeDepartmentRequestDto;
import com.brick.department.dto.DepartmentTransferPreviewDto;
import com.brick.department.service.DepartmentService;
import com.brick.employee.dto.*;
import com.brick.employee.dto.EmployeePlacementDto.*;
import com.brick.meeting.dto.EmployeeMentionSearchDto;
import com.brick.employee.service.EmployeePlacementService;
import com.brick.employee.service.EmployeeService;
import com.brick.security.dto.RoleManagementDto.EffectivePermissionsDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;
    private final DepartmentService departmentService;
    private final EmployeePlacementService employeePlacementService;

    @GetMapping
    public ResponseEntity<EmployeeDirectoryResponseDto> getDirectory(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "department", required = false) String department,
            @RequestParam(name = "role", required = false) String role,
            @RequestParam(name = "accessLevel", required = false) Integer accessLevel,
            @RequestParam(name = "teamId", required = false) UUID teamId,
            @RequestParam(name = "departmentId", required = false) UUID departmentId,
            @RequestParam(name = "scopeType", required = false) String scopeType,
            @RequestParam(name = "unassigned", required = false) Boolean unassigned,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "activeId", required = false) UUID activeId
    ) {
        return ResponseEntity.ok(employeeService.getDirectory(
                search, department, role, accessLevel, teamId, departmentId, scopeType, unassigned, status, activeId));
    }

    @GetMapping("/mention-search")
    public ResponseEntity<List<EmployeeMentionSearchDto>> searchForMention(
            @RequestParam(name = "q", required = false, defaultValue = "") String q
    ) {
        return ResponseEntity.ok(employeeService.searchEmployeesForMention(q));
    }

    @GetMapping("/onboarding")
    public ResponseEntity<EmployeeOnboardingDto> getOnboardingEmployees(
            @RequestParam(name = "status", required = false, defaultValue = "ALL") String status,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "departmentId", required = false) UUID departmentId,
            @RequestParam(name = "teamId", required = false) UUID teamId,
            @RequestParam(name = "page", required = false, defaultValue = "0") int page,
            @RequestParam(name = "size", required = false, defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(employeeService.getOnboardingEmployees(status, search, departmentId, teamId, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeDetailDto> getEmployeeDetail(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(employeeService.getEmployeeDetail(id));
    }

    @GetMapping("/{id}/profile")
    public ResponseEntity<EmployeeProfileResponseDto> getEmployeeProfile(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(employeeService.getEmployeeProfile(id));
    }

    @GetMapping("/{id}/organization-placement")
    public ResponseEntity<OrganizationPlacementResponseDto> getOrganizationPlacement(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(employeePlacementService.getOrganizationPlacement(id));
    }

    @GetMapping("/{id}/reporting-hierarchy")
    public ResponseEntity<EmployeeReportingHierarchyDto> getReportingHierarchy(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(employeePlacementService.getReportingHierarchy(id));
    }

    @PutMapping("/{id}/role")
    public ResponseEntity<EffectivePermissionsDto> changeEmployeeRole(
            @PathVariable("id") UUID id,
            @RequestBody ChangeEmployeeRoleRequestDto req) {
        return ResponseEntity.ok(employeePlacementService.changeEmployeeRole(id, req));
    }

    @PutMapping("/{id}/department")
    public ResponseEntity<DepartmentTransferPreviewDto> changeEmployeeDepartment(
            @PathVariable("id") UUID id,
            @RequestBody ChangePrimaryDepartmentRequestDto req) {
        return ResponseEntity.ok(employeePlacementService.changeEmployeeDepartment(id, req));
    }

    @PutMapping("/{id}/reporting-manager")
    public ResponseEntity<OrganizationPlacementResponseDto> updateReportingManager(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) ChangeReportingManagerRequestDto req) {
        return ResponseEntity.ok(employeePlacementService.updateReportingManager(id, req));
    }

    @PostMapping
    public ResponseEntity<EmployeeDto> createEmployee(@Valid @RequestBody CreateEmployeeRequestDto req) {
        EmployeeDto created = employeeService.createEmployee(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{id}/responsibilities")
    public ResponseEntity<EmployeeResponsibilityDto> addResponsibility(
            @PathVariable("id") UUID id,
            @Valid @RequestBody AddResponsibilityRequestDto req
    ) {
        EmployeeResponsibilityDto created = employeeService.addResponsibility(id, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/{id}/responsibilities/{respId}")
    public ResponseEntity<Map<String, Object>> deleteResponsibility(
            @PathVariable("id") UUID id,
            @PathVariable("respId") UUID respId
    ) {
        employeeService.deleteResponsibility(id, respId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Responsibility deleted"));
    }

    @GetMapping("/roles")
    public ResponseEntity<List<WorkspaceRoleDto>> getRoles() {
        return ResponseEntity.ok(employeeService.getRoles());
    }

    @PostMapping("/roles")
    public ResponseEntity<WorkspaceRoleDto> createRole(@RequestBody WorkspaceRoleDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.createRole(req));
    }

    @GetMapping("/structure")
    public ResponseEntity<TeamStructureNodeDto> getTeamStructure() {
        return ResponseEntity.ok(employeeService.getTeamStructure());
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<EmployeeDto> updateStatus(
            @PathVariable("id") UUID id,
            @RequestBody Map<String, String> body
    ) {
        String status = body.getOrDefault("status", "ACTIVE");
        return ResponseEntity.ok(employeeService.updateEmployeeStatus(id, status));
    }

    @GetMapping("/{id}/department-transfer-preview")
    public ResponseEntity<DepartmentTransferPreviewDto> previewDepartmentTransfer(
            @PathVariable("id") UUID id,
            @RequestParam("targetDepartmentId") UUID targetDepartmentId
    ) {
        return ResponseEntity.ok(departmentService.previewEmployeeDepartmentTransfer(id, targetDepartmentId));
    }

    @PostMapping("/{id}/change-department")
    public ResponseEntity<DepartmentTransferPreviewDto> changeDepartment(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ChangeEmployeeDepartmentRequestDto req
    ) {
        return ResponseEntity.ok(departmentService.executeEmployeeDepartmentTransfer(id, req));
    }

    @PostMapping("/{id}/department-transfers")
    public ResponseEntity<DepartmentTransferPreviewDto> transferDepartment(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ChangeEmployeeDepartmentRequestDto req
    ) {
        return ResponseEntity.ok(departmentService.executeEmployeeDepartmentTransfer(id, req));
    }
}
