package com.brick.inbox.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.inbox.dto.*;
import com.brick.inbox.entity.*;
import com.brick.inbox.repository.*;
import com.brick.organization.entity.MembershipRole;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class InboxControlService {

    private final OrganizationAccessService accessService;
    private final InboxService inboxService;
    private final InboxItemRepository inboxItemRepository;
    private final InboxMuteRepository inboxMuteRepository;
    private final InboxFollowRepository inboxFollowRepository;
    private final InboxPreferenceRepository inboxPreferenceRepository;
    private final WorkspaceSettingRepository workspaceSettingRepository;
    private final PersonalConversationMemberRepository personalMemberRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final EmployeeRepository employeeRepository;
    private final InboxDtoMapper mapper;
    private final InboxSseService sseService;

    @Transactional
    public InboxItemDto snoozeNotification(UUID id, InboxSnoozeRequestDto request) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = inboxService.requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());

        Instant now = Instant.now();
        Instant until;
        if (request == null || (request.getPreset() == null && request.getSnoozedUntil() == null)) {
            if (mapper.isEffectivelySnoozed(item, now)) {
                return unsnoozeNotification(id);
            }
            until = now.plus(24, ChronoUnit.HOURS);
        } else if (request.getSnoozedUntil() != null) {
            until = request.getSnoozedUntil();
        } else {
            until = computeSnoozePreset(request.getPreset(), ctx, now);
        }

        if (!until.isAfter(now)) {
            throw new BadRequestException("Snooze expiration timestamp must be in the future.");
        }

        // Preserve isRead, isArchived, and InboxAction.dueAt strictly unchanged
        item.setSnoozed(true);
        item.setSnoozedUntil(until);
        inboxItemRepository.save(item);

        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("itemId", item.getId().toString(), "action", "snooze"));
        return inboxService.getNotificationDetail(item.getId());
    }

    @Transactional
    public InboxItemDto unsnoozeNotification(UUID id) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = inboxService.requireUserOwnedItem(id, ctx.organization().getId(), ctx.user().getId());
        item.setSnoozed(false);
        item.setSnoozedUntil(null);
        inboxItemRepository.save(item);

        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("itemId", item.getId().toString(), "action", "unsnooze"));
        return inboxService.getNotificationDetail(item.getId());
    }

    @Transactional
    public InboxMuteDto muteThread(UUID threadId, InboxMuteRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (threadId == null) {
            throw new BadRequestException("Thread ID is required");
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        InboxMute mute = inboxMuteRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId)
                .orElseGet(() -> InboxMute.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .threadId(threadId)
                        .build());

        if (req != null) {
            if (req.getThreadTitle() != null && !req.getThreadTitle().isBlank()) {
                mute.setThreadTitle(req.getThreadTitle().trim());
            }
            if (req.getEntityType() != null) {
                mute.setEntityType(req.getEntityType().trim().toUpperCase(Locale.ROOT));
            }
            if (req.getEntityId() != null) {
                mute.setEntityId(req.getEntityId());
            }
            mute.setMutedUntil(req.getMutedUntil());
        }
        mute = inboxMuteRepository.save(mute);
        final Instant mutedUntil = mute.getMutedUntil();

        List<InboxItem> threadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId);
        for (InboxItem item : threadItems) {
            item.setMuted(true);
        }
        if (!threadItems.isEmpty()) {
            inboxItemRepository.saveAll(threadItems);
        }
        personalMemberRepository.findActiveMembership(orgId, threadId, userId).ifPresent(m -> {
            m.setMuted(true);
            m.setMutedUntil(mutedUntil);
            personalMemberRepository.save(m);
        });
        sseService.notifyUser(orgId, userId, "inbox-updated",
                Map.of("threadId", threadId.toString(), "action", "mute"));
        return mapper.mapMute(mute);
    }

    @Transactional
    public void unmuteThread(UUID threadId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        inboxMuteRepository.deleteByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId);
        List<InboxItem> threadItems = inboxItemRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId);
        for (InboxItem item : threadItems) {
            item.setMuted(false);
        }
        if (!threadItems.isEmpty()) {
            inboxItemRepository.saveAll(threadItems);
        }
        personalMemberRepository.findActiveMembership(orgId, threadId, userId).ifPresent(m -> {
            m.setMuted(false);
            m.setMutedUntil(null);
            personalMemberRepository.save(m);
        });
        sseService.notifyUser(orgId, userId, "inbox-updated",
                Map.of("threadId", threadId.toString(), "action", "unmute"));
    }

    @Transactional
    public InboxItemDto toggleItemMute(UUID itemId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = inboxService.requireUserOwnedItem(itemId, ctx.organization().getId(), ctx.user().getId());
        UUID threadId = item.getThreadId() != null ? item.getThreadId() : item.getId();
        Instant now = Instant.now();
        boolean currentlyMuted = item.isMuted() || inboxMuteRepository
                .findByOrganizationIdAndUserIdAndThreadId(ctx.organization().getId(), ctx.user().getId(), threadId)
                .filter(m -> m.getMutedUntil() == null || m.getMutedUntil().isAfter(now))
                .isPresent();

        if (currentlyMuted) {
            unmuteThread(threadId);
            item.setMuted(false);
        } else {
            muteThread(threadId, InboxMuteRequestDto.builder()
                    .threadTitle(item.getTitle())
                    .entityType(item.getEntityType())
                    .entityId(item.getEntityId())
                    .build());
            item.setMuted(true);
        }
        inboxItemRepository.save(item);
        return inboxService.getNotificationDetail(item.getId());
    }

    @Transactional(readOnly = true)
    public List<InboxFollowDto> listFollows() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        return inboxFollowRepository
                .findByOrganizationIdAndUserIdOrderByCreatedAtDesc(ctx.organization().getId(), ctx.user().getId())
                .stream()
                .map(mapper::mapFollow)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isFollowing(String entityType, UUID entityId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (entityType == null || entityId == null) return false;
        return inboxFollowRepository.findByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
                ctx.organization().getId(), ctx.user().getId(),
                entityType.trim().toUpperCase(Locale.ROOT), entityId).isPresent();
    }

    @Transactional
    public InboxFollowDto followEntity(InboxFollowRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req == null || req.getEntityType() == null || req.getEntityType().isBlank() || req.getEntityId() == null) {
            throw new BadRequestException("entityType and entityId are required");
        }
        String type = req.getEntityType().trim().toUpperCase(Locale.ROOT);
        validateFollowTarget(ctx, type, req.getEntityId());
        InboxFollow follow = inboxFollowRepository
                .findByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
                        ctx.organization().getId(), ctx.user().getId(), type, req.getEntityId())
                .orElseGet(() -> InboxFollow.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .entityType(type)
                        .entityId(req.getEntityId())
                        .build());

        if (req.getEntityTitle() != null && !req.getEntityTitle().isBlank()) {
            follow.setEntityTitle(req.getEntityTitle().trim());
        }
        follow = inboxFollowRepository.save(follow);
        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("action", "follow", "entityId", req.getEntityId().toString()));
        return mapper.mapFollow(follow);
    }

    @Transactional
    public void unfollowEntity(String entityType, UUID entityId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (entityType == null || entityType.isBlank() || entityId == null) {
            throw new BadRequestException("entityType and entityId are required");
        }
        inboxFollowRepository.deleteByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
                ctx.organization().getId(), ctx.user().getId(),
                entityType.trim().toUpperCase(Locale.ROOT), entityId);
        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("action", "unfollow", "entityId", entityId.toString()));
    }

    @Transactional(readOnly = true)
    public NotificationPreferencesDto getNotificationPreferences() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        InboxPreference pref = inboxPreferenceRepository.findByUserIdAndOrganizationId(userId, orgId)
                .orElseGet(() -> InboxPreference.builder()
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .build());
        List<InboxMute> mutes = inboxMuteRepository.findByOrganizationIdAndUserIdOrderByCreatedAtDesc(orgId, userId);
        NotificationPreferencesDto res = mapper.mapPreferences(pref, mutes);
        enrichOrgDeadlineSettings(res, ctx);
        return res;
    }

    @Transactional
    public NotificationPreferencesDto updateNotificationPreferences(NotificationPreferencesDto dto) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (dto == null) {
            throw new BadRequestException("Notification preferences payload is required");
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        InboxPreference pref = inboxPreferenceRepository.findByUserIdAndOrganizationId(userId, orgId)
                .orElseGet(() -> InboxPreference.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .build());

        if (dto.getNotifyMentions() != null) pref.setNotifyMentions(dto.getNotifyMentions());
        if (dto.getNotifyAssignments() != null) pref.setNotifyAssignments(dto.getNotifyAssignments());
        if (dto.getNotifyDecisions() != null) pref.setNotifyDecisions(dto.getNotifyDecisions());
        if (dto.getNotifyApprovals() != null) pref.setNotifyApprovals(dto.getNotifyApprovals());
        if (dto.getNotifyTasks() != null) pref.setNotifyTasks(dto.getNotifyTasks());
        if (dto.getNotifyProjects() != null) pref.setNotifyProjects(dto.getNotifyProjects());
        if (dto.getNotifyComments() != null) pref.setNotifyComments(dto.getNotifyComments());
        if (dto.getNotifyTeams() != null) pref.setNotifyTeams(dto.getNotifyTeams());
        if (dto.getNotifyDepartments() != null) pref.setNotifyDepartments(dto.getNotifyDepartments());
        if (dto.getNotifyEmployees() != null) pref.setNotifyEmployees(dto.getNotifyEmployees());
        if (dto.getNotifyDocuments() != null) pref.setNotifyDocuments(dto.getNotifyDocuments());
        if (dto.getNotifyDeadlines() != null) pref.setNotifyDeadlines(dto.getNotifyDeadlines());
        if (dto.getNotifyMilestones() != null) pref.setNotifyMilestones(dto.getNotifyMilestones());
        if (dto.getNotifyCalendar() != null) pref.setNotifyCalendar(dto.getNotifyCalendar());
        if (dto.getNotifyOwnerDeadlines() != null) pref.setNotifyOwnerDeadlines(dto.getNotifyOwnerDeadlines());
        if (dto.getNotifyLeadDeadlines() != null) pref.setNotifyLeadDeadlines(dto.getNotifyLeadDeadlines());
        pref.setNotifySystem(true); // Mandatory SYSTEM alerts remain enforced
        if (dto.getInAppEnabled() != null) pref.setInAppEnabled(dto.getInAppEnabled());
        if (dto.getEmailEnabled() != null) pref.setEmailEnabled(dto.getEmailEnabled());
        if (dto.getPushEnabled() != null) pref.setPushEnabled(dto.getPushEnabled());
        if (dto.getDigestFrequency() != null && !dto.getDigestFrequency().isBlank()) {
            pref.setDigestFrequency(dto.getDigestFrequency().trim().toUpperCase(Locale.ROOT));
        }
        if (dto.getDndEnabled() != null) pref.setDndEnabled(dto.getDndEnabled());
        if (dto.getDndStart() != null && !dto.getDndStart().isBlank()) {
            pref.setDndStart(dto.getDndStart().trim());
        }
        if (dto.getDndEnd() != null && !dto.getDndEnd().isBlank()) {
            pref.setDndEnd(dto.getDndEnd().trim());
        }
        if (dto.getWorkingHoursOnly() != null) pref.setWorkingHoursOnly(dto.getWorkingHoursOnly());
        if (dto.getWorkingHoursStart() != null && !dto.getWorkingHoursStart().isBlank()) {
            pref.setWorkingHoursStart(dto.getWorkingHoursStart().trim());
        }
        if (dto.getWorkingHoursEnd() != null && !dto.getWorkingHoursEnd().isBlank()) {
            pref.setWorkingHoursEnd(dto.getWorkingHoursEnd().trim());
        }
        if (dto.getTimezone() != null && !dto.getTimezone().isBlank()) {
            pref.setTimezone(dto.getTimezone().trim());
        }
        if (dto.getSoundEnabled() != null) pref.setSoundEnabled(dto.getSoundEnabled());

        boolean isOrgAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
        if (isOrgAdmin && (dto.getProjectReminderDays() != null || dto.getTaskReminderDays() != null
                || dto.getOverdueRemindersEnabled() != null || dto.getDeadlineRecipientPolicy() != null)) {
            WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(orgId)
                    .orElseGet(() -> WorkspaceSetting.builder().id(UUID.randomUUID()).organization(ctx.organization()).build());
            if (dto.getProjectReminderDays() != null && !dto.getProjectReminderDays().isBlank()) {
                ws.setProjectReminderDays(sanitizeDaysCsv(dto.getProjectReminderDays(), "14,7,3,1,0"));
            }
            if (dto.getTaskReminderDays() != null && !dto.getTaskReminderDays().isBlank()) {
                ws.setTaskReminderDays(sanitizeDaysCsv(dto.getTaskReminderDays(), "3,1,0"));
            }
            if (dto.getOverdueRemindersEnabled() != null) {
                ws.setOverdueRemindersEnabled(dto.getOverdueRemindersEnabled());
            }
            if (dto.getDeadlineRecipientPolicy() != null && !dto.getDeadlineRecipientPolicy().isBlank()) {
                ws.setDeadlineRecipientPolicy(dto.getDeadlineRecipientPolicy().trim().toUpperCase(Locale.ROOT));
            }
            workspaceSettingRepository.save(ws);
        }

        pref = inboxPreferenceRepository.save(pref);
        List<InboxMute> mutes = inboxMuteRepository.findByOrganizationIdAndUserIdOrderByCreatedAtDesc(orgId, userId);
        NotificationPreferencesDto res = mapper.mapPreferences(pref, mutes);
        enrichOrgDeadlineSettings(res, ctx);
        return res;
    }

    private void enrichOrgDeadlineSettings(NotificationPreferencesDto res, OrganizationAccessService.AccessContext ctx) {
        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(ctx.organization().getId()).orElse(null);
        res.setProjectReminderDays(ws != null ? ws.getProjectReminderDays() : "14,7,3,1,0");
        res.setTaskReminderDays(ws != null ? ws.getTaskReminderDays() : "3,1,0");
        res.setOverdueRemindersEnabled(ws == null || ws.isOverdueRemindersEnabled());
        res.setDeadlineRecipientPolicy(ws != null ? ws.getDeadlineRecipientPolicy() : "ASSIGNED_ONLY");
        res.setCanConfigureOrgDeadlines(ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN);
    }

    private String sanitizeDaysCsv(String raw, String fallback) {
        StringBuilder sb = new StringBuilder();
        for (String part : raw.split(",")) {
            try {
                int val = Integer.parseInt(part.trim());
                if (val >= 0 && val <= 90) {
                    if (!sb.isEmpty()) sb.append(",");
                    sb.append(val);
                }
            } catch (NumberFormatException ignored) {}
        }
        return sb.isEmpty() ? fallback : sb.toString();
    }

    private void validateFollowTarget(OrganizationAccessService.AccessContext ctx, String type, UUID entityId) {
        UUID orgId = ctx.organization().getId();
        switch (type) {
            case "PROJECT" -> {
                Project p = projectRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + entityId));
                if (!accessService.canViewProject(ctx, p)) {
                    throw new ForbiddenException("You do not have access to follow this project");
                }
            }
            case "TASK" -> {
                Task t = taskRepository.findById(entityId)
                        .filter(task -> task.getOrganization().getId().equals(orgId))
                        .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + entityId));
                if (!accessService.canViewTask(ctx, t)) {
                    throw new ForbiddenException("You do not have access to follow this task");
                }
            }
            case "DEPARTMENT" -> {
                Department d = departmentRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + entityId));
                accessService.requireCanViewDepartment(ctx, d);
            }
            case "TEAM" -> {
                Team tm = teamRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + entityId));
                accessService.requireCanViewTeam(ctx, tm);
            }
            case "EMPLOYEE" -> {
                Employee emp = employeeRepository.findByIdAndOrganizationId(entityId, orgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + entityId));
                accessService.requireCanViewEmployee(ctx, emp);
            }
            default -> { /* Custom notification thread/document targets allowed */ }
        }
    }

    private Instant computeSnoozePreset(String preset, OrganizationAccessService.AccessContext ctx, Instant now) {
        String key = preset != null ? preset.trim().toUpperCase(Locale.ROOT) : "1H";
        ZoneId zone = ZoneOffset.UTC;
        Optional<InboxPreference> pref = inboxPreferenceRepository
                .findByUserIdAndOrganizationId(ctx.user().getId(), ctx.organization().getId());
        if (pref.isPresent() && pref.get().getTimezone() != null) {
            try {
                String rawTz = pref.get().getTimezone().trim().split("\\s+")[0];
                zone = ZoneId.of(rawTz);
            } catch (Exception ignored) {
                zone = ZoneOffset.UTC;
            }
        }

        return switch (key) {
            case "30M" -> now.plus(30, ChronoUnit.MINUTES);
            case "1H" -> now.plus(1, ChronoUnit.HOURS);
            case "3H" -> now.plus(3, ChronoUnit.HOURS);
            case "TOMORROW_MORNING" -> ZonedDateTime.ofInstant(now, zone)
                    .plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0).toInstant();
            case "NEXT_WORKING_DAY" -> {
                ZonedDateTime next = ZonedDateTime.ofInstant(now, zone).plusDays(1)
                        .withHour(9).withMinute(0).withSecond(0).withNano(0);
                while (next.getDayOfWeek() == DayOfWeek.SATURDAY || next.getDayOfWeek() == DayOfWeek.SUNDAY) {
                    next = next.plusDays(1);
                }
                yield next.toInstant();
            }
            default -> throw new BadRequestException("Unsupported snooze preset: " + preset);
        };
    }
}
