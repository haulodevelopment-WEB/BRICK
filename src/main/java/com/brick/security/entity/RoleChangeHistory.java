package com.brick.security.entity;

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
@Table(name = "role_change_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleChangeHistory {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private OrgRole role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User actor;

    @Column(name = "action_type", nullable = false, length = 30)
    private String actionType;

    @Column(name = "previous_summary", columnDefinition = "TEXT")
    private String previousSummary;

    @Column(name = "new_summary", columnDefinition = "TEXT")
    private String newSummary;

    @Column(name = "permissions_added", columnDefinition = "TEXT")
    private String permissionsAdded;

    @Column(name = "permissions_removed", columnDefinition = "TEXT")
    private String permissionsRemoved;

    @Column(name = "affected_user_count", nullable = false)
    @Builder.Default
    private Integer affectedUserCount = 0;

    @Column(name = "reason", length = 500)
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.affectedUserCount == null) this.affectedUserCount = 0;
    }
}
