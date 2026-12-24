package com.brick.settings.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.security.CustomUserDetails;
import com.brick.security.SecurityUtils;
import com.brick.settings.dto.PersonalWorkspaceSettingsDto;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PersonalWorkspaceSettingsService {

    private final OrganizationRepository organizationRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PersonalWorkspaceSettingsDto getPersonalWorkspaceSettings() {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        Organization org = requireOwnPersonalOrganization();
        WorkspaceSetting setting = workspaceSettingRepository.findByOrganizationId(org.getId()).orElse(null);
        UserPreference pref = userPreferenceRepository.findByUserId(cud.getId()).orElse(null);

        String name = (setting != null && setting.getWorkspaceName() != null && !setting.getWorkspaceName().isBlank())
                ? setting.getWorkspaceName()
                : org.getName();
        String timezone = (setting != null && setting.getTimezone() != null && !setting.getTimezone().isBlank())
                ? setting.getTimezone()
                : "Asia/Kolkata (GMT+5:30)";
        String start = (setting != null && setting.getWorkingHoursStart() != null && !setting.getWorkingHoursStart().isBlank())
                ? setting.getWorkingHoursStart()
                : "09:00";
        String end = (setting != null && setting.getWorkingHoursEnd() != null && !setting.getWorkingHoursEnd().isBlank())
                ? setting.getWorkingHoursEnd()
                : "18:00";

        return PersonalWorkspaceSettingsDto.builder()
                .workspaceName(name)
                .timezone(timezone)
                .workingHoursStart(start)
                .workingHoursEnd(end)
                .dailyCheckinEnabled(pref != null && Boolean.TRUE.equals(pref.getDailyCheckinEnabled()))
                .dailyCheckinReminderTime(pref != null && pref.getDailyCheckinReminderTime() != null ? pref.getDailyCheckinReminderTime() : "17:00")
                .reviewNudgeDays(pref != null && pref.getReviewNudgeDays() != null ? pref.getReviewNudgeDays() : 3)
                .desktopNotifications(pref == null || Boolean.TRUE.equals(pref.getDesktopNotifications()))
                .build();
    }

    @Transactional
    public PersonalWorkspaceSettingsDto updatePersonalWorkspaceSettings(PersonalWorkspaceSettingsDto request) {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        Organization org = requireOwnPersonalOrganization();

        if (request == null) {
            throw new BadRequestException("Settings payload is required");
        }

        WorkspaceSetting setting = workspaceSettingRepository.findByOrganizationId(org.getId())
                .orElseGet(() -> WorkspaceSetting.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .workspaceName(org.getName() != null && !org.getName().isBlank() ? org.getName() : "Workspace")
                        .workspaceType("Personal workspace")
                        .workspaceUrl("personal.brick.app")
                        .logoInitials(buildInitials(org.getName()))
                        .timezone("Asia/Kolkata (GMT+5:30)")
                        .language("English")
                        .weekStartsOn("Monday")
                        .workingHoursStart("09:00")
                        .workingHoursEnd("18:00")
                        .build());

        if (request.getWorkspaceName() != null) {
            String trimmedName = request.getWorkspaceName().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("Workspace name cannot be blank");
            }
            if (trimmedName.length() > 150) {
                throw new BadRequestException("Workspace name must not exceed 150 characters");
            }
            setting.setWorkspaceName(trimmedName);
            setting.setLogoInitials(buildInitials(trimmedName));
            org.setName(trimmedName);
            organizationRepository.save(org);
        }

        if (request.getTimezone() != null) {
            String trimmedTz = request.getTimezone().trim();
            if (trimmedTz.isEmpty()) {
                throw new BadRequestException("Timezone cannot be blank");
            }
            setting.setTimezone(trimmedTz);

            String ianaTz = extractIanaTimezone(trimmedTz);
            UserPreference pref = userPreferenceRepository.findByUserId(cud.getId()).orElse(null);
            if (pref != null) {
                pref.setTimezone(ianaTz);
                userPreferenceRepository.save(pref);
            } else {
                User user = userRepository.findById(cud.getId()).orElse(null);
                if (user != null) {
                    userPreferenceRepository.save(UserPreference.builder()
                            .id(UUID.randomUUID())
                            .user(user)
                            .timezone(ianaTz)
                            .build());
                }
            }
        }

        String effectiveStart = request.getWorkingHoursStart() != null
                ? request.getWorkingHoursStart().trim()
                : setting.getWorkingHoursStart();
        String effectiveEnd = request.getWorkingHoursEnd() != null
                ? request.getWorkingHoursEnd().trim()
                : setting.getWorkingHoursEnd();

        LocalTime startTime = LocalTime.parse(effectiveStart);
        LocalTime endTime = LocalTime.parse(effectiveEnd);
        if (!endTime.isAfter(startTime)) {
            throw new BadRequestException("Working hours end time must be after start time");
        }
        setting.setWorkingHoursStart(effectiveStart);
        setting.setWorkingHoursEnd(effectiveEnd);

        WorkspaceSetting saved = workspaceSettingRepository.save(setting);

        UserPreference pref = userPreferenceRepository.findByUserId(cud.getId()).orElse(null);
        boolean touchPref = request.getDailyCheckinEnabled() != null
                || request.getDailyCheckinReminderTime() != null
                || request.getReviewNudgeDays() != null
                || request.getDesktopNotifications() != null;
        if (touchPref) {
            if (pref == null) {
                User user = userRepository.findById(cud.getId()).orElse(null);
                if (user != null) {
                    pref = UserPreference.builder()
                            .id(UUID.randomUUID())
                            .user(user)
                            .timezone(extractIanaTimezone(saved.getTimezone()))
                            .build();
                }
            }
            if (pref != null) {
                if (request.getDailyCheckinEnabled() != null) {
                    pref.setDailyCheckinEnabled(request.getDailyCheckinEnabled());
                }
                if (request.getDailyCheckinReminderTime() != null) {
                    pref.setDailyCheckinReminderTime(request.getDailyCheckinReminderTime().trim());
                }
                if (request.getReviewNudgeDays() != null) {
                    pref.setReviewNudgeDays(request.getReviewNudgeDays());
                }
                if (request.getDesktopNotifications() != null) {
                    pref.setDesktopNotifications(request.getDesktopNotifications());
                }
                pref = userPreferenceRepository.save(pref);
            }
        }

        return PersonalWorkspaceSettingsDto.builder()
                .workspaceName(saved.getWorkspaceName())
                .timezone(saved.getTimezone())
                .workingHoursStart(saved.getWorkingHoursStart())
                .workingHoursEnd(saved.getWorkingHoursEnd())
                .dailyCheckinEnabled(pref != null && Boolean.TRUE.equals(pref.getDailyCheckinEnabled()))
                .dailyCheckinReminderTime(pref != null && pref.getDailyCheckinReminderTime() != null ? pref.getDailyCheckinReminderTime() : "17:00")
                .reviewNudgeDays(pref != null && pref.getReviewNudgeDays() != null ? pref.getReviewNudgeDays() : 3)
                .desktopNotifications(pref == null || Boolean.TRUE.equals(pref.getDesktopNotifications()))
                .build();
    }

    private Organization requireOwnPersonalOrganization() {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        UUID orgId = cud.getActiveOrganizationId();
        if (orgId == null) {
            throw new UnauthorizedException("No active workspace found");
        }
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new UnauthorizedException("Active workspace not found"));
        if (!"PERSONAL".equalsIgnoreCase(org.getAccountType())) {
            throw new ForbiddenException("This endpoint is only available for personal workspaces.");
        }
        return org;
    }

    private String extractIanaTimezone(String tz) {
        int parenIdx = tz.indexOf('(');
        String candidate = (parenIdx > 0 ? tz.substring(0, parenIdx) : tz).trim();
        return candidate.length() > 80 ? candidate.substring(0, 80) : candidate;
    }

    private String buildInitials(String name) {
        if (name == null || name.isBlank()) {
            return "WS";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }
}
