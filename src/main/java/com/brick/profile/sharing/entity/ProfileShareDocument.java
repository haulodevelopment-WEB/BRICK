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
@Table(name = "profile_share_documents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileShareDocument {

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

    @Column(name = "document_type", nullable = false, length = 40)
    @Builder.Default
    private String documentType = "DETAILED_PROFILE_PDF";

    @Column(name = "document_title", nullable = false, length = 180)
    private String documentTitle;

    @Column(name = "theme", nullable = false, length = 40)
    @Builder.Default
    private String theme = "EXECUTIVE_LIGHT";

    @Column(name = "page_format", nullable = false, length = 20)
    @Builder.Default
    private String pageFormat = "A4";

    @Column(name = "file_storage_key", nullable = false, length = 300)
    private String fileStorageKey;

    @Column(name = "file_size_bytes", nullable = false)
    @Builder.Default
    private Long fileSizeBytes = 0L;

    @Column(name = "selected_fields", nullable = false, columnDefinition = "TEXT")
    private String selectedFields;

    @Column(name = "profile_snapshot", nullable = false, columnDefinition = "TEXT")
    private String profileSnapshot;

    @CreationTimestamp
    @Column(name = "generated_at", nullable = false, updatable = false)
    private Instant generatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generated_by")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User generatedBy;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE";

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.documentType == null) this.documentType = "DETAILED_PROFILE_PDF";
        if (this.theme == null) this.theme = "EXECUTIVE_LIGHT";
        if (this.pageFormat == null) this.pageFormat = "A4";
        if (this.fileSizeBytes == null) this.fileSizeBytes = 0L;
        if (this.status == null) this.status = "ACTIVE";
    }
}
