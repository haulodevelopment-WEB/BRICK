package com.brick.profile.entity;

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
@Table(name = "user_login_failures")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserLoginFailure {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "attempted_identifier_hash", nullable = false, length = 128)
    private String attemptedIdentifierHash;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    @Column(name = "failure_reason_code", nullable = false, length = 60)
    private String failureReasonCode;

    @Column(name = "authentication_method", nullable = false, length = 30)
    @Builder.Default
    private String authenticationMethod = "PASSWORD";

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.attemptedAt == null) this.attemptedAt = Instant.now();
        if (this.authenticationMethod == null || this.authenticationMethod.isBlank()) this.authenticationMethod = "PASSWORD";
    }
}
