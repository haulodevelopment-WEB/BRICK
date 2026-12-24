package com.brick.checklist.service;

import com.brick.calendar.enums.IntegrationConnectionStatus;
import com.brick.calendar.repository.CalendarIntegrationRepository;
import com.brick.checklist.dto.ChecklistDtos.*;
import com.brick.checklist.entity.Checklist;
import com.brick.checklist.entity.Checklist.Recurrence;
import com.brick.checklist.entity.Checklist.Status;
import com.brick.checklist.entity.ChecklistItem;
import com.brick.checklist.entity.ChecklistRun;
import com.brick.checklist.repository.ChecklistItemRepository;
import com.brick.checklist.repository.ChecklistRepository;
import com.brick.checklist.repository.ChecklistRunRepository;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.common.time.UserTimezoneResolver;
import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.note.repository.NoteRepository;
import com.brick.organization.entity.Organization;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.dto.CreateTaskRequestDto;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.task.service.TaskService;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChecklistService {

    public static final int MAX_ACTIVE_LISTS = 50;
    public static final int MAX_ITEMS_PER_LIST = 100;
    public static final int MAX_ITEM_TEXT = 300;
    public static final int MAX_TITLE = 200;

    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository itemRepository;
    private final ChecklistRunRepository runRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final NoteRepository noteRepository;
    private final MeetingRepository meetingRepository;
    private final CalendarIntegrationRepository calendarIntegrationRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final TaskService taskService;
    private final OrganizationAccessService accessService;
    private final UserTimezoneResolver timezoneResolver;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    private volatile Boolean isPostgresCached;

    public List<ChecklistTemplateDto> listTemplates() {
        return ChecklistTemplateRegistry.listAll();
    }

    /**
     * Intentionally NOT readOnly so lazy on-read recurring resets persist atomically.
     * Intentionally does NOT gate on account_type so checklists stay reachable and owner-private
     * after converting a PERSONAL workspace to an ORGANIZATION.
     */
    @Transactional
    public List<ChecklistResponse> listChecklists(
            String status,
            UUID projectId,
            Boolean pinned,
            Boolean trash
    ) {
        return listChecklists(status, projectId, pinned, trash, null, null);
    }

    @Transactional
    public List<ChecklistResponse> listChecklists(
            String status,
            UUID projectId,
            Boolean pinned,
            Boolean trash,
            String recurrenceFilter,
            String q
    ) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID ownerId = ctx.user().getId();
        LocalDate today = timezoneResolver.today(ownerId, orgId);

        String trimmedQ = (q != null && !q.isBlank()) ? q.trim().toLowerCase(Locale.ROOT) : null;
        Recurrence parsedRecurrence = null;
        if (recurrenceFilter != null && !recurrenceFilter.isBlank() && !"ALL".equalsIgnoreCase(recurrenceFilter.trim())) {
            parsedRecurrence = parseRecurrence(recurrenceFilter);
        }

        if (Boolean.TRUE.equals(trash)) {
            final Recurrence recF = parsedRecurrence;
            return checklistRepository.findTrashedByOrgAndOwner(orgId, ownerId).stream()
                    .filter(c -> recF == null || c.getRecurrence() == recF)
                    .filter(c -> trimmedQ == null || (c.getTitle() != null && c.getTitle().toLowerCase(Locale.ROOT).contains(trimmedQ)))
                    .map(c -> toResponse(c, itemRepository.findByChecklistIdOrderBySortOrder(c.getId()), today))
                    .toList();
        }

        List<Checklist> all = checklistRepository.findActiveByOrgAndOwner(orgId, ownerId);
        List<UUID> matchedIds = new ArrayList<>();
        for (Checklist c : all) {
            if (pinned != null && c.isPinned() != pinned) continue;
            if (projectId != null && (c.getProject() == null || !projectId.equals(c.getProject().getId()))) continue;
            if (status != null && !status.isBlank() && !c.getStatus().name().equalsIgnoreCase(status.trim())) continue;
            if (parsedRecurrence != null && c.getRecurrence() != parsedRecurrence) continue;
            if (trimmedQ != null && (c.getTitle() == null || !c.getTitle().toLowerCase(Locale.ROOT).contains(trimmedQ))) continue;
            matchedIds.add(c.getId());
        }

        List<ChecklistResponse> out = new ArrayList<>(matchedIds.size());
        for (UUID cid : matchedIds) {
            Checklist c = checklistRepository.findByIdAndOrgAndOwner(cid, orgId, ownerId).orElse(null);
            if (c == null) continue;
            ensureResetIfDue(c, today);
            Checklist reloaded = checklistRepository.findByIdAndOrgAndOwner(cid, orgId, ownerId).orElse(c);
            out.add(toResponse(reloaded, itemRepository.findByChecklistIdOrderBySortOrder(cid), today));
        }

        // Ordering: pinned first, then lists with unticked items before complete/empty ones, then most recently updated
        out.sort(Comparator
                .comparing(ChecklistResponse::isPinned).reversed()
                .thenComparing(c -> !(c.getTotalItems() > c.getCompletedItems()))
                .thenComparing(ChecklistResponse::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return out;
    }

    @Transactional
    public ChecklistResponse getChecklist(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, id);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist not found: " + id);
        }
        LocalDate today = timezoneResolver.today(ctx.user().getId(), ctx.organization().getId());
        ensureResetIfDue(c, today);
        Checklist reloaded = checklistRepository.findByIdAndOrgAndOwner(id, ctx.organization().getId(), ctx.user().getId())
                .orElse(c);
        return toResponse(reloaded, itemRepository.findByChecklistIdOrderBySortOrder(id));
    }

    @Transactional
    public ChecklistResponse createChecklist(CreateChecklistRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (req == null) {
            throw new BadRequestException("Checklist payload is required");
        }
        enforceActiveListLimit(ctx.organization().getId(), ctx.user().getId());

        ChecklistTemplateDto tpl = ChecklistTemplateRegistry.findByCode(req.getTemplateCode()).orElse(null);
        String rawTitle = (req.getTitle() != null && !req.getTitle().isBlank())
                ? validateTitle(req.getTitle())
                : (tpl != null ? validateTitle(tpl.getTitle()) : validateTitle(""));
        String description = req.getDescription() != null
                ? validateDescription(req.getDescription())
                : (tpl != null ? validateDescription(tpl.getDescription()) : null);

        Recurrence recurrence = parseRecurrence(
                req.getRecurrence() != null && !req.getRecurrence().isBlank()
                        ? req.getRecurrence()
                        : (tpl != null ? tpl.getDefaultRecurrence() : "NONE")
        );
        Project project = resolveVisibleProject(ctx, req.getProjectId());
        LocalDate today = timezoneResolver.today(ctx.user().getId(), ctx.organization().getId());

        Checklist checklist = Checklist.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .owner(ctx.user())
                .title(rawTitle)
                .description(description != null && !description.isEmpty() ? description : null)
                .project(project)
                .recurrence(recurrence)
                .pinned(Boolean.TRUE.equals(req.getPinned()))
                .status(Status.ACTIVE)
                // Always initialize lastResetDate to today so a newly created DAILY list is NOT reset on first read
                .lastResetDate(today)
                .build();
        checklist = checklistRepository.saveAndFlush(checklist);

        List<String> seedItems = (req.getItems() != null && !req.getItems().isEmpty())
                ? req.getItems()
                : (tpl != null ? tpl.getItems() : List.of());
        if (seedItems.size() > MAX_ITEMS_PER_LIST) {
            throw new FieldValidationException("items", "A checklist can have at most " + MAX_ITEMS_PER_LIST + " items");
        }
        List<ChecklistItem> createdItems = new ArrayList<>();
        int order = 0;
        for (String rawText : seedItems) {
            String text = validateItemText(rawText);
            createdItems.add(itemRepository.save(ChecklistItem.builder()
                    .id(UUID.randomUUID())
                    .checklist(checklist)
                    .text(text)
                    .done(false)
                    .sortOrder(order++)
                    .build()));
        }
        return toResponse(checklist, createdItems);
    }

    @Transactional
    public ChecklistResponse updateChecklist(UUID id, UpdateChecklistRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, id);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist is in trash. Restore it first.");
        }
        if (req == null) {
            throw new BadRequestException("Update payload is required");
        }
        LocalDate today = timezoneResolver.today(ctx.user().getId(), ctx.organization().getId());
        if (req.getTitle() != null) {
            c.setTitle(validateTitle(req.getTitle()));
        }
        if (req.getDescription() != null) {
            c.setDescription(validateDescription(req.getDescription()));
        }
        if (req.getRecurrence() != null && !req.getRecurrence().isBlank()) {
            Recurrence nextRecurrence = parseRecurrence(req.getRecurrence());
            if (nextRecurrence != c.getRecurrence()) {
                c.setRecurrence(nextRecurrence);
                c.setLastResetDate(today);
            }
        }
        if (req.getPinned() != null) {
            c.setPinned(req.getPinned());
        }
        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            Status nextStatus = parseStatus(req.getStatus());
            if (nextStatus == Status.ACTIVE && c.getStatus() == Status.ARCHIVED) {
                enforceActiveListLimit(ctx.organization().getId(), ctx.user().getId());
                if (c.getRecurrence() != null && c.getRecurrence() != Recurrence.NONE) {
                    c.setLastResetDate(today);
                }
            }
            c.setStatus(nextStatus);
        }
        if (Boolean.TRUE.equals(req.getClearProject())) {
            c.setProject(null);
        } else if (req.getProjectId() != null) {
            c.setProject(resolveVisibleProject(ctx, req.getProjectId()));
        }
        c = checklistRepository.saveAndFlush(c);
        return toResponse(c, itemRepository.findByChecklistIdOrderBySortOrder(id));
    }

    @Transactional
    public void deleteChecklist(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, id);
        if (c.getDeletedAt() == null) {
            c.setDeletedAt(Instant.now());
            c.setPinned(false);
            checklistRepository.save(c);
        }
    }

    @Transactional
    public ChecklistResponse restoreChecklist(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, id);
        if (c.getDeletedAt() != null) {
            if (c.getStatus() == Status.ACTIVE) {
                enforceActiveListLimit(ctx.organization().getId(), ctx.user().getId());
            }
            c.setDeletedAt(null);
            if (c.getRecurrence() != null && c.getRecurrence() != Recurrence.NONE) {
                c.setLastResetDate(timezoneResolver.today(ctx.user().getId(), ctx.organization().getId()));
            }
            c = checklistRepository.saveAndFlush(c);
        }
        return toResponse(c, itemRepository.findByChecklistIdOrderBySortOrder(id));
    }

    @Transactional
    public ChecklistResponse duplicateChecklist(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist source = requireOwnedChecklist(ctx, id);
        if (source.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Cannot duplicate a trashed checklist");
        }
        enforceActiveListLimit(ctx.organization().getId(), ctx.user().getId());

        LocalDate today = timezoneResolver.today(ctx.user().getId(), ctx.organization().getId());
        String copyTitle = source.getTitle() + " (Copy)";
        if (copyTitle.length() > MAX_TITLE) {
            copyTitle = copyTitle.substring(0, MAX_TITLE);
        }
        Checklist copy = checklistRepository.saveAndFlush(Checklist.builder()
                .id(UUID.randomUUID())
                .organization(source.getOrganization())
                .owner(source.getOwner())
                .title(copyTitle)
                .description(source.getDescription())
                .project(source.getProject())
                .recurrence(source.getRecurrence())
                .pinned(false)
                .status(Status.ACTIVE)
                .lastResetDate(today)
                .build());

        List<ChecklistItem> sourceItems = itemRepository.findByChecklistIdOrderBySortOrder(source.getId());
        List<ChecklistItem> copiedItems = new ArrayList<>();
        int idx = 0;
        for (ChecklistItem si : sourceItems) {
            copiedItems.add(itemRepository.save(ChecklistItem.builder()
                    .id(UUID.randomUUID())
                    .checklist(copy)
                    .text(si.getText())
                    .done(false)
                    .sortOrder(idx++)
                    .dueDate(si.getDueDate())
                    .build()));
        }
        return toResponse(copy, copiedItems);
    }

    @Transactional
    public ChecklistItemResponse addItem(UUID checklistId, ChecklistItemRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, checklistId);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist is in trash");
        }
        long count = itemRepository.countByChecklistId(checklistId);
        if (count >= MAX_ITEMS_PER_LIST) {
            throw new FieldValidationException("items", "A checklist can have at most " + MAX_ITEMS_PER_LIST + " items");
        }
        String text = validateItemText(req != null ? req.getText() : null);
        ChecklistItem item = itemRepository.save(ChecklistItem.builder()
                .id(UUID.randomUUID())
                .checklist(c)
                .text(text)
                .done(Boolean.TRUE.equals(req.getDone()))
                .sortOrder((int) count)
                .dueDate(req.getDueDate())
                .build());
        return toItemResponse(item);
    }

    @Transactional
    public ChecklistItemResponse updateItem(UUID checklistId, UUID itemId, ChecklistItemRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, checklistId);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist is in trash");
        }
        ChecklistItem item = itemRepository.findByIdAndChecklistId(itemId, checklistId)
                .orElseThrow(() -> new ResourceNotFoundException("Checklist item not found: " + itemId));
        if (req.getText() != null) {
            item.setText(validateItemText(req.getText()));
        }
        if (req.getDone() != null) {
            item.setDone(req.getDone());
        }
        if (Boolean.TRUE.equals(req.getClearDueDate())) {
            item.setDueDate(null);
        } else if (req.getDueDate() != null) {
            item.setDueDate(req.getDueDate());
        }
        return toItemResponse(itemRepository.save(item));
    }

    @Transactional
    public void deleteItem(UUID checklistId, UUID itemId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        requireOwnedChecklist(ctx, checklistId);
        ChecklistItem item = itemRepository.findByIdAndChecklistId(itemId, checklistId)
                .orElseThrow(() -> new ResourceNotFoundException("Checklist item not found: " + itemId));
        itemRepository.delete(item);
    }

    @Transactional
    public ChecklistResponse reorderItems(UUID checklistId, ReorderItemsRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, checklistId);
        if (req == null || req.getItemIds() == null) {
            throw new FieldValidationException("itemIds", "itemIds list is required");
        }
        List<ChecklistItem> existing = itemRepository.findByChecklistIdOrderBySortOrder(checklistId);
        Map<UUID, ChecklistItem> byId = new LinkedHashMap<>();
        for (ChecklistItem item : existing) {
            byId.put(item.getId(), item);
        }
        Set<UUID> seen = new HashSet<>();
        for (UUID itemId : req.getItemIds()) {
            if (itemId == null || !byId.containsKey(itemId)) {
                throw new FieldValidationException("itemIds", "One or more item IDs do not belong to this checklist");
            }
            if (!seen.add(itemId)) {
                throw new FieldValidationException("itemIds", "Duplicate item IDs are not allowed in reorder request");
            }
        }
        int order = 0;
        for (UUID itemId : req.getItemIds()) {
            ChecklistItem item = byId.remove(itemId);
            item.setSortOrder(order++);
            itemRepository.save(item);
        }
        // Any items omitted from the request stay at the end in their existing order
        for (ChecklistItem leftover : byId.values()) {
            leftover.setSortOrder(order++);
            itemRepository.save(leftover);
        }
        return toResponse(c, itemRepository.findByChecklistIdOrderBySortOrder(checklistId));
    }

    @Transactional
    public PriorityTaskDto convertItemToTask(UUID checklistId, UUID itemId, ConvertItemToTaskRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, checklistId);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist is in trash");
        }
        ChecklistItem item = itemRepository.findByIdAndChecklistId(itemId, checklistId)
                .orElseThrow(() -> new ResourceNotFoundException("Checklist item not found: " + itemId));
        if (item.getConvertedTask() != null) {
            throw new ConflictException("This checklist item has already been converted to a task");
        }

        UUID projectId = (req != null && req.getProjectId() != null)
                ? req.getProjectId()
                : (c.getProject() != null ? c.getProject().getId() : null);

        PriorityTaskDto created = taskService.createTask(CreateTaskRequestDto.builder()
                .title(item.getText())
                .description("Converted from checklist: " + c.getTitle())
                .projectId(projectId)
                .dueDate(req != null && req.getDueDate() != null ? req.getDueDate() : item.getDueDate())
                .priority(req != null ? req.getPriority() : null)
                .column(req != null ? req.getColumn() : null)
                .sourceType("CHECKLIST_ITEM")
                .sourceId(item.getId())
                .build());

        Task taskEntity = taskRepository.findById(UUID.fromString(created.getId())).orElse(null);
        item.setConvertedTask(taskEntity);
        itemRepository.save(item);
        return created;
    }

    /**
     * Manual reset: snapshots under TODAY only if no run row exists for today,
     * then unchecks all items and clears converted markers.
     */
    @Transactional
    public ChecklistResponse manualReset(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Checklist c = requireOwnedChecklist(ctx, id);
        if (c.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Checklist is in trash");
        }
        LocalDate today = timezoneResolver.today(ctx.user().getId(), ctx.organization().getId());
        List<ChecklistItem> items = itemRepository.findByChecklistIdOrderBySortOrder(id);
        int total = items.size();
        int completed = (int) items.stream().filter(ChecklistItem::isDone).count();

        insertRunIgnoreConflict(c.getId(), ctx.organization().getId(), ctx.user().getId(), today, total, completed);
        itemRepository.resetAllItems(id);
        c.setLastResetDate(today);
        checklistRepository.saveAndFlush(c);

        Checklist reloaded = checklistRepository.findByIdAndOrgAndOwner(id, ctx.organization().getId(), ctx.user().getId())
                .orElse(c);
        return toResponse(reloaded, itemRepository.findByChecklistIdOrderBySortOrder(id));
    }

    @Transactional(readOnly = true)
    public List<ChecklistRunResponse> getHistory(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        requireOwnedChecklist(ctx, id);
        return runRepository.findTop30ByChecklistIdOrderByRunDateDesc(id).stream()
                .map(r -> ChecklistRunResponse.builder()
                        .id(r.getId())
                        .runDate(r.getRunDate())
                        .totalItems(r.getTotalItems())
                        .completedItems(r.getCompletedItems())
                        .completionPercent(r.getTotalItems() == 0 ? 0 : (int) Math.round((r.getCompletedItems() * 100.0) / r.getTotalItems()))
                        .createdAt(r.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public WelcomeChecklistResponse getWelcomeChecklist() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        requirePersonalForWelcome(ctx);
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        boolean dismissed = userPreferenceRepository.findByUserId(userId)
                .map(p -> Boolean.TRUE.equals(p.getWelcomeChecklistDismissed()))
                .orElse(false);
        boolean hasProject = !projectRepository.findByOrganizationIdWithDetails(orgId).isEmpty();
        boolean hasTask = !taskRepository.findByOrganizationId(orgId).isEmpty();
        boolean hasNote = noteRepository.countActiveByOrgAndOwner(orgId, userId) > 0;
        boolean hasMeeting = !meetingRepository.findAccessibleMeetings(orgId, userId).isEmpty();
        boolean hasCalendar = calendarIntegrationRepository.findByOrganizationIdAndUserId(orgId, userId).stream()
                .anyMatch(ci -> ci.getConnectionStatus() == IntegrationConnectionStatus.CONNECTED);
        boolean hasMeetingOrCal = hasMeeting || hasCalendar;

        int completed = (hasProject ? 1 : 0) + (hasTask ? 1 : 0) + (hasNote ? 1 : 0) + (hasMeetingOrCal ? 1 : 0);
        return WelcomeChecklistResponse.builder()
                .dismissed(dismissed)
                .hasProject(hasProject)
                .hasTask(hasTask)
                .hasNote(hasNote)
                .hasMeetingOrCalendarConnected(hasMeetingOrCal)
                .completedCount(completed)
                .totalCount(4)
                .build();
    }

    @Transactional
    public WelcomeChecklistResponse dismissWelcomeChecklist() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        requirePersonalForWelcome(ctx);
        UserPreference pref = userPreferenceRepository.findByUserId(ctx.user().getId())
                .orElseGet(() -> UserPreference.builder()
                        .id(UUID.randomUUID())
                        .user(ctx.user())
                        .timezone(timezoneResolver.resolveZoneId(ctx.user().getId(), ctx.organization().getId()).getId())
                        .build());
        pref.setWelcomeChecklistDismissed(true);
        userPreferenceRepository.save(pref);
        return getWelcomeChecklist();
    }

    /**
     * Concurrency-safe recurring reset using conditional UPDATE claim + ON CONFLICT DO NOTHING.
     * Snapshots the period being closed under PREVIOUS last_reset_date (skips snapshot if null).
     * Never catches DataIntegrityViolationException inside the transaction.
     */
    @Transactional
    public boolean ensureResetIfDue(Checklist checklist, LocalDate todayInTz) {
        if (checklist == null || checklist.getDeletedAt() != null || checklist.getStatus() != Status.ACTIVE) {
            return false;
        }
        Recurrence recurrence = checklist.getRecurrence();
        if (recurrence == null || recurrence == Recurrence.NONE) {
            return false;
        }
        LocalDate previousResetDate = checklist.getLastResetDate();
        if (!isResetDue(recurrence, previousResetDate, todayInTz)) {
            return false;
        }

        UUID checklistId = checklist.getId();
        UUID orgId = checklist.getOrganization().getId();
        UUID ownerId = checklist.getOwner().getId();

        // Atomic conditional UPDATE claim: only the winning request receives updated == 1
        int updated = checklistRepository.claimResetDate(checklistId, todayInTz);
        if (updated != 1) {
            return false;
        }

        // Snapshot the state being closed under PREVIOUS last_reset_date (skip if null)
        if (previousResetDate != null) {
            List<ChecklistItem> items = itemRepository.findByChecklistIdOrderBySortOrder(checklistId);
            int total = items.size();
            int completed = (int) items.stream().filter(ChecklistItem::isDone).count();
            insertRunIgnoreConflict(
                    checklistId,
                    orgId,
                    ownerId,
                    previousResetDate,
                    total,
                    completed
            );
        }

        itemRepository.resetAllItems(checklistId);
        return true;
    }

    @Transactional
    public int resetDueRecurringChecklistsForUser(UUID orgId, UUID ownerId, LocalDate todayInTz) {
        List<Checklist> recurring = checklistRepository.findActiveRecurringByOrgAndOwner(orgId, ownerId);
        int count = 0;
        for (Checklist c : recurring) {
            if (ensureResetIfDue(c, todayInTz)) {
                count++;
            }
        }
        return count;
    }

    @Transactional
    public int resetAllDueRecurringChecklists() {
        List<Checklist> recurring = checklistRepository.findActiveRecurring();
        int count = 0;
        for (Checklist c : recurring) {
            LocalDate today = timezoneResolver.today(c.getOwner().getId(), c.getOrganization().getId());
            if (ensureResetIfDue(c, today)) {
                count++;
            }
        }
        return count;
    }

    @Transactional
    public int purgeDeletedOlderThan(Instant cutoff) {
        return checklistRepository.deleteTrashedBefore(cutoff);
    }

    public static boolean isResetDue(Recurrence recurrence, LocalDate lastResetDate, LocalDate todayInTz) {
        if (recurrence == null || recurrence == Recurrence.NONE) {
            return false;
        }
        if (lastResetDate == null) {
            return true;
        }
        // Timezone-change / same-day guard: never reset twice on the same day or backwards
        if (!lastResetDate.isBefore(todayInTz)) {
            return false;
        }
        return switch (recurrence) {
            case DAILY -> true;
            case WEEKLY -> lastResetDate.get(IsoFields.WEEK_BASED_YEAR) != todayInTz.get(IsoFields.WEEK_BASED_YEAR)
                    || lastResetDate.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) != todayInTz.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            case MONTHLY -> lastResetDate.getYear() != todayInTz.getYear()
                    || lastResetDate.getMonthValue() != todayInTz.getMonthValue();
            case NONE -> false;
        };
    }

    private void insertRunIgnoreConflict(UUID checklistId, UUID orgId, UUID ownerId, LocalDate runDate, int total, int completed) {
        if (isPostgresDatabase()) {
            jdbcTemplate.update("""
                    INSERT INTO checklist_runs (id, checklist_id, organization_id, owner_user_id, run_date, total_items, completed_items, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                    ON CONFLICT (checklist_id, run_date) DO NOTHING
                    """, UUID.randomUUID(), checklistId, orgId, ownerId, java.sql.Date.valueOf(runDate), total, completed);
        } else {
            jdbcTemplate.update("""
                    INSERT INTO checklist_runs (id, checklist_id, organization_id, owner_user_id, run_date, total_items, completed_items, created_at)
                    SELECT ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP
                    WHERE NOT EXISTS (
                        SELECT 1 FROM checklist_runs WHERE checklist_id = ? AND run_date = ?
                    )
                    """, UUID.randomUUID(), checklistId, orgId, ownerId, java.sql.Date.valueOf(runDate), total, completed,
                    checklistId, java.sql.Date.valueOf(runDate));
        }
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

    private Checklist requireOwnedChecklist(AccessContext ctx, UUID id) {
        return checklistRepository.findByIdAndOrgAndOwner(id, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Checklist not found: " + id));
    }

    private void enforceActiveListLimit(UUID orgId, UUID ownerId) {
        if (checklistRepository.countActiveListsByOrgAndOwner(orgId, ownerId) >= MAX_ACTIVE_LISTS) {
            throw new BadRequestException("You have reached the maximum of " + MAX_ACTIVE_LISTS + " active checklists");
        }
    }

    private void requirePersonalForWelcome(AccessContext ctx) {
        if (!"PERSONAL".equalsIgnoreCase(ctx.organization().getAccountType())) {
            throw new ResourceNotFoundException("Welcome checklist is only available for personal workspaces");
        }
    }

    private String validateTitle(String raw) {
        if (raw == null) {
            throw new FieldValidationException("title", "Checklist title is required");
        }
        if (hasForbiddenControlChar(raw, false)) {
            throw new FieldValidationException("title", "Checklist title must not contain control characters or newlines");
        }
        String text = raw.trim();
        if (text.isEmpty() || text.length() > MAX_TITLE) {
            throw new FieldValidationException("title", "Checklist title must be between 1 and " + MAX_TITLE + " characters");
        }
        return text;
    }

    private String validateDescription(String raw) {
        if (raw == null) return null;
        if (hasForbiddenControlChar(raw, true)) {
            throw new FieldValidationException("description", "Checklist description must not contain control characters");
        }
        String text = raw.trim();
        if (text.length() > 1000) {
            throw new FieldValidationException("description", "Checklist description must be at most 1000 characters");
        }
        return text.isEmpty() ? null : text;
    }

    private String validateItemText(String raw) {
        if (raw == null) {
            throw new FieldValidationException("text", "Item text is required");
        }
        if (hasForbiddenControlChar(raw, false)) {
            throw new FieldValidationException("text", "Item text must not contain control characters or newlines");
        }
        String text = raw.trim();
        if (text.isEmpty() || text.length() > MAX_ITEM_TEXT) {
            throw new FieldValidationException("text", "Item text must be between 1 and " + MAX_ITEM_TEXT + " characters");
        }
        return text;
    }

    private static boolean hasForbiddenControlChar(String s, boolean allowNewlineAndTab) {
        return s.codePoints().anyMatch(cp -> {
            if (cp == 0) return true;
            if (allowNewlineAndTab && (cp == '\n' || cp == '\r' || cp == '\t')) return false;
            return Character.isISOControl(cp);
        });
    }

    private Recurrence parseRecurrence(String raw) {
        try {
            return Recurrence.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new FieldValidationException("recurrence", "Recurrence must be NONE, DAILY, WEEKLY, or MONTHLY");
        }
    }

    private Status parseStatus(String raw) {
        try {
            return Status.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new FieldValidationException("status", "Status must be ACTIVE or ARCHIVED");
        }
    }

    private Project resolveVisibleProject(AccessContext ctx, UUID projectId) {
        if (projectId == null) return null;
        Organization org = ctx.organization();
        Project p = projectRepository.findByIdAndOrganizationId(projectId, org.getId())
                .orElseThrow(() -> new FieldValidationException("projectId", "Linked project not found in this workspace"));
        if (!accessService.canViewProject(ctx, p)) {
            throw new ForbiddenException("You do not have access to the linked project");
        }
        return p;
    }

    private ChecklistItemResponse toItemResponse(ChecklistItem i) {
        LocalDate userToday = (i.getChecklist() != null && i.getChecklist().getOwner() != null && i.getChecklist().getOrganization() != null)
                ? timezoneResolver.today(i.getChecklist().getOwner().getId(), i.getChecklist().getOrganization().getId())
                : LocalDate.now();
        return toItemResponse(i, userToday);
    }

    private ChecklistItemResponse toItemResponse(ChecklistItem i, LocalDate userToday) {
        boolean overdue = !i.isDone() && i.getDueDate() != null && i.getDueDate().isBefore(userToday);
        return ChecklistItemResponse.builder()
                .id(i.getId())
                .text(i.getText())
                .done(i.isDone())
                .sortOrder(i.getSortOrder())
                .dueDate(i.getDueDate())
                .convertedTaskId(i.getConvertedTask() != null ? i.getConvertedTask().getId() : null)
                .convertedTaskTitle(i.getConvertedTask() != null ? i.getConvertedTask().getTitle() : null)
                .overdue(overdue)
                .build();
    }

    private ChecklistResponse toResponse(Checklist c, List<ChecklistItem> items) {
        LocalDate userToday = timezoneResolver.today(c.getOwner().getId(), c.getOrganization().getId());
        return toResponse(c, items, userToday);
    }

    private ChecklistResponse toResponse(Checklist c, List<ChecklistItem> items, LocalDate userToday) {
        int total = items.size();
        int completed = (int) items.stream().filter(ChecklistItem::isDone).count();
        int pct = total == 0 ? 0 : (int) Math.round((completed * 100.0) / total);
        return ChecklistResponse.builder()
                .id(c.getId())
                .title(c.getTitle())
                .description(c.getDescription())
                .projectId(c.getProject() != null ? c.getProject().getId() : null)
                .projectName(c.getProject() != null ? c.getProject().getName() : null)
                .recurrence(c.getRecurrence().name())
                .pinned(c.isPinned())
                .status(c.getStatus().name())
                .lastResetDate(c.getLastResetDate())
                .userToday(userToday)
                .totalItems(total)
                .completedItems(completed)
                .completionPercent(pct)
                .allComplete(total > 0 && completed == total)
                .items(items.stream().map(it -> toItemResponse(it, userToday)).toList())
                .deletedAt(c.getDeletedAt())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}
