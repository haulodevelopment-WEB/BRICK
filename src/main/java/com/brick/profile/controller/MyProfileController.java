package com.brick.profile.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.dto.*;
import com.brick.profile.dto.ProfessionalInfoDto.*;
import com.brick.profile.dto.ProfileOverviewDto.ProfileActivityItemDto;
import com.brick.profile.dto.ProfileOverviewDto.ProfileProjectItemDto;
import com.brick.profile.dto.ProfileWorkDto.*;
import com.brick.profile.dto.RoleProfileContextDto.*;
import com.brick.profile.service.MyProfileService;
import com.brick.profile.service.ProfileImageService;
import com.brick.profile.service.ProfilePrivacyService;
import com.brick.profile.service.ProfileUpdateService;
import com.brick.profile.service.RoleProfileContextService;
import com.brick.security.OrganizationAccessService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MyProfileController {

    private final MyProfileService myProfileService;
    private final ProfileUpdateService profileUpdateService;
    private final ProfileImageService profileImageService;
    private final ProfilePrivacyService profilePrivacyService;
    private final RoleProfileContextService roleProfileContextService;
    private final OrganizationAccessService accessService;

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<MyProfileDto>> getMyProfile() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyProfile()));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<MyProfileDto>> updateMyProfile(@Valid @RequestBody UpdateMyProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Profile updated successfully", profileUpdateService.updateMyProfile(request)));
    }

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<ProfileOverviewDto>> getOverview() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getOverview()));
    }

    @GetMapping("/professional")
    public ResponseEntity<ApiResponse<ProfessionalInfoDto>> getProfessionalInfo() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getProfessionalInfo()));
    }

    @PostMapping("/professional/skills")
    public ResponseEntity<ApiResponse<SkillDto>> addSkill(@Valid @RequestBody SkillRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Skill added", profileUpdateService.addSkill(request)));
    }

    @DeleteMapping("/professional/skills/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSkill(@PathVariable UUID id) {
        profileUpdateService.deleteSkill(id);
        return ResponseEntity.ok(ApiResponse.success("Skill removed", null));
    }

    @PostMapping("/professional/certifications")
    public ResponseEntity<ApiResponse<CertificationDto>> addCertification(@Valid @RequestBody CertificationRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Certification added", profileUpdateService.addCertification(request)));
    }

    @DeleteMapping("/professional/certifications/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteCertification(@PathVariable UUID id) {
        profileUpdateService.deleteCertification(id);
        return ResponseEntity.ok(ApiResponse.success("Certification removed", null));
    }

    @PostMapping("/professional/education")
    public ResponseEntity<ApiResponse<EducationDto>> addEducation(@Valid @RequestBody EducationRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Education added", profileUpdateService.addEducation(request)));
    }

    @DeleteMapping("/professional/education/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteEducation(@PathVariable UUID id) {
        profileUpdateService.deleteEducation(id);
        return ResponseEntity.ok(ApiResponse.success("Education removed", null));
    }

    @PostMapping("/professional/experience")
    public ResponseEntity<ApiResponse<WorkExperienceDto>> addWorkExperience(@Valid @RequestBody WorkExperienceRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Work experience added", profileUpdateService.addWorkExperience(request)));
    }

    @DeleteMapping("/professional/experience/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteWorkExperience(@PathVariable UUID id) {
        profileUpdateService.deleteWorkExperience(id);
        return ResponseEntity.ok(ApiResponse.success("Work experience removed", null));
    }

    @PostMapping("/professional/languages")
    public ResponseEntity<ApiResponse<LanguageDto>> addLanguage(@Valid @RequestBody LanguageRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Language added", profileUpdateService.addLanguage(request)));
    }

    @DeleteMapping("/professional/languages/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteLanguage(@PathVariable UUID id) {
        profileUpdateService.deleteLanguage(id);
        return ResponseEntity.ok(ApiResponse.success("Language removed", null));
    }

    @GetMapping("/activity")
    public ResponseEntity<ApiResponse<List<ProfileActivityItemDto>>> getMyActivity(
            @RequestParam(required = false) String dateRange,
            @RequestParam(required = false) String category) {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyActivity(dateRange, category)));
    }

    @GetMapping("/projects")
    public ResponseEntity<ApiResponse<List<ProfileProjectItemDto>>> getMyProjects() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyProjects()));
    }

    @GetMapping("/tasks")
    public ResponseEntity<ApiResponse<ProfileTasksResponse>> getMyTasks(@RequestParam(required = false) String filter) {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyTasks(filter)));
    }

    @GetMapping("/meetings")
    public ResponseEntity<ApiResponse<ProfileMeetingsResponse>> getMyMeetings(@RequestParam(required = false) String filter) {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyMeetings(filter)));
    }

    @GetMapping("/documents")
    public ResponseEntity<ApiResponse<ProfileDocumentsResponse>> getMyDocuments() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyDocuments()));
    }

    @PostMapping("/profile/avatar")
    public ResponseEntity<ApiResponse<MyProfileDto>> uploadAvatar(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Profile picture updated", profileImageService.uploadAvatar(file)));
    }

    @DeleteMapping("/profile/avatar")
    public ResponseEntity<ApiResponse<MyProfileDto>> removeAvatar() {
        return ResponseEntity.ok(ApiResponse.success("Profile picture removed", profileImageService.removeAvatar()));
    }

    @GetMapping("/privacy")
    public ResponseEntity<ApiResponse<EmployeePrivacyDto>> getPrivacySettings() {
        return ResponseEntity.ok(ApiResponse.success(
                profilePrivacyService.getPrivacySettings(accessService.requireAuthenticatedContext())));
    }

    @PutMapping("/privacy")
    public ResponseEntity<ApiResponse<EmployeePrivacyDto>> updatePrivacySettings(@RequestBody EmployeePrivacyDto request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Privacy settings saved",
                profilePrivacyService.updatePrivacySettings(accessService.requireAuthenticatedContext(), request)));
    }

    @GetMapping("/role-context/team")
    public ResponseEntity<ApiResponse<TeamRoleContextDto>> getTeamRoleContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getTeamContext()));
    }

    @GetMapping("/role-context/department")
    public ResponseEntity<ApiResponse<DepartmentRoleContextDto>> getDepartmentRoleContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getDepartmentContext()));
    }

    @GetMapping("/role-context/organization")
    public ResponseEntity<ApiResponse<OrganizationRoleContextDto>> getOrganizationRoleContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getOrganizationContext()));
    }

    @GetMapping("/role-context/hr")
    public ResponseEntity<ApiResponse<HrRoleContextDto>> getHrRoleContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getHrContext()));
    }
}
