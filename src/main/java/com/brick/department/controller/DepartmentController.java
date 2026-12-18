package com.brick.department.controller;

import com.brick.department.dto.*;
import com.brick.department.service.DepartmentService;
import com.brick.employee.dto.CreateDepartmentRequestDto;
import com.brick.employee.dto.DepartmentDto;
import com.brick.team.dto.TeamDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @GetMapping
    public ResponseEntity<List<DepartmentDto>> getDepartments() {
        return ResponseEntity.ok(departmentService.getDepartments());
    }

    @GetMapping("/directory")
    public ResponseEntity<DepartmentListingResponseDto> getDepartmentsDirectory(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "scopeType", required = false) String scopeType,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "teamId", required = false) UUID teamId,
            @RequestParam(value = "sortBy", defaultValue = "name") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "asc") String sortDir,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(departmentService.getDepartmentsDirectory(
                search, status, category, scopeType, departmentId, teamId, sortBy, sortDir, page, size));
    }

    @GetMapping("/options")
    public ResponseEntity<DepartmentOptionsDto> getDepartmentOptions(
            @RequestParam(value = "excludeDepartmentId", required = false) UUID excludeDepartmentId) {
        return ResponseEntity.ok(departmentService.getDepartmentOptions(excludeDepartmentId));
    }

    @PostMapping
    public ResponseEntity<DepartmentDto> createDepartment(@Valid @RequestBody CreateDepartmentRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(departmentService.createDepartment(req));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DepartmentDetailResponseDto> getDepartmentDetail(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(departmentService.getDepartmentDetail(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DepartmentDto> updateDepartment(
            @PathVariable("id") UUID id,
            @RequestBody UpdateDepartmentRequestDto req) {
        return ResponseEntity.ok(departmentService.updateDepartment(id, req));
    }

    @PostMapping("/{id}/head")
    public ResponseEntity<DepartmentDto> assignDepartmentHead(
            @PathVariable("id") UUID id,
            @RequestBody UpdateDepartmentRequestDto req) {
        return ResponseEntity.ok(departmentService.updateDepartment(id, req));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<DepartmentDto> changeDepartmentStatus(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateStatusRequestDto req) {
        return ResponseEntity.ok(departmentService.changeDepartmentStatus(id, req));
    }

    @GetMapping("/{id}/teams")
    public ResponseEntity<List<TeamDto>> getDepartmentTeams(
            @PathVariable("id") UUID id,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status) {
        return ResponseEntity.ok(departmentService.getDepartmentTeams(id, search, status));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<DepartmentMemberDto>> getDepartmentMembers(
            @PathVariable("id") UUID id,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status) {
        return ResponseEntity.ok(departmentService.getDepartmentMembers(id, search, status));
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<List<DepartmentMemberDto>> assignMembers(
            @PathVariable("id") UUID id,
            @Valid @RequestBody AssignDepartmentMembersRequestDto req) {
        return ResponseEntity.ok(departmentService.assignMembers(id, req));
    }

    @GetMapping("/{id}/members/{employeeId}/removal-preview")
    public ResponseEntity<DepartmentMemberRemovalPreviewDto> previewMemberRemoval(
            @PathVariable("id") UUID id,
            @PathVariable("employeeId") UUID employeeId) {
        return ResponseEntity.ok(departmentService.previewDepartmentMemberRemoval(id, employeeId));
    }

    @DeleteMapping("/{id}/members/{employeeId}")
    public ResponseEntity<Map<String, Object>> removeMember(
            @PathVariable("id") UUID id,
            @PathVariable("employeeId") UUID employeeId,
            @RequestParam(value = "removeTeams", defaultValue = "true") boolean removeTeams) {
        departmentService.removeDepartmentMember(id, employeeId, removeTeams);
        return ResponseEntity.ok(Map.of("success", true, "message", "Member removed from department"));
    }

    @GetMapping("/{id}/projects")
    public ResponseEntity<List<DepartmentProjectDto>> getDepartmentProjects(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(departmentService.getDepartmentProjects(id));
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<Page<DepartmentActivityDto>> getDepartmentActivity(
            @PathVariable("id") UUID id,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(departmentService.getDepartmentActivity(id, page, size));
    }
}
