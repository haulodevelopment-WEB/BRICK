package com.brick.profile.sharing.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "profile_share_links")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileShareLink {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "share_token_hash", nullable = false, unique = true, length = 128)
    private String shareTokenHash;

    @Column(name = "share_token_preview", length = 24)
    private String shareTokenPreview;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ProfileShareDocument document;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ProfileShareCard card;

    @Column(name = "access_type", nullable = false, length = 30)
    @Builder.Default
    private String accessType = "ANYONE_WITH_LINK";

    @Column(name = "expiry_at", nullable = false)
    private Instant expiryAt;

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(name = "allow_download", nullable = false)
    @Builder.Default
    private Boolean allowDownload = true;

    @Column(name = "profile_mode", nullable = false, length = 20)
    @Builder.Default
    private String profileMode = "SNAPSHOT";

    @Column(name = "selected_doc_fields", columnDefinition = "TEXT")
    private String selectedDocFields;

    @Column(name = "selected_card_fields", columnDefinition = "TEXT")
    private String selectedCardFields;

    @Column(name = "snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String snapshotJson;

    @Column(name = "open_count", nullable = false)
    @Builder.Default
    private Integer openCount = 0;

    @Column(name = "download_count", nullable = false)
    @Builder.Default
    private Integer downloadCount = 0;

    @Column(name = "first_opened_at")
    private Instant firstOpenedAt;

    @Column(name = "last_opened_at")
    private Instant lastOpenedAt;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User revokedBy;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.accessType == null) this.accessType = "ANYONE_WITH_LINK";
        if (this.allowDownload == null) this.allowDownload = true;
        if (this.profileMode == null) this.profileMode = "SNAPSHOT";
        if (this.openCount == null) this.openCount = 0;
        if (this.downloadCount == null) this.downloadCount = 0;
        if (this.status == null) this.status = "ACTIVE";
    }
}
