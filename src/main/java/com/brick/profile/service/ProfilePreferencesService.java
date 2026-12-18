package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.profile.dto.UserPreferencesDto;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfilePreferencesService {

    private static final Set<String> VALID_THEMES = Set.of("light", "dark", "system");
    private static final Set<String> VALID_DATE_FORMATS = Set.of("DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD");
    private static final Set<String> VALID_TIME_FORMATS = Set.of("12h", "24h");
    private static final Set<String> VALID_WEEK_STARTS = Set.of("Sunday", "Monday");
    private static final Set<String> VALID_CALENDAR_VIEWS = Set.of("day", "week", "month", "agenda");

    private final OrganizationAccessService accessService;
    private final UserPreferenceRepository userPreferenceRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public UserPreferencesDto getPreferences() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId())
                .orElseGet(() -> UserPreference.builder().user(ctx.user()).build());
        return toDto(pref);
    }

    @Transactional
    public UserPreferencesDto updatePreferences(UserPreferencesDto dto) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId())
                .orElseGet(() -> UserPreference.builder().user(ctx.user()).build());

        UserPreferencesDto before = toDto(pref);

        if (dto.getTheme() != null) {
            String theme = dto.getTheme().trim().toLowerCase();
            if (!VALID_THEMES.contains(theme)) {
                throw new BadRequestException("Theme must be light, dark, or system");
            }
            pref.setTheme(theme);
        }
        if (dto.getLanguage() != null && !dto.getLanguage().isBlank()) {
            pref.setLanguage(dto.getLanguage().trim());
        }
        if (dto.getTimezone() != null && !dto.getTimezone().isBlank()) {
            pref.setTimezone(dto.getTimezone().trim());
        }
        if (dto.getDateFormat() != null) {
            String df = dto.getDateFormat().trim();
            if (!VALID_DATE_FORMATS.contains(df)) {
                throw new BadRequestException("Unsupported date format");
            }
            pref.setDateFormat(df);
        }
        if (dto.getTimeFormat() != null) {
            String tf = dto.getTimeFormat().trim().toLowerCase();
            if (!VALID_TIME_FORMATS.contains(tf)) {
                throw new BadRequestException("Time format must be 12h or 24h");
            }
            pref.setTimeFormat(tf);
        }
        if (dto.getFirstDayOfWeek() != null) {
            String fd = dto.getFirstDayOfWeek().trim();
            if (!VALID_WEEK_STARTS.contains(fd)) {
                throw new BadRequestException("First day of week must be Sunday or Monday");
            }
            pref.setFirstDayOfWeek(fd);
        }
        if (dto.getCalendarView() != null) {
            String cv = dto.getCalendarView().trim().toLowerCase();
            if (!VALID_CALENDAR_VIEWS.contains(cv)) {
                throw new BadRequestException("Calendar view must be day, week, month, or agenda");
            }
            pref.setCalendarView(cv);
        }
        if (dto.getDefaultCalendar() != null && !dto.getDefaultCalendar().isBlank()) {
            pref.setDefaultCalendar(dto.getDefaultCalendar().trim());
        }
        if (dto.getDesktopNotifications() != null) {
            pref.setDesktopNotifications(dto.getDesktopNotifications());
        }

        pref = userPreferenceRepository.save(pref);
        UserPreferencesDto after = toDto(pref);

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "UPDATE_USER_PREFERENCES",
                "USER_PREFERENCES", ctx.user().getId(), before,
                Map.of("theme", after.getTheme(), "timezone", after.getTimezone(), "language", after.getLanguage()),
                "Updated interface & calendar preferences");
        return after;
    }

    private UserPreferencesDto toDto(UserPreference pref) {
        return UserPreferencesDto.builder()
                .theme(pref.getTheme())
                .language(pref.getLanguage())
                .timezone(pref.getTimezone())
                .dateFormat(pref.getDateFormat())
                .timeFormat(pref.getTimeFormat())
                .firstDayOfWeek(pref.getFirstDayOfWeek())
                .calendarView(pref.getCalendarView())
                .defaultCalendar(pref.getDefaultCalendar())
                .desktopNotifications(Boolean.TRUE.equals(pref.getDesktopNotifications()))
                .build();
    }
}
