package com.brick.security.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "org_roles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_org_roles_org_code", columnNames = {"organization_id", "code"}),
                @UniqueConstraint(name = "uk_org_roles_org_name", columnNames = {"organization_id", "name"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrgRole {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @Column(name = "code", nullable = false, length = 80)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "role_type", nullable = false, length = 20)
    @Builder.Default
    private String roleType = "CUSTOM"; // SYSTEM, CUSTOM

    @Column(name = "access_level")
    private Integer accessLevel; // 1..5 (nullable when operationalTierType == CUSTOM)

    @Column(name = "operational_tier_type", nullable = false, length = 20)
    @Builder.Default
    private String operationalTierType = "PREDEFINED"; // PREDEFINED, CUSTOM

    @Column(name = "custom_tier_id")
    private UUID customTierId;

    @Column(name = "custom_tier_name", length = 100)
    private String customTierName;

    @Column(name = "custom_tier_description", length = 500)
    private String customTierDescription;

    @Column(name = "reference_level", length = 10)
    private String referenceLevel; // L1..L5

    @Column(name = "hierarchy_position", length = 120)
    private String hierarchyPosition;

    @Column(name = "access_scope", nullable = false, length = 30)
    @Builder.Default
    private String accessScope = "PERSONAL"; // PERSONAL, ASSIGNED_TEAM, DEPARTMENT, ASSIGNED_PROJECTS, ORGANIZATION

    @Column(name = "is_protected", nullable = false)
    @Builder.Default
    private Boolean isProtected = false;

    @Column(name = "color_hex", length = 20)
    @Builder.Default
    private String colorHex = "#DDF247";

    @Column(name = "icon_name", length = 40)
    @Builder.Default
    private String iconName = "shield";

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE"; // ACTIVE, ARCHIVED

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.roleType == null) this.roleType = "CUSTOM";
        if (this.operationalTierType == null) this.operationalTierType = "PREDEFINED";
        if (this.accessScope == null) this.accessScope = "PERSONAL";
        if (this.isProtected == null) this.isProtected = false;
        if (this.status == null) this.status = "ACTIVE";
        if (this.sortOrder == null) this.sortOrder = 0;
        if (this.colorHex == null) this.colorHex = "#DDF247";
        if (this.iconName == null) this.iconName = "shield";
    }
}
