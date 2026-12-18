package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.service.ImageStorageService;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.profile.dto.MyProfileDto;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProfileImageService {

    private static final String AVATAR_SCOPE = "avatars";

    private final OrganizationAccessService accessService;
    private final UserProfileRepository userProfileRepository;
    private final EmployeeRepository employeeRepository;
    private final ImageStorageService imageStorageService;
    private final AuditLogService auditLogService;
    private final MyProfileService myProfileService;

    @Transactional
    public MyProfileDto uploadAvatar(MultipartFile file) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertAccountActiveForEditing(ctx);
        User user = ctx.user();

        Map<String, String> stored = imageStorageService.storeImage(file, AVATAR_SCOPE);
        String newUrl = stored.get("url");

        UserProfile profile = userProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> UserProfile.builder().user(user).build());
        String previousUrl = profile.getAvatarUrl();

        profile.setAvatarUrl(newUrl);
        userProfileRepository.save(profile);

        Employee employee = ctx.employee() != null
                ? ctx.employee()
                : accessService.ensureEmployeeForUser(ctx.organization(), user, ctx.role());
        if (employee != null) {
            employee.setAvatarUrl(newUrl);
            employeeRepository.save(employee);
        }

        if (previousUrl != null && !previousUrl.equals(newUrl)) {
            imageStorageService.deleteImageByUrl(previousUrl, AVATAR_SCOPE);
        }

        auditLogService.record(ctx.organization(), user, ctx.role(), "UPDATE_AVATAR",
                "PROFILE", user.getId(),
                Map.of("avatarUrl", previousUrl != null ? previousUrl : ""),
                Map.of("avatarUrl", newUrl),
                "Updated profile picture via My Profile");

        return myProfileService.getMyProfile();
    }

    @Transactional
    public MyProfileDto removeAvatar() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertAccountActiveForEditing(ctx);
        User user = ctx.user();

        UserProfile profile = userProfileRepository.findByUserId(user.getId()).orElse(null);
        String previousUrl = profile != null ? profile.getAvatarUrl() : null;

        if (profile != null) {
            profile.setAvatarUrl(null);
            userProfileRepository.save(profile);
        }

        Employee employee = ctx.employee();
        if (employee != null) {
            if (previousUrl == null) {
                previousUrl = employee.getAvatarUrl();
            }
            employee.setAvatarUrl(null);
            employeeRepository.save(employee);
        }

        if (previousUrl != null) {
            imageStorageService.deleteImageByUrl(previousUrl, AVATAR_SCOPE);
        }

        auditLogService.record(ctx.organization(), user, ctx.role(), "REMOVE_AVATAR",
                "PROFILE", user.getId(),
                Map.of("avatarUrl", previousUrl != null ? previousUrl : ""),
                Map.of("avatarUrl", ""),
                "Removed profile picture via My Profile");

        return myProfileService.getMyProfile();
    }

    private void assertAccountActiveForEditing(AccessContext ctx) {
        if (ctx.employee() != null && "DEACTIVATED".equalsIgnoreCase(ctx.employee().getStatus())) {
            throw new ForbiddenException("Deactivated employees cannot modify profile information");
        }
    }
}
