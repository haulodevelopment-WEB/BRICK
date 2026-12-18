package com.brick.calendar.entity;

import com.brick.calendar.enums.CalendarProvider;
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
@Table(name = "calendar_oauth_states")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarOAuthState {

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

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 30)
    @Builder.Default
    private CalendarProvider provider = CalendarProvider.GOOGLE;

    @Column(name = "state_token", nullable = false, unique = true, length = 128)
    private String stateToken;

    @Column(name = "code_verifier", nullable = false, length = 255)
    private String codeVerifier;

    @Column(name = "redirect_after_connect", length = 255)
    private String redirectAfterConnect;

    @Column(name = "redirect_uri_used", length = 500)
    private String redirectUriUsed;

    @Column(name = "requested_read", nullable = false)
    @Builder.Default
    private boolean requestedRead = true;

    @Column(name = "requested_write", nullable = false)
    @Builder.Default
    private boolean requestedWrite = true;

    @Column(name = "requested_delete", nullable = false)
    @Builder.Default
    private boolean requestedDelete = false;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
    }
}
