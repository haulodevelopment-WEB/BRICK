package com.brick.common.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.dailyupdate.entity.DailyUpdateAttachment;
import com.brick.dailyupdate.repository.DailyUpdateAttachmentRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Serves organization-scoped uploaded assets (/uploads/departments/**, /uploads/teams/**,
 * /uploads/daily-updates/**) only to authenticated users authorized to view the owning entity.
 */
@RestController
@RequestMapping("/uploads")
@RequiredArgsConstructor
public class UploadAccessController {

    private static final Set<String> PROTECTED_SCOPES = Set.of("departments", "teams", "daily-updates", "avatars");

    private final OrganizationAccessService accessService;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final DailyUpdateAttachmentRepository dailyUpdateAttachmentRepository;
    private final EmployeeRepository employeeRepository;
    private final UserProfileRepository userProfileRepository;

    @GetMapping("/{scope}/{fileName:.+}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> downloadScopedUpload(
            @PathVariable("scope") String scope,
            @PathVariable("fileName") String fileName) {
        String normScope = scope == null ? "" : scope.trim().toLowerCase(Locale.ROOT);
        if (!PROTECTED_SCOPES.contains(normScope)) {
            throw new ResourceNotFoundException("Upload scope not found");
        }
        if (fileName == null || fileName.isBlank()
                || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new BadRequestException("Invalid file path");
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        String publicUrl = "/uploads/" + normScope + "/" + fileName;
        authorizeScopeAccess(ctx, normScope, publicUrl);

        Path uploadRoot = Paths.get("uploads", normScope).toAbsolutePath().normalize();
        Path target = uploadRoot.resolve(fileName).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Uploaded file not found");
        }

        try {
            byte[] bytes = Files.readAllBytes(target);
            String detectedType = Files.probeContentType(target);
            MediaType mediaType = detectedType != null
                    ? MediaType.parseMediaType(detectedType)
                    : MediaType.APPLICATION_OCTET_STREAM;
            boolean isRasterImage = detectedType != null && detectedType.startsWith("image/")
                    && !detectedType.contains("svg");
            String disposition = isRasterImage ? "inline" : "attachment";

            return ResponseEntity.ok()
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + fileName.replace("\"", "_") + "\"")
                    .contentType(mediaType)
                    .body(bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read uploaded file", ex);
        }
    }

    private void authorizeScopeAccess(AccessContext ctx, String scope, String publicUrl) {
        switch (scope) {
            case "departments" -> {
                Department dept = departmentRepository.findFirstByCoverImageUrl(publicUrl).orElse(null);
                if (dept == null || dept.getOrganization() == null
                        || !Objects.equals(dept.getOrganization().getId(), ctx.organization().getId())) {
                    throw new ForbiddenException("Access denied to department asset");
                }
            }
            case "teams" -> {
                Team team = teamRepository.findFirstByLogoUrl(publicUrl).orElse(null);
                if (team == null || team.getOrganization() == null
                        || !Objects.equals(team.getOrganization().getId(), ctx.organization().getId())) {
                    throw new ForbiddenException("Access denied to team asset");
                }
            }
            case "daily-updates" -> {
                DailyUpdateAttachment att = dailyUpdateAttachmentRepository.findFirstByFileUrl(publicUrl).orElse(null);
                if (att == null || att.getOrganization() == null
                        || !Objects.equals(att.getOrganization().getId(), ctx.organization().getId())) {
                    throw new ForbiddenException("Access denied to daily update attachment");
                }
                if (att.getDailyUpdate() != null && att.getDailyUpdate().getProject() != null
                        && !accessService.canViewProject(ctx, att.getDailyUpdate().getProject())) {
                    throw new ForbiddenException("Access denied to daily update attachment");
                }
            }
            case "avatars" -> {
                Employee emp = employeeRepository.findFirstByAvatarUrl(publicUrl).orElse(null);
                if (emp != null && emp.getOrganization() != null
                        && Objects.equals(emp.getOrganization().getId(), ctx.organization().getId())) {
                    return;
                }
                UserProfile userProfile = userProfileRepository.findFirstByAvatarUrl(publicUrl).orElse(null);
                if (userProfile != null && userProfile.getUser() != null
                        && Objects.equals(userProfile.getUser().getId(), ctx.user().getId())) {
                    return;
                }
                throw new ForbiddenException("Access denied to avatar asset");
            }
            default -> throw new ResourceNotFoundException("Upload scope not found");
        }
    }
}
