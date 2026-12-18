package com.brick.project.entity;

import com.brick.organization.entity.Organization;
import com.brick.security.entity.OrgRole;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_access_grants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectAccessGrant {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "grantee_type", nullable = false, length = 20)
    private String granteeType; // TEAM | USER

    @Column(name = "grantee_id", nullable = false)
    private UUID granteeId;

    @Column(name = "access_scope", nullable = false, length = 30)
    @Builder.Default
    private String accessScope = "LIMITED_COLLABORATION"; // FULL_COLLABORATION | LIMITED_COLLABORATION

    @Column(name = "permission_level", nullable = false, length = 30)
    @Builder.Default
    private String permissionLevel = "CONTRIBUTOR"; // VIEWER | CONTRIBUTOR | MANAGER

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "permission_set_id")
    private OrgRole permissionSet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    private User grantedBy;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "valid_from", nullable = false)
    @Builder.Default
    private Instant validFrom = Instant.now();

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE"; // ACTIVE | REVOKED | EXPIRED

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by_id")
    private User revokedBy;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.validFrom == null) {
            this.validFrom = Instant.now();
        }
        if (this.accessScope == null || this.accessScope.isBlank()) {
            this.accessScope = "LIMITED_COLLABORATION";
        }
        if (this.permissionLevel == null || this.permissionLevel.isBlank()) {
            this.permissionLevel = "CONTRIBUTOR";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "ACTIVE";
        }
    }

    public boolean isCurrentlyEffective(Instant now) {
        if (!"ACTIVE".equalsIgnoreCase(this.status)) {
            return false;
        }
        Instant checkTime = now != null ? now : Instant.now();
        if (this.validFrom != null && checkTime.isBefore(this.validFrom)) {
            return false;
        }
        return this.validUntil == null || !checkTime.isAfter(this.validUntil);
    }
}
