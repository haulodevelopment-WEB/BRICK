package com.brick.project.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.project.dto.*;
import com.brick.project.service.ProjectAccessAndTransferService;
import com.brick.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectAccessAndTransferService projectAccessAndTransferService;

    @GetMapping
    public ResponseEntity<List<ProjectItemDto>> listProjects() {
        return ResponseEntity.ok(projectService.listAccessibleProjects());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProjectAccessSummaryDto> getProject(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectAccessAndTransferService.getProjectSummary(parseUuid(id, "Project ID")));
    }

    @GetMapping("/{id}/access")
    public ResponseEntity<ProjectAccessSummaryDto> getProjectAccess(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectAccessAndTransferService.getProjectAccessSummary(parseUuid(id, "Project ID")));
    }

    @GetMapping("/{id}/team-transfer-preview")
    public ResponseEntity<ProjectTransferPreviewDto> previewProjectTeamTransfer(
            @PathVariable("id") String id,
            @RequestParam("targetTeamId") UUID targetTeamId) {
        return ResponseEntity.ok(projectAccessAndTransferService.previewTeamTransfer(parseUuid(id, "Project ID"), targetTeamId));
    }

    @PutMapping("/{id}/team")
    public ResponseEntity<ProjectAccessSummaryDto> transferProjectTeam(
            @PathVariable("id") String id,
            @RequestBody TransferProjectTeamRequestDto request) {
        return ResponseEntity.ok(projectAccessAndTransferService.transferProjectTeam(parseUuid(id, "Project ID"), request));
    }

    @PostMapping("/{id}/access-grants")
    public ResponseEntity<ProjectAccessSummaryDto.AccessGrantDto> createProjectAccessGrant(
            @PathVariable("id") String id,
            @RequestBody CreateProjectAccessGrantRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectAccessAndTransferService.createAccessGrant(parseUuid(id, "Project ID"), request));
    }

    @DeleteMapping("/{id}/access-grants/{grantId}")
    public ResponseEntity<Void> revokeProjectAccessGrant(
            @PathVariable("id") String id,
            @PathVariable("grantId") UUID grantId) {
        projectAccessAndTransferService.revokeAccessGrant(parseUuid(id, "Project ID"), grantId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<ProjectAccessSummaryDto.MemberAccessDto>> getProjectMembers(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectAccessAndTransferService.listProjectMembers(parseUuid(id, "Project ID")));
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<ProjectAccessSummaryDto.MemberAccessDto> addProjectMember(
            @PathVariable("id") String id,
            @RequestBody ProjectMemberRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectAccessAndTransferService.addProjectMember(parseUuid(id, "Project ID"), request));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> removeProjectMember(
            @PathVariable("id") String id,
            @PathVariable("userId") UUID userId) {
        projectAccessAndTransferService.removeProjectMember(parseUuid(id, "Project ID"), userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/reports")
    public ResponseEntity<ProjectReportSummaryDto> getProjectReports(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectAccessAndTransferService.getProjectReportSummary(parseUuid(id, "Project ID")));
    }

    @GetMapping("/options")
    public ResponseEntity<ProjectOptionsDto> getProjectOptions() {
        return ResponseEntity.ok(projectService.getProjectOptions());
    }

    @GetMapping("/unassigned")
    public ResponseEntity<List<ProjectItemDto>> getUnassignedProjects() {
        return ResponseEntity.ok(projectService.getUnassignedProjects());
    }

    @PatchMapping("/{id}/assign")
    public ResponseEntity<ProjectItemDto> assignProjectLead(
            @PathVariable("id") String id,
            @RequestBody AssignLeadRequestDto request) {
        return ResponseEntity.ok(projectService.assignProjectLead(parseUuid(id, "Project ID"), request.getOwnerId()));
    }

    @PatchMapping("/{id}/lead")
    public ResponseEntity<ProjectAccessSummaryDto> updateProjectTeamLead(
            @PathVariable("id") String id,
            @RequestBody java.util.Map<String, String> request) {
        String rawLeadId = request != null ? request.get("teamLeadId") : null;
        return ResponseEntity.ok(projectAccessAndTransferService.updateProjectLead(
                parseUuid(id, "Project ID"),
                parseUuid(rawLeadId, "Team Lead ID")));
    }

    @GetMapping("/data")
    public ResponseEntity<ProjectDashboardDto> getProjectDashboardData() {
        return ResponseEntity.ok(projectService.getProjectDashboardData());
    }

    @GetMapping("/{id}/overview")
    public ResponseEntity<ProjectOverviewDto> getProjectOverview(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.getProjectOverview(id));
    }

    @PutMapping("/{id}/specification")
    public ResponseEntity<ProjectOverviewDto.SpecificationDto> updateProjectSpecification(
            @PathVariable("id") String id,
            @RequestBody UpdateProjectSpecificationRequestDto request) {
        return ResponseEntity.ok(projectService.updateProjectSpecification(id, request));
    }

    @GetMapping("/{id}/tasks")
    public ResponseEntity<ProjectTasksDto> getProjectTasks(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.getProjectTasks(id));
    }

    @GetMapping("/{id}/documents")
    public ResponseEntity<ProjectDocumentsDto> getProjectDocuments(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.getProjectDocuments(id));
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<ProjectActivityDto> getProjectActivity(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.getProjectActivity(id));
    }

    @PostMapping
    public ResponseEntity<ProjectItemDto> createProject(@RequestBody CreateProjectRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.createProject(request));
    }

    @GetMapping("/{id}/teams")
    public ResponseEntity<List<com.brick.team.dto.TeamDto>> getProjectTeams(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(projectService.getProjectTeams(id));
    }

    @PutMapping("/{id}/teams")
    public ResponseEntity<List<com.brick.team.dto.TeamDto>> assignProjectTeams(
            @PathVariable("id") UUID id,
            @RequestBody AssignProjectTeamsRequestDto request) {
        return ResponseEntity.ok(projectService.assignProjectTeams(id, request));
    }

    @PostMapping("/documents")
    public ResponseEntity<ProjectDocumentsDto.DocumentItemDto> createDocument(@RequestBody CreateDocumentRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.createDocument(request));
    }

    @GetMapping("/pinned")
    public ResponseEntity<List<PinnedProjectDto>> getPinnedProjects() {
        return ResponseEntity.ok(projectService.getPinnedProjectsForCurrentUser());
    }

    @GetMapping("/ongoing-available")
    public ResponseEntity<List<OngoingProjectOptionDto>> getOngoingProjectsAvailable() {
        return ResponseEntity.ok(projectService.getOngoingProjectsAvailableForPinning());
    }

    @PostMapping("/{id}/pin")
    public ResponseEntity<PinnedProjectDto> pinProject(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.pinProjectForCurrentUser(parseUuid(id, "Project ID")));
    }

    @DeleteMapping("/{id}/pin")
    public ResponseEntity<Void> unpinProject(@PathVariable("id") String id) {
        projectService.unpinProjectForCurrentUser(parseUuid(id, "Project ID"));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ProjectItemDto> updateProjectStatus(
            @PathVariable("id") String id,
            @RequestBody UpdateProjectStatusRequestDto request) {
        return ResponseEntity.ok(projectService.updateProjectStatus(parseUuid(id, "Project ID"), request));
    }

    @GetMapping("/{id}/status-history")
    public ResponseEntity<List<ProjectStatusHistoryDto>> getProjectStatusHistory(@PathVariable("id") String id) {
        return ResponseEntity.ok(projectService.getProjectStatusHistory(parseUuid(id, "Project ID")));
    }

    @PostMapping("/{id}/decisions")
    public ResponseEntity<ProjectDecisionResponseDto> createProjectDecision(
            @PathVariable("id") String id,
            @RequestBody CreateProjectDecisionRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProjectDecision(parseUuid(id, "Project ID"), request));
    }

    @PutMapping("/{id}/documents/{docId}")
    public ResponseEntity<ProjectDocumentsDto.DocumentItemDto> updateDocument(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @RequestBody UpdateProjectDocumentRequestDto request) {
        return ResponseEntity.ok(projectService.updateDocument(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID"), request));
    }

    @DeleteMapping("/{id}/documents/{docId}")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId) {
        projectService.deleteDocument(parseUuid(id, "Project ID"), parseUuid(docId, "Document ID"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/documents/{docId}")
    public ResponseEntity<ProjectDocumentsDto.DocumentViewerDto> getDocumentDetail(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId) {
        return ResponseEntity.ok(projectService.getProjectDocumentDetail(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID")));
    }

    @GetMapping("/{id}/documents/{docId}/history")
    public ResponseEntity<java.util.List<ProjectDocumentsDto.DocumentHistoryDto>> getDocumentHistory(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId) {
        return ResponseEntity.ok(projectService.getProjectDocumentHistory(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID")));
    }

    @PostMapping("/{id}/documents/{docId}/resources")
    public ResponseEntity<ProjectDocumentsDto.DocumentResourceDto> addDocumentResource(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @RequestBody java.util.Map<String, String> request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.addDocumentResource(
                parseUuid(id, "Project ID"),
                parseUuid(docId, "Document ID"),
                request != null ? request.get("resourceType") : null,
                request != null ? request.get("label") : null,
                request != null ? request.get("url") : null));
    }

    @PostMapping("/{id}/documents/{docId}/resources/upload")
    public ResponseEntity<ProjectDocumentsDto.DocumentResourceDto> uploadDocumentImage(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "label", required = false) String label) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.addDocumentImageUpload(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID"), file, label));
    }

    @DeleteMapping("/{id}/documents/{docId}/resources/{resourceId}")
    public ResponseEntity<Void> deleteDocumentResource(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @PathVariable("resourceId") String resourceId) {
        projectService.deleteDocumentResource(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID"), parseUuid(resourceId, "Resource ID"));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/documents/{docId}/comments")
    public ResponseEntity<ProjectDocumentsDto.DocumentCommentDto> addDocumentComment(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @RequestBody java.util.Map<String, String> request) {
        String rawParent = request != null ? request.get("parentCommentId") : null;
        UUID parentId = (rawParent != null && !rawParent.isBlank()) ? parseUuid(rawParent, "Parent Comment ID") : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.addDocumentComment(
                parseUuid(id, "Project ID"),
                parseUuid(docId, "Document ID"),
                parentId,
                request != null ? request.get("body") : null));
    }

    @DeleteMapping("/{id}/documents/{docId}/comments/{commentId}")
    public ResponseEntity<Void> deleteDocumentComment(
            @PathVariable("id") String id,
            @PathVariable("docId") String docId,
            @PathVariable("commentId") String commentId) {
        projectService.deleteDocumentComment(
                parseUuid(id, "Project ID"), parseUuid(docId, "Document ID"), parseUuid(commentId, "Comment ID"));
        return ResponseEntity.noContent().build();
    }

    private UUID parseUuid(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException(fieldLabel + " is required");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid " + fieldLabel + " format: " + raw);
        }
    }
}
