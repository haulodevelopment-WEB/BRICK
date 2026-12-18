package com.brick.workspace.controller;

import com.brick.employee.dto.EmployeePlacementDto.OrganizationHierarchyResponseDto;
import com.brick.employee.service.EmployeePlacementService;
import com.brick.workspace.dto.OrganizationDirectoryDto;
import com.brick.workspace.dto.WorkspaceOverviewDto;
import com.brick.workspace.dto.WorkspaceScopeResponseDto;
import com.brick.workspace.service.OrganizationDirectoryService;
import com.brick.workspace.service.WorkspaceOverviewService;
import com.brick.workspace.service.WorkspaceScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/workspace")
@RequiredArgsConstructor
public class WorkspaceOverviewController {

    private final WorkspaceOverviewService workspaceOverviewService;
    private final OrganizationDirectoryService organizationDirectoryService;
    private final EmployeePlacementService employeePlacementService;
    private final WorkspaceScopeService workspaceScopeService;

    @GetMapping("/scopes")
    public ResponseEntity<WorkspaceScopeResponseDto> getScopes() {
        return ResponseEntity.ok(workspaceScopeService.getAvailableScopes());
    }

    @GetMapping("/organization-hierarchy")
    public ResponseEntity<OrganizationHierarchyResponseDto> getOrganizationHierarchy() {
        return ResponseEntity.ok(employeePlacementService.getAuthorizedOrganizationHierarchy());
    }

    @GetMapping("/organization-directory")
    public ResponseEntity<OrganizationDirectoryDto> getOrganizationDirectory() {
        return ResponseEntity.ok(organizationDirectoryService.getOrganizationDirectory());
    }

    @GetMapping("/overview")
    public ResponseEntity<WorkspaceOverviewDto> getOverview(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false, defaultValue = "30d") String range,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(workspaceOverviewService.getOverview(
                organizationId, range, fromDate, toDate, scopeType, departmentId, teamId));
    }

    @GetMapping("/structure")
    public ResponseEntity<WorkspaceOverviewDto.StructureDto> getStructure(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(workspaceOverviewService.getStructure(
                organizationId, search, scopeType, departmentId, teamId));
    }

    @GetMapping("/distribution")
    public ResponseEntity<WorkspaceOverviewDto.DistributionDto> getDistribution(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(workspaceOverviewService.getDistribution(
                organizationId, scopeType, departmentId, teamId));
    }

    @GetMapping("/attention")
    public ResponseEntity<List<WorkspaceOverviewDto.AttentionItemDto>> getAttention(
            @RequestParam(required = false) UUID organizationId) {
        return ResponseEntity.ok(workspaceOverviewService.getAttentionItems(organizationId));
    }

    @GetMapping("/activity")
    public ResponseEntity<WorkspaceOverviewDto.ActivityPageDto> getActivity(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false, defaultValue = "30d") String range,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(workspaceOverviewService.getActivity(
                organizationId, range, fromDate, toDate, employeeId, departmentId, teamId, eventType, page, size));
    }

    @GetMapping("/permissions")
    public ResponseEntity<WorkspaceOverviewDto.WorkspacePermissionsDto> getPermissions(
            @RequestParam(required = false) UUID organizationId) {
        return ResponseEntity.ok(workspaceOverviewService.getPermissions(organizationId));
    }
}
