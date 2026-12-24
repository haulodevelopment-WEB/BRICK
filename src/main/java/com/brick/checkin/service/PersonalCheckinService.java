package com.brick.checkin.service;

import com.brick.checkin.dto.PersonalCheckinDtos.*;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateMood;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.dto.CreateTaskRequestDto;
import com.brick.task.service.TaskService;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Optional solo daily check-in service for PERSONAL workspaces.
 * - Disabled by default (user_preferences.daily_checkin_enabled = false).
 * - One check-in per user per day with project_id = NULL.
 * - States DRAFT and SUBMITTED only; editable later; never late, never missed, no reviewer.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PersonalCheckinService {

    public static final String REMINDER_NOTIFICATION_TYPE = "DAILY_CHECKIN_REMINDER";

    private final DailyUpdateRepository dailyUpdateRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final InboxItemRepository inboxItemRepository;
    private final TaskService taskService;
    private final OrganizationAccessService accessService;
    private final UserTimezoneResolver timezoneResolver;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    private volatile Boolean isPostgresCached;
    private volatile Clock clock = Clock.systemUTC();

    public void setClock(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    @Transactional(readOnly = true)
    public PersonalCheckinTodayResponse getToday() {
        AccessContext ctx = requirePersonalContext();
        UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId()).orElse(null);
        boolean enabled = pref != null && Boolean.TRUE.equals(pref.getDailyCheckinEnabled());
        String reminderTime = pref != null && pref.getDailyCheckinReminderTime() != null
                ? pref.getDailyCheckinReminderTime() : "17:00";
        LocalDate today = resolveToday(ctx.user().getId(), ctx.organization().getId());

        DailyUpdate existing = enabled
                ? dailyUpdateRepository.findByOrganizationIdAndUserIdAndUpdateDate(
                        ctx.organization().getId(), ctx.user().getId(), today).orElse(null)
                : null;

        return PersonalCheckinTodayResponse.builder()
                .enabled(enabled)
                .reminderTime(reminderTime)
                .today(today)
                .entry(existing != null ? toDto(existing) : null)
                .build();
    }

    /**
     * Owner-only GET history of personal check-ins.
     * Intentionally does NOT gate on account_type so the owner retains read access
     * to their own personal check-in history even after converting PERSONAL -> ORGANIZATION.
     */
    @Transactional(readOnly = true)
    public List<PersonalCheckinEntryDto> getOwnerCheckinHistory() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return dailyUpdateRepository.findPersonalCheckinsByOrgAndUser(ctx.organization().getId(), ctx.user().getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public PersonalCheckinEntryDto saveDraft(SavePersonalCheckinRequest req) {
        return upsert(req, DailyUpdateStatus.DRAFT);
    }

    @Transactional
    public PersonalCheckinEntryDto submit(SavePersonalCheckinRequest req) {
        return upsert(req, DailyUpdateStatus.SUBMITTED);
    }

    private PersonalCheckinEntryDto upsert(SavePersonalCheckinRequest req, DailyUpdateStatus targetStatus) {
        AccessContext ctx = requirePersonalContext();
        UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId()).orElse(null);
        if (pref == null || !Boolean.TRUE.equals(pref.getDailyCheckinEnabled())) {
            throw new BadRequestException("Daily check-in is disabled. Enable it in Settings first.");
        }
        if (req == null) {
            throw new BadRequestException("Check-in payload is required");
        }
        LocalDate today = resolveToday(ctx.user().getId(), ctx.organization().getId());
        Instant now = Instant.now(this.clock);

        DailyUpdate update = dailyUpdateRepository
                .findByOrganizationIdAndUserIdAndUpdateDate(ctx.organization().getId(), ctx.user().getId(), today)
                .orElseGet(() -> DailyUpdate.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .project(null) // null project allowed strictly for PERSONAL check-ins
                        .user(ctx.user())
                        .updateDate(today)
                        .personalCheckin(true)
                        .status(DailyUpdateStatus.DRAFT)
                        .build());
        update.setPersonalCheckin(true);

        if (req.getWorkCompleted() != null) {
            String v = req.getWorkCompleted().trim();
            update.setWorkCompleted(v);
            update.setCompletedSummary(v);
        }
        if (req.getWorkPlanned() != null) {
            String v = req.getWorkPlanned().trim();
            update.setWorkPlanned(v);
            update.setTomorrowPlan(v);
        }
        if (req.getBlockers() != null) {
            String v = req.getBlockers().trim();
            update.setBlockers(v);
            update.setHasBlockers(!v.isEmpty());
        }
        if (req.getMoodTag() != null && !req.getMoodTag().isBlank()) {
            try {
                update.setMoodTag(DailyUpdateMood.valueOf(req.getMoodTag().trim().toUpperCase(Locale.ROOT)));
            } catch (Exception ex) {
                throw new FieldValidationException("moodTag", "Unsupported mood tag: " + req.getMoodTag());
            }
        }
        if (req.getTotalWorkMinutes() != null) {
            if (req.getTotalWorkMinutes() < 0 || req.getTotalWorkMinutes() > 1440) {
                throw new FieldValidationException("totalWorkMinutes", "Total work minutes must be between 0 and 1440");
            }
            update.setTotalWorkMinutes(req.getTotalWorkMinutes());
        }

        // PERSONAL check-ins only use DRAFT and SUBMITTED, never late, editable anytime
        if (targetStatus == DailyUpdateStatus.SUBMITTED || update.getStatus() == DailyUpdateStatus.SUBMITTED) {
            update.setStatus(DailyUpdateStatus.SUBMITTED);
            if (update.getSubmittedAt() == null) {
                update.setSubmittedAt(now);
            }
        } else {
            update.setStatus(DailyUpdateStatus.DRAFT);
        }
        update.setLate(false);
        update.setReviewer(null);

        DailyUpdate saved = dailyUpdateRepository.saveAndFlush(update);
        return toDto(saved);
    }

    @Transactional
    public PriorityTaskDto createBlockedTaskFromBlocker(CheckinBlockerToTaskRequest req) {
        AccessContext ctx = requirePersonalContext();
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new FieldValidationException("title", "Task title is required");
        }
        String reason = req.getBlockerReason() != null ? req.getBlockerReason().trim() : "";
        if (reason.isEmpty()) {
            throw new FieldValidationException("blockerReason", "A blocker reason is required");
        }
        return taskService.createTask(CreateTaskRequestDto.builder()
                .title(req.getTitle().trim())
                .description("Created from daily check-in blocker: " + reason)
                .projectId(req.getProjectId())
                .status("BLOCKED")
                .blockerReason(reason)
                .priority(req.getPriority() != null ? req.getPriority() : "HIGH")
                .column("NOW")
                .sourceType("CHECKIN_BLOCKER")
                .sourceId(null)
                .build());
    }

    /**
     * Fires once per day per PERSONAL user at or after daily_checkin_reminder_time in their timezone,
     * only if daily_checkin_enabled is true and no check-in exists yet for today.
     */
    @Transactional
    public int dispatchDueCheckinReminders() {
        int sent = 0;
        Instant nowInstant = Instant.now(this.clock);
        List<Organization> allOrgs = organizationRepository.findAll();

        for (Organization org : allOrgs) {
            if (!"PERSONAL".equalsIgnoreCase(org.getAccountType())) continue;
            List<OrganizationMembership> members = membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE);
            for (OrganizationMembership m : members) {
                if (m.getUser() == null) continue;
                User user = m.getUser();
                UserPreference pref = userPreferenceRepository.findByUserId(user.getId()).orElse(null);
                if (pref == null || !Boolean.TRUE.equals(pref.getDailyCheckinEnabled())) continue;

                ZoneId zone = timezoneResolver.resolveZoneId(user.getId(), org.getId());
                ZonedDateTime userNow = nowInstant.atZone(zone);
                LocalDate today = userNow.toLocalDate();
                LocalTime reminderAt = parseHhMmOrDefault(pref.getDailyCheckinReminderTime(), LocalTime.of(17, 0));
                if (userNow.toLocalTime().isBefore(reminderAt)) continue;

                // Skip if check-in already exists for today
                Optional<DailyUpdate> existing = dailyUpdateRepository
                        .findByOrganizationIdAndUserIdAndUpdateDate(org.getId(), user.getId(), today);
                if (existing.isPresent()) continue;

                // Once-per-day dedupe via deterministic eventId + DB unique partial index uq_inbox_items_checkin_dedupe
                UUID dedupeEventId = UUID.nameUUIDFromBytes(
                        ("checkin-rem:" + org.getId() + ":" + user.getId() + ":" + today).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                int inserted = insertReminderIgnoreConflict(org.getId(), user.getId(), dedupeEventId, today);
                if (inserted == 1) {
                    sent++;
                }
            }
        }
        return sent;
    }

    private int insertReminderIgnoreConflict(UUID orgId, UUID userId, UUID dedupeEventId, LocalDate today) {
        UUID rowId = UUID.randomUUID();
        String title = "Time for your daily check-in";
        String sub = today.toString();
        String desc = "Optional quick reflection: what did you finish today, what's next, and any blockers?";
        String url = "/pages/dashboard/dashboard.html?openCheckin=1";
        if (isPostgresDatabase()) {
            return jdbcTemplate.update("""
                    INSERT INTO inbox_items (
                        id, organization_id, user_id, event_id, notification_type, structured_category,
                        inbox_section, section, category, filter_type, item_type, priority,
                        entity_type, thread_id, title, subtitle, description, action_label, action_url,
                        is_read, is_archived, is_snoozed, is_muted, sort_order, created_at, updated_at
                    ) VALUES (?, ?, ?, ?, ?, 'SYSTEM', 'UPDATES', 'REGISTER_TODAY', 'UPDATES', 'ALL', 'REMINDER', 'NORMAL',
                              'DAILY_CHECKIN', ?, ?, ?, ?, 'Open Today', ?, FALSE, FALSE, FALSE, FALSE, 10, NOW(), NOW())
                    ON CONFLICT (organization_id, user_id, event_id, notification_type)
                    WHERE notification_type = 'DAILY_CHECKIN_REMINDER' AND event_id IS NOT NULL
                    DO NOTHING
                    """, rowId, orgId, userId, dedupeEventId, REMINDER_NOTIFICATION_TYPE, dedupeEventId, title, sub, desc, url);
        }
        return jdbcTemplate.update("""
                INSERT INTO inbox_items (
                    id, organization_id, user_id, event_id, notification_type, structured_category,
                    inbox_section, section, category, filter_type, item_type, priority,
                    entity_type, thread_id, title, subtitle, description, action_label, action_url,
                    is_read, is_archived, is_snoozed, is_muted, sort_order, created_at, updated_at
                )
                SELECT ?, ?, ?, ?, ?, 'SYSTEM', 'UPDATES', 'REGISTER_TODAY', 'UPDATES', 'ALL', 'REMINDER', 'NORMAL',
                       'DAILY_CHECKIN', ?, ?, ?, ?, 'Open Today', ?, FALSE, FALSE, FALSE, FALSE, 10, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                WHERE NOT EXISTS (
                    SELECT 1 FROM inbox_items
                    WHERE organization_id = ? AND user_id = ? AND event_id = ? AND notification_type = ?
                )
                """, rowId, orgId, userId, dedupeEventId, REMINDER_NOTIFICATION_TYPE, dedupeEventId, title, sub, desc, url,
                orgId, userId, dedupeEventId, REMINDER_NOTIFICATION_TYPE);
    }

    private boolean isPostgresDatabase() {
        Boolean cached = this.isPostgresCached;
        if (cached != null) return cached;
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            boolean pg = product != null && product.toLowerCase(Locale.ROOT).contains("postgres");
            this.isPostgresCached = pg;
            return pg;
        } catch (Exception ex) {
            return false;
        }
    }

    private AccessContext requirePersonalContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!"PERSONAL".equalsIgnoreCase(ctx.organization().getAccountType())) {
            throw new ForbiddenException("Personal daily check-ins are only available for personal workspaces.");
        }
        return ctx;
    }

    private LocalDate resolveToday(UUID userId, UUID orgId) {
        ZoneId zone = timezoneResolver.resolveZoneId(userId, orgId);
        return Instant.now(this.clock).atZone(zone).toLocalDate();
    }

    private LocalTime parseHhMmOrDefault(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return LocalTime.parse(raw.trim(), DateTimeFormatter.ofPattern("H:mm"));
        } catch (Exception ex) {
            return fallback;
        }
    }

    private PersonalCheckinEntryDto toDto(DailyUpdate d) {
        return PersonalCheckinEntryDto.builder()
                .id(d.getId())
                .updateDate(d.getUpdateDate())
                .status(d.getStatus() != null ? d.getStatus().name() : "DRAFT")
                .workCompleted(d.getWorkCompleted())
                .workPlanned(d.getWorkPlanned())
                .blockers(d.getBlockers())
                .moodTag(d.getMoodTag() != null ? d.getMoodTag().name() : null)
                .totalWorkMinutes(d.getTotalWorkMinutes())
                .late(false)
                .submittedAt(d.getSubmittedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }
}
