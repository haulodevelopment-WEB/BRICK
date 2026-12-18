package com.brick.profile.sharing.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "profile_share_preferences",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_profile_share_pref_org_user", columnNames = {"organization_id", "user_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileSharePreference {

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

    @Column(name = "default_doc_fields", nullable = false, columnDefinition = "TEXT")
    private String defaultDocFields;

    @Column(name = "default_card_fields", nullable = false, columnDefinition = "TEXT")
    private String defaultCardFields;

    @Column(name = "default_doc_theme", nullable = false, length = 40)
    @Builder.Default
    private String defaultDocTheme = "EXECUTIVE_LIGHT";

    @Column(name = "default_card_theme", nullable = false, length = 40)
    @Builder.Default
    private String defaultCardTheme = "BRICK_LIME";

    @Column(name = "default_page_format", nullable = false, length = 20)
    @Builder.Default
    private String defaultPageFormat = "A4";

    @Column(name = "default_allow_download", nullable = false)
    @Builder.Default
    private Boolean defaultAllowDownload = true;

    @Column(name = "default_profile_mode", nullable = false, length = 20)
    @Builder.Default
    private String defaultProfileMode = "SNAPSHOT";

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.defaultDocTheme == null) this.defaultDocTheme = "EXECUTIVE_LIGHT";
        if (this.defaultCardTheme == null) this.defaultCardTheme = "BRICK_LIME";
        if (this.defaultPageFormat == null) this.defaultPageFormat = "A4";
        if (this.defaultAllowDownload == null) this.defaultAllowDownload = true;
        if (this.defaultProfileMode == null) this.defaultProfileMode = "SNAPSHOT";
    }
}
