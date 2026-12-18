package com.brick.team.controller;

import com.brick.calendar.dto.CalendarEventDto;
import com.brick.department.dto.DepartmentProjectDto;
import com.brick.department.dto.UpdateStatusRequestDto;
import com.brick.team.dto.*;
import com.brick.team.service.TeamService;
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
@RequestMapping("/api/teams")
@RequiredArgsConstructor
public class TeamController {

    private final TeamService teamService;

    @GetMapping
    public ResponseEntity<List<TeamDto>> getTeams(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "leadId", required = false) UUID leadId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "category", required = false) String category) {
        return ResponseEntity.ok(teamService.getTeams(search, departmentId, leadId, status, category));
    }

    @GetMapping("/directory")
    public ResponseEntity<TeamListingResponseDto> getTeamsDirectory(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "teamId", required = false) UUID teamId,
            @RequestParam(value = "scopeType", required = false) String scopeType,
            @RequestParam(value = "leadId", required = false) UUID leadId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "scope", required = false) String scope,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(teamService.getTeamsDirectory(
                search, departmentId, teamId, scopeType, leadId, status, category, scope, page, size));
    }

    @GetMapping("/visible")
    public ResponseEntity<TeamListingResponseDto> getVisibleTeams(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "teamId", required = false) UUID teamId,
            @RequestParam(value = "scopeType", required = false) String scopeType,
            @RequestParam(value = "leadId", required = false) UUID leadId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "scope", required = false) String scope,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(teamService.getTeamsDirectory(
                search, departmentId, teamId, scopeType, leadId, status, category, scope, page, size));
    }

    @GetMapping("/options")
    public ResponseEntity<TeamOptionsDto> getTeamOptions(
            @RequestParam(value = "departmentId", required = false) UUID departmentId) {
        return ResponseEntity.ok(teamService.getTeamOptions(departmentId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TeamDto> getTeamDetail(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(teamService.getTeamDetail(id));
    }

    @PostMapping
    public ResponseEntity<TeamDto> createTeam(@Valid @RequestBody CreateTeamRequestDto req) {
        TeamDto created = teamService.createTeam(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TeamDto> updateTeam(
            @PathVariable("id") UUID id,
            @RequestBody UpdateTeamRequestDto req) {
        return ResponseEntity.ok(teamService.updateTeam(id, req));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<TeamDto> changeTeamStatus(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateStatusRequestDto req) {
        return ResponseEntity.ok(teamService.changeTeamStatus(id, req.getStatus(), req.getReason()));
    }

    @PatchMapping("/{id}/archive")
    public ResponseEntity<TeamDto> archiveTeam(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) UpdateStatusRequestDto req) {
        String reason = req != null ? req.getReason() : null;
        return ResponseEntity.ok(teamService.changeTeamStatus(id, "ARCHIVED", reason));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<TeamMemberDto>> getTeamMembers(
            @PathVariable("id") UUID id,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", defaultValue = "ACTIVE") String status) {
        return ResponseEntity.ok(teamService.getTeamMembers(id, search, status));
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<List<TeamMemberDto>> addTeamMembers(
            @PathVariable("id") UUID id,
            @Valid @RequestBody AddTeamMembersRequestDto req) {
        return ResponseEntity.ok(teamService.addTeamMembers(id, req));
    }

    @PatchMapping("/{id}/members/{employeeId}")
    public ResponseEntity<TeamMemberDto> updateMemberRole(
            @PathVariable("id") UUID id,
            @PathVariable("employeeId") UUID employeeId,
            @Valid @RequestBody UpdateTeamMemberRoleRequestDto req) {
        return ResponseEntity.ok(teamService.updateMemberRole(id, employeeId, req.getMemberRole()));
    }

    @DeleteMapping("/{id}/members/{employeeId}")
    public ResponseEntity<Map<String, Object>> removeTeamMember(
            @PathVariable("id") UUID id,
            @PathVariable("employeeId") UUID employeeId) {
        teamService.removeTeamMember(id, employeeId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Member removed from team"));
    }

    @PutMapping("/{id}/lead")
    public ResponseEntity<TeamDto> changeTeamLead(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ChangeTeamLeadRequestDto req) {
        return ResponseEntity.ok(teamService.changeTeamLead(id, req));
    }

    @PostMapping("/{id}/lead")
    public ResponseEntity<TeamDto> assignTeamLeadAlias(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ChangeTeamLeadRequestDto req) {
        return ResponseEntity.ok(teamService.changeTeamLead(id, req));
    }

    @GetMapping("/{id}/department-transfer-preview")
    public ResponseEntity<TeamDepartmentTransferPreviewDto> previewTeamDepartmentTransfer(
            @PathVariable("id") UUID id,
            @RequestParam("targetDepartmentId") UUID targetDepartmentId) {
        return ResponseEntity.ok(teamService.previewTeamDepartmentTransfer(id, targetDepartmentId));
    }

    @PostMapping("/{id}/department-transfers")
    public ResponseEntity<TeamDto> transferTeamDepartment(
            @PathVariable("id") UUID id,
            @Valid @RequestBody TransferTeamDepartmentRequestDto req) {
        return ResponseEntity.ok(teamService.transferTeamDepartment(id, req));
    }

    @PutMapping("/{id}/permissions")
    public ResponseEntity<List<String>> updateTeamPermissions(
            @PathVariable("id") UUID id,
            @RequestBody UpdateTeamPermissionsRequestDto req) {
        return ResponseEntity.ok(teamService.updateTeamPermissions(id, req));
    }

    @GetMapping("/{id}/projects")
    public ResponseEntity<List<DepartmentProjectDto>> getTeamProjects(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(teamService.getTeamProjects(id));
    }

    @GetMapping("/{id}/tasks")
    public ResponseEntity<List<TeamTaskDto>> getTeamTasks(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(teamService.getTeamTasks(id));
    }

    @GetMapping("/{id}/calendar")
    public ResponseEntity<List<CalendarEventDto>> getTeamCalendar(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(teamService.getTeamCalendar(id));
    }

    @GetMapping("/{id}/reports")
    public ResponseEntity<TeamReportsDto> getTeamReports(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(teamService.getTeamReports(id));
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<Page<TeamActivityDto>> getTeamActivity(
            @PathVariable("id") UUID id,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(teamService.getTeamActivity(id, page, size));
    }
}
