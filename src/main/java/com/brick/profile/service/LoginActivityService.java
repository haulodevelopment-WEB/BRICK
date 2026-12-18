package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.organization.entity.Organization;
import com.brick.profile.dto.LoginActivityDto.*;
import com.brick.profile.entity.UserLoginEvent;
import com.brick.profile.entity.UserSession;
import com.brick.profile.repository.UserLoginEventRepository;
import com.brick.profile.repository.UserLoginEventRepository.LoginTimestampProjection;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class LoginActivityService {

    private static final int DEFAULT_RETENTION_DAYS = 365;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT_DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private final UserLoginEventRepository loginEventRepository;
    private final UserProfileRepository userProfileRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessService accessService;
    private final LoginEventRecorder loginEventRecorder;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public MonthlyLoginActivityResponse getMyMonthlyActivity(String monthStr) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return computeMonthlyActivity(ctx.organization(), ctx.user(), monthStr);
    }

    @Transactional(readOnly = true)
    public DailyLoginActivityResponse getMyDailyActivity(LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return computeDailyActivity(ctx.organization(), ctx.user(), date);
    }

    @Transactional(readOnly = true)
    public LifetimeLoginSummaryResponse getMyLifetimeSummary() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return computeLifetimeSummary(ctx.organization(), ctx.user());
    }

    @Transactional(readOnly = true)
    public RecentLoginPageResponse getMyRecentLogins(int page, int size) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return computeRecentLogins(ctx.organization(), ctx.user(), page, size);
    }

    @Transactional
    public MonthlyLoginActivityResponse getEmployeeMonthlyActivityForAdmin(UUID targetUserId, String monthStr) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee user account not found"));
        accessService.requireCanViewEmployeeLoginActivity(ctx, targetUser);

        MonthlyLoginActivityResponse response = computeMonthlyActivity(ctx.organization(), targetUser, monthStr);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "ADMIN_LOGIN_ACTIVITY_VIEWED", "USER_SECURITY", targetUser.getId(),
                null, Map.of("targetUserId", targetUser.getId().toString(), "month", response.getMonth()),
                "Authorized administrator inspected employee monthly login activity");
        return response;
    }

    @Transactional
    public DailyLoginActivityResponse getEmployeeDailyActivityForAdmin(UUID targetUserId, LocalDate date) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee user account not found"));
        accessService.requireCanViewEmployeeLoginActivity(ctx, targetUser);

        DailyLoginActivityResponse response = computeDailyActivity(ctx.organization(), targetUser, date);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "ADMIN_LOGIN_DAY_INSPECTED", "USER_SECURITY", targetUser.getId(),
                null, Map.of("targetUserId", targetUser.getId().toString(), "date", response.getDate()),
                "Authorized administrator inspected employee daily login events");
        return response;
    }

    private MonthlyLoginActivityResponse computeMonthlyActivity(Organization org, User user, String monthStr) {
        ZoneId userZone = loginEventRecorder.resolveUserZone(user.getId(), org.getId());
        LocalDate todayLocal = LocalDate.now(userZone);
        YearMonth currentYm = YearMonth.from(todayLocal);
        YearMonth selectedYm = parseOrDefaultMonth(monthStr, currentYm);

        if (selectedYm.isAfter(currentYm)) {
            throw new BadRequestException("Future months are not allowed for login activity");
        }

        int retentionDays = resolveRetentionDays(org.getId());
        LocalDate retentionCutoffDate = todayLocal.minusDays(retentionDays);
        Instant trackingStartedAt = resolveTrackingStart(org.getId(), user);
        LocalDate trackingStartedLocal = trackingStartedAt.atZone(userZone).toLocalDate();

        YearMonth retentionYm = YearMonth.from(retentionCutoffDate);
        YearMonth trackingYm = YearMonth.from(trackingStartedLocal);
        YearMonth earliestAvailableYm = trackingYm.isAfter(retentionYm) ? trackingYm : retentionYm;

        LocalDate monthStart = selectedYm.atDay(1);
        LocalDate monthEnd = selectedYm.atEndOfMonth();

        String historyStatus = "AVAILABLE";
        boolean historyAvailable = true;
        String statusMessage = null;

        if (monthEnd.isBefore(retentionCutoffDate)) {
            historyAvailable = false;
            historyStatus = "RETENTION_EXPIRED";
            statusMessage = "Login records earlier than " + retentionDays + " days are outside the organization's retention window.";
        } else if (monthEnd.isBefore(trackingStartedLocal)) {
            historyAvailable = false;
            historyStatus = "BEFORE_TRACKING";
            statusMessage = "Login tracking started on " + SHORT_DATE_FMT.format(trackingStartedLocal) + ". No activity was recorded before that date.";
        }

        Map<LocalDate, Integer> countsByDay = new HashMap<>();
        Instant firstLoginAt = null;
        Instant lastLoginAt = null;
        ZoneId firstLoginZone = userZone;
        ZoneId lastLoginZone = userZone;

        if (historyAvailable) {
            Instant startUtc = monthStart.minusDays(1).atStartOfDay(userZone).toInstant();
            Instant endUtc = monthEnd.plusDays(2).atStartOfDay(userZone).toInstant();
            List<LoginTimestampProjection> events = loginEventRepository.findProjectionBetween(
                    org.getId(), user.getId(), startUtc, endUtc);

            for (LoginTimestampProjection ev : events) {
                ZoneId evZone = resolveEventZone(ev.getTimezoneAtLogin(), userZone);
                LocalDate localDate = ev.getLoginAt().atZone(evZone).toLocalDate();
                if (localDate.isBefore(monthStart) || localDate.isAfter(monthEnd) || localDate.isAfter(todayLocal)) {
                    continue;
                }
                if (localDate.isBefore(retentionCutoffDate)) {
                    continue;
                }
                countsByDay.merge(localDate, 1, Integer::sum);
                if (firstLoginAt == null || ev.getLoginAt().isBefore(firstLoginAt)) {
                    firstLoginAt = ev.getLoginAt();
                    firstLoginZone = evZone;
                }
                if (lastLoginAt == null || ev.getLoginAt().isAfter(lastLoginAt)) {
                    lastLoginAt = ev.getLoginAt();
                    lastLoginZone = evZone;
                }
            }
        }

        List<DayCellDto> days = new ArrayList<>(selectedYm.lengthOfMonth());
        int activeDays = 0;
        int totalLogins = 0;
        int inactiveDays = 0;
        int longestMonthStreak = 0;
        int currentRun = 0;

        for (int d = 1; d <= selectedYm.lengthOfMonth(); d++) {
            LocalDate date = selectedYm.atDay(d);
            boolean isFuture = date.isAfter(todayLocal);
            boolean isRetentionExpired = date.isBefore(retentionCutoffDate);
            boolean isBeforeTracking = !isRetentionExpired && date.isBefore(trackingStartedLocal);

            int count = (!isFuture && historyAvailable) ? countsByDay.getOrDefault(date, 0) : 0;
            int intensity = computeIntensity(count);

            if (!isFuture && historyAvailable) {
                if (count > 0) {
                    activeDays++;
                    totalLogins += count;
                    currentRun++;
                    if (currentRun > longestMonthStreak) {
                        longestMonthStreak = currentRun;
                    }
                } else {
                    currentRun = 0;
                    if (!isBeforeTracking && !isRetentionExpired) {
                        inactiveDays++;
                    }
                }
            }

            days.add(DayCellDto.builder()
                    .date(date.toString())
                    .dayOfMonth(d)
                    .dayOfWeek(date.getDayOfWeek().getValue())
                    .loginCount(count)
                    .intensity(intensity)
                    .future(isFuture)
                    .beforeTracking(isBeforeTracking)
                    .retentionExpired(isRetentionExpired)
                    .build());
        }

        if (historyAvailable && totalLogins == 0) {
            historyStatus = "NO_LOGINS";
            statusMessage = "No successful logins recorded in " + selectedYm.getMonth().name().charAt(0)
                    + selectedYm.getMonth().name().substring(1).toLowerCase(Locale.ENGLISH) + " " + selectedYm.getYear() + ".";
        }

        int currentStreak = computeCurrentStreak(org.getId(), user.getId(), userZone, todayLocal, retentionCutoffDate);
        double avgPerActive = activeDays > 0 ? Math.round(((double) totalLogins / activeDays) * 100.0) / 100.0 : 0.0;

        MonthlySummaryDto summary = MonthlySummaryDto.builder()
                .activeDays(activeDays)
                .totalLogins(totalLogins)
                .currentStreak(currentStreak)
                .longestStreak(longestMonthStreak)
                .inactiveDays(inactiveDays)
                .averageLoginsPerActiveDay(avgPerActive)
                .firstLoginAt(firstLoginAt)
                .lastLoginAt(lastLoginAt)
                .firstLoginFormatted(firstLoginAt != null ? TIME_FMT.format(firstLoginAt.atZone(firstLoginZone)) : null)
                .lastLoginFormatted(lastLoginAt != null ? TIME_FMT.format(lastLoginAt.atZone(lastLoginZone)) : null)
                .build();

        return MonthlyLoginActivityResponse.builder()
                .month(selectedYm.toString())
                .currentMonth(currentYm.toString())
                .earliestAvailableMonth(earliestAvailableYm.toString())
                .timezone(userZone.getId())
                .trackingStartedAt(trackingStartedAt)
                .retentionDays(retentionDays)
                .historyAvailable(historyAvailable)
                .historyStatus(historyStatus)
                .statusMessage(statusMessage)
                .summary(summary)
                .days(days)
                .build();
    }

    private DailyLoginActivityResponse computeDailyActivity(Organization org, User user, LocalDate date) {
        if (date == null) {
            throw new BadRequestException("Date is required");
        }
        ZoneId userZone = loginEventRecorder.resolveUserZone(user.getId(), org.getId());
        LocalDate todayLocal = LocalDate.now(userZone);
        int retentionDays = resolveRetentionDays(org.getId());
        LocalDate retentionCutoffDate = todayLocal.minusDays(retentionDays);
        Instant trackingStartedAt = resolveTrackingStart(org.getId(), user);
        LocalDate trackingStartedLocal = trackingStartedAt.atZone(userZone).toLocalDate();

        if (date.isAfter(todayLocal)) {
            return DailyLoginActivityResponse.builder()
                    .date(date.toString())
                    .formattedDate(DAY_FMT.format(date))
                    .timezone(userZone.getId())
                    .future(true)
                    .historyAvailable(false)
                    .historyStatus("FUTURE_DATE")
                    .totalLogins(0)
                    .message("Future date — no login activity can exist yet.")
                    .sessions(List.of())
                    .build();
        }

        if (date.isBefore(retentionCutoffDate)) {
            return DailyLoginActivityResponse.builder()
                    .date(date.toString())
                    .formattedDate(DAY_FMT.format(date))
                    .timezone(userZone.getId())
                    .future(false)
                    .historyAvailable(false)
                    .historyStatus("RETENTION_EXPIRED")
                    .totalLogins(0)
                    .message("Login records earlier than " + retentionDays + " days are outside retention.")
                    .sessions(List.of())
                    .build();
        }

        if (date.isBefore(trackingStartedLocal)) {
            return DailyLoginActivityResponse.builder()
                    .date(date.toString())
                    .formattedDate(DAY_FMT.format(date))
                    .timezone(userZone.getId())
                    .future(false)
                    .historyAvailable(false)
                    .historyStatus("BEFORE_TRACKING")
                    .totalLogins(0)
                    .message("Login tracking started on " + SHORT_DATE_FMT.format(trackingStartedLocal) + ".")
                    .sessions(List.of())
                    .build();
        }

        Instant startUtc = date.minusDays(1).atStartOfDay(userZone).toInstant();
        Instant endUtc = date.plusDays(2).atStartOfDay(userZone).toInstant();
        List<UserLoginEvent> candidates = loginEventRepository.findEventsWithSessionBetween(
                org.getId(), user.getId(), startUtc, endUtc);

        List<DayLoginEventItem> matching = new ArrayList<>();
        Instant firstAt = null;
        Instant lastAt = null;
        ZoneId firstZone = userZone;
        ZoneId lastZone = userZone;

        for (UserLoginEvent ev : candidates) {
            ZoneId evZone = resolveEventZone(ev.getTimezoneAtLogin(), userZone);
            LocalDate localDate = ev.getLoginAt().atZone(evZone).toLocalDate();
            if (!localDate.equals(date)) {
                continue;
            }
            if (firstAt == null || ev.getLoginAt().isBefore(firstAt)) {
                firstAt = ev.getLoginAt();
                firstZone = evZone;
            }
            if (lastAt == null || ev.getLoginAt().isAfter(lastAt)) {
                lastAt = ev.getLoginAt();
                lastZone = evZone;
            }
            UserSession sess = ev.getSession();
            boolean sessionActive = sess != null
                    && !Boolean.TRUE.equals(sess.getIsRevoked())
                    && (sess.getExpiresAt() == null || sess.getExpiresAt().isAfter(Instant.now()));

            matching.add(DayLoginEventItem.builder()
                    .id(ev.getId())
                    .sessionId(sess != null ? sess.getId() : null)
                    .loginAt(ev.getLoginAt())
                    .timeFormatted(TIME_FMT.format(ev.getLoginAt().atZone(evZone)))
                    .authenticationMethod(ev.getAuthenticationMethod())
                    .deviceType(ev.getDeviceType())
                    .browser(ev.getBrowser())
                    .operatingSystem(ev.getOperatingSystem())
                    .locationEstimate(ev.getLocationEstimate())
                    .ipAddress(ev.getIpAddress())
                    .status("Successful")
                    .sessionActive(sessionActive)
                    .build());
        }

        String msg = matching.isEmpty() ? "No successful login recorded on this date." : null;
        return DailyLoginActivityResponse.builder()
                .date(date.toString())
                .formattedDate(DAY_FMT.format(date))
                .timezone(userZone.getId())
                .future(false)
                .historyAvailable(true)
                .historyStatus(matching.isEmpty() ? "NO_LOGINS" : "AVAILABLE")
                .totalLogins(matching.size())
                .firstLoginAt(firstAt)
                .lastLoginAt(lastAt)
                .firstLoginFormatted(firstAt != null ? TIME_FMT.format(firstAt.atZone(firstZone)) : null)
                .lastLoginFormatted(lastAt != null ? TIME_FMT.format(lastAt.atZone(lastZone)) : null)
                .message(msg)
                .sessions(matching)
                .build();
    }

    private LifetimeLoginSummaryResponse computeLifetimeSummary(Organization org, User user) {
        ZoneId userZone = loginEventRecorder.resolveUserZone(user.getId(), org.getId());
        int retentionDays = resolveRetentionDays(org.getId());
        LocalDate todayLocal = LocalDate.now(userZone);
        LocalDate retentionCutoffDate = todayLocal.minusDays(retentionDays);
        Instant cutoffUtc = retentionCutoffDate.atStartOfDay(userZone).toInstant();
        Instant trackingStartedAt = resolveTrackingStart(org.getId(), user);

        List<LoginTimestampProjection> events = loginEventRepository.findProjectionSince(
                org.getId(), user.getId(), cutoffUtc);

        TreeSet<LocalDate> activeDates = new TreeSet<>();
        Map<YearMonth, Integer> loginsByMonth = new HashMap<>();
        Instant firstInWindow = null;
        Instant mostRecent = null;

        for (LoginTimestampProjection ev : events) {
            ZoneId evZone = resolveEventZone(ev.getTimezoneAtLogin(), userZone);
            LocalDate localDate = ev.getLoginAt().atZone(evZone).toLocalDate();
            if (localDate.isAfter(todayLocal) || localDate.isBefore(retentionCutoffDate)) {
                continue;
            }
            activeDates.add(localDate);
            loginsByMonth.merge(YearMonth.from(localDate), 1, Integer::sum);
            if (firstInWindow == null || ev.getLoginAt().isBefore(firstInWindow)) {
                firstInWindow = ev.getLoginAt();
            }
            if (mostRecent == null || ev.getLoginAt().isAfter(mostRecent)) {
                mostRecent = ev.getLoginAt();
            }
        }

        int longestStreak = 0;
        int run = 0;
        LocalDate prev = null;
        for (LocalDate d : activeDates) {
            if (prev != null && prev.plusDays(1).equals(d)) {
                run++;
            } else {
                run = 1;
            }
            if (run > longestStreak) longestStreak = run;
            prev = d;
        }

        String mostActiveMonth = null;
        int mostActiveCount = 0;
        for (Map.Entry<YearMonth, Integer> e : loginsByMonth.entrySet()) {
            if (e.getValue() > mostActiveCount || (e.getValue() == mostActiveCount && mostActiveMonth != null && e.getKey().toString().compareTo(mostActiveMonth) > 0)) {
                mostActiveCount = e.getValue();
                mostActiveMonth = e.getKey().toString();
            }
        }

        LocalDate trackingLocal = trackingStartedAt.atZone(userZone).toLocalDate();
        boolean limitedToRetention = trackingLocal.isBefore(retentionCutoffDate);
        String retentionNote = limitedToRetention
                ? "Statistics reflect the retained " + retentionDays + "-day history window."
                : "Statistics include all login records since tracking began.";

        return LifetimeLoginSummaryResponse.builder()
                .totalSuccessfulLogins(events.size())
                .totalActiveDays(activeDates.size())
                .longestConsecutiveStreak(longestStreak)
                .mostActiveMonth(mostActiveMonth)
                .mostActiveMonthLogins(mostActiveCount)
                .firstRecordedLoginAt(firstInWindow)
                .mostRecentLoginAt(mostRecent)
                .trackingStartedAt(trackingStartedAt)
                .retentionDays(retentionDays)
                .limitedToRetentionWindow(limitedToRetention)
                .retentionNote(retentionNote)
                .timezone(userZone.getId())
                .build();
    }

    private RecentLoginPageResponse computeRecentLogins(Organization org, User user, int page, int size) {
        ZoneId userZone = loginEventRecorder.resolveUserZone(user.getId(), org.getId());
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 5), 50);

        Page<UserLoginEvent> p = loginEventRepository.findByOrganizationIdAndUserIdOrderByLoginAtDesc(
                org.getId(), user.getId(), PageRequest.of(safePage, safeSize));

        List<RecentLoginItem> items = p.getContent().stream().map(ev -> {
            ZoneId evZone = resolveEventZone(ev.getTimezoneAtLogin(), userZone);
            ZonedDateTime zdt = ev.getLoginAt().atZone(evZone);
            String os = ev.getOperatingSystem() != null ? ev.getOperatingSystem() : "Unknown OS";
            String br = ev.getBrowser() != null ? ev.getBrowser() : "Browser";
            return RecentLoginItem.builder()
                    .id(ev.getId())
                    .dateFormatted(SHORT_DATE_FMT.format(zdt))
                    .timeFormatted(TIME_FMT.format(zdt))
                    .loginAt(ev.getLoginAt())
                    .deviceSummary(os + " / " + br)
                    .deviceType(ev.getDeviceType())
                    .browser(br)
                    .operatingSystem(os)
                    .authenticationMethod(ev.getAuthenticationMethod())
                    .status("Success")
                    .locationEstimate(ev.getLocationEstimate())
                    .build();
        }).toList();

        return RecentLoginPageResponse.builder()
                .page(p.getNumber())
                .size(p.getSize())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .timezone(userZone.getId())
                .items(items)
                .build();
    }

    private int computeCurrentStreak(UUID orgId, UUID userId, ZoneId userZone, LocalDate todayLocal, LocalDate retentionCutoffDate) {
        Instant startUtc = retentionCutoffDate.minusDays(1).atStartOfDay(userZone).toInstant();
        Instant endUtc = todayLocal.plusDays(2).atStartOfDay(userZone).toInstant();
        List<LoginTimestampProjection> events = loginEventRepository.findProjectionBetween(orgId, userId, startUtc, endUtc);
        if (events.isEmpty()) return 0;

        Set<LocalDate> activeDates = new HashSet<>();
        for (LoginTimestampProjection ev : events) {
            ZoneId evZone = resolveEventZone(ev.getTimezoneAtLogin(), userZone);
            LocalDate d = ev.getLoginAt().atZone(evZone).toLocalDate();
            if (!d.isAfter(todayLocal) && !d.isBefore(retentionCutoffDate)) {
                activeDates.add(d);
            }
        }
        int streak = 0;
        LocalDate cursor = todayLocal;
        while (activeDates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private Instant resolveTrackingStart(UUID orgId, User user) {
        Instant fromProfile = userProfileRepository.findByUserId(user.getId())
                .map(UserProfile::getLoginTrackingStartedAt)
                .orElse(null);
        Instant earliestEvent = loginEventRepository.findFirstByOrganizationIdAndUserIdOrderByLoginAtAsc(orgId, user.getId())
                .map(UserLoginEvent::getLoginAt)
                .orElse(null);
        Instant fallback = user.getCreatedAt() != null ? user.getCreatedAt() : Instant.now();

        Instant candidate = fromProfile != null ? fromProfile : fallback;
        if (earliestEvent != null && earliestEvent.isBefore(candidate)) {
            candidate = earliestEvent;
        }
        return candidate;
    }

    private int resolveRetentionDays(UUID orgId) {
        return workspaceSettingRepository.findByOrganizationId(orgId)
                .map(WorkspaceSetting::getLoginRetentionDays)
                .filter(d -> d != null && d > 0)
                .orElse(DEFAULT_RETENTION_DAYS);
    }

    private static YearMonth parseOrDefaultMonth(String monthStr, YearMonth fallback) {
        if (monthStr == null || monthStr.isBlank()) {
            return fallback;
        }
        try {
            return YearMonth.parse(monthStr.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("Invalid month format. Expected YYYY-MM");
        }
    }

    private static ZoneId resolveEventZone(String tz, ZoneId fallback) {
        ZoneId parsed = LoginEventRecorder.tryParseZone(tz);
        return parsed != null ? parsed : fallback;
    }

    public static int computeIntensity(int count) {
        if (count <= 0) return 0;
        if (count == 1) return 1;
        if (count == 2) return 2;
        if (count <= 4) return 3;
        return 4;
    }
}
