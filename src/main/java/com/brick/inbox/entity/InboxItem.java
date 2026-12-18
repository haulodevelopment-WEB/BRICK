package com.brick.inbox.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbox_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InboxItem {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "notification_type", nullable = false, length = 64)
    @Builder.Default
    private String notificationType = "UPDATE";

    /**
     * Domain/topic classification of the notification (e.g. TASKS, PROJECTS, COMMENTS,
     * TEAMS, DEPARTMENTS, EMPLOYEES, DOCUMENTS, APPROVALS, SYSTEM).
     * Never overwritten when an action transitions to completed.
     */
    @Column(name = "structured_category", nullable = false, length = 32)
    @Builder.Default
    private String structuredCategory = "SYSTEM";

    /**
     * Primary inbox section/tab placement (NEEDS_ACTION, UPDATES, ARCHIVED).
     */
    @Column(name = "inbox_section", nullable = false, length = 32)
    @Builder.Default
    private String inboxSection = "UPDATES";

    @Column(name = "section", nullable = false, length = 50)
    @Builder.Default
    private String section = "REGISTER_TODAY"; // ATTENTION_QUEUE, REGISTER_TODAY, REGISTER_EARLIER

    /**
     * Synchronized mirror of inboxSection (NEEDS_ACTION, UPDATES, ARCHIVED) for backward JSON compatibility.
     */
    @Column(name = "category", nullable = false, length = 50)
    @Builder.Default
    private String category = "UPDATES";

    @Column(name = "filter_type", nullable = false, length = 50)
    @Builder.Default
    private String filterType = "ALL"; // ALL, UNREAD, MENTIONS, FOLLOWING

    @Column(name = "item_type", nullable = false, length = 50)
    @Builder.Default
    private String itemType = "UPDATE"; // APPROVAL, FEEDBACK, HANDOFF, MENTION, ASSIGNMENT, DECISION, UPDATE, CALENDAR

    @Column(name = "priority", nullable = false, length = 20)
    @Builder.Default
    private String priority = "NORMAL"; // URGENT, HIGH, NORMAL, LOW

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private User actorUser;

    @Column(name = "entity_type", length = 50)
    private String entityType; // TASK, PROJECT, PROJECT_DECISION, TEAM, DEPARTMENT, EMPLOYEE, INVITATION, DOCUMENT

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "thread_id")
    private UUID threadId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inbox_action_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private InboxAction inboxAction;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "subtitle", length = 255)
    private String subtitle;

    @Column(name = "quote", columnDefinition = "TEXT")
    private String quote;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "project_title", length = 255)
    private String projectTitle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private Project project;

    @Column(name = "requester_name", length = 100)
    private String requesterName;

    @Column(name = "requester_initials", length = 10)
    private String requesterInitials;

    @Column(name = "supporting_doc_title", length = 255)
    private String supportingDocTitle;

    @Column(name = "supporting_doc_id")
    private UUID supportingDocId;

    @Column(name = "due_date_str", length = 50)
    private String dueDateStr;

    @Column(name = "action_label", length = 100)
    private String actionLabel;

    @Column(name = "action_url", length = 255)
    private String actionUrl;

    @Column(name = "is_read", nullable = false)
    @Builder.Default
    private boolean isRead = false;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "is_archived", nullable = false)
    @Builder.Default
    private boolean isArchived = false;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "is_snoozed", nullable = false)
    @Builder.Default
    private boolean isSnoozed = false;

    @Column(name = "snoozed_until")
    private Instant snoozedUntil;

    @Column(name = "is_muted", nullable = false)
    @Builder.Default
    private boolean isMuted = false;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private int sortOrder = 0;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (inboxSection == null || inboxSection.isBlank()) {
            inboxSection = category != null && !category.isBlank() ? category : "UPDATES";
        }
        if (category == null || category.isBlank()) {
            category = inboxSection;
        }
        if (structuredCategory == null || structuredCategory.isBlank()) {
            structuredCategory = "SYSTEM";
        }
        if (notificationType == null || notificationType.isBlank()) {
            notificationType = "UPDATE";
        }
        if (priority == null || priority.isBlank()) {
            priority = "NORMAL";
        }
        if (threadId == null) {
            threadId = project != null ? project.getId() : (entityId != null ? entityId : id);
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
