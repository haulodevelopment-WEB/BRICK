package com.brick.activity.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "activity_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActivityEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    private ActivityEventType eventType;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "action_text", length = 100)
    private String actionText;

    @Column(name = "target_title", length = 255)
    private String targetTitle;

    @Column(name = "sub_meta", length = 255)
    private String subMeta;

    @Column(name = "info_text", length = 500)
    private String infoText;

    @Column(name = "quote_preview", columnDefinition = "TEXT")
    private String quotePreview;

    @Column(name = "badge_type", length = 50)
    private String badgeType;

    @Column(name = "dot_color", length = 30)
    private String dotColor;

    @Column(name = "category_key", length = 50)
    private String categoryKey;

    @Column(name = "icon_type", length = 50)
    private String iconType;

    @Column(name = "icon_bg_class", length = 50)
    private String iconBgClass;

    @Column(name = "action_label", length = 100)
    private String actionLabel;

    @Column(name = "action_type", length = 50)
    private String actionType;

    @Column(name = "action_target_id", length = 100)
    private String actionTargetId;

    @Column(name = "is_important", nullable = false)
    @Builder.Default
    private Boolean isImportant = false;

    @Column(name = "is_mention", nullable = false)
    @Builder.Default
    private Boolean isMention = false;

    public boolean isImportant() {
        return Boolean.TRUE.equals(this.isImportant);
    }

    public boolean isMention() {
        return Boolean.TRUE.equals(this.isMention);
    }

    @Column(name = "status_from", length = 50)
    private String statusFrom;

    @Column(name = "status_to", length = 50)
    private String statusTo;

    @Column(name = "category", length = 40)
    private String category;

    @Column(name = "target_code", length = 80)
    private String targetCode;

    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    @Column(name = "visibility_scope", nullable = false, length = 40)
    @Builder.Default
    private String visibilityScope = "PROJECT";

    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    @Column(name = "event_timestamp", nullable = false, updatable = false)
    private Instant eventTimestamp;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.eventTimestamp == null) {
            this.eventTimestamp = Instant.now();
        }
    }
}
