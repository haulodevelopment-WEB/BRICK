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
@Table(name = "profile_share_cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileShareCard {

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

    @Column(name = "card_image_storage_key", nullable = false, length = 300)
    private String cardImageStorageKey;

    @Column(name = "card_pdf_storage_key", nullable = false, length = 300)
    private String cardPdfStorageKey;

    @Column(name = "selected_fields", nullable = false, columnDefinition = "TEXT")
    private String selectedFields;

    @Column(name = "design_template", nullable = false, length = 40)
    @Builder.Default
    private String designTemplate = "BRICK_LIME";

    @Column(name = "profile_snapshot", nullable = false, columnDefinition = "TEXT")
    private String profileSnapshot;

    @Column(name = "qr_target_url", length = 500)
    private String qrTargetUrl;

    @CreationTimestamp
    @Column(name = "generated_at", nullable = false, updatable = false)
    private Instant generatedAt;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE";

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.designTemplate == null) this.designTemplate = "BRICK_LIME";
        if (this.status == null) this.status = "ACTIVE";
    }
}
