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
@Table(name = "user_login_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserLoginEvent {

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserSession session;

    @Column(name = "auth_event_key", nullable = false, unique = true, length = 128)
    private String authEventKey;

    @Column(name = "event_type", nullable = false, length = 30)
    @Builder.Default
    private String eventType = "LOGIN_SUCCESS";

    @Column(name = "login_at", nullable = false)
    private Instant loginAt;

    @Column(name = "timezone_at_login", nullable = false, length = 80)
    @Builder.Default
    private String timezoneAtLogin = "Asia/Kolkata";

    @Column(name = "authentication_method", nullable = false, length = 30)
    @Builder.Default
    private String authenticationMethod = "PASSWORD";

    @Column(name = "device_type", length = 40)
    private String deviceType;

    @Column(name = "browser", length = 100)
    private String browser;

    @Column(name = "operating_system", length = 100)
    private String operatingSystem;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "location_estimate", length = 150)
    private String locationEstimate;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.authEventKey == null || this.authEventKey.isBlank()) this.authEventKey = UUID.randomUUID().toString();
        if (this.eventType == null || this.eventType.isBlank()) this.eventType = "LOGIN_SUCCESS";
        if (this.loginAt == null) this.loginAt = Instant.now();
        if (this.timezoneAtLogin == null || this.timezoneAtLogin.isBlank()) this.timezoneAtLogin = "Asia/Kolkata";
        if (this.authenticationMethod == null || this.authenticationMethod.isBlank()) this.authenticationMethod = "PASSWORD";
    }
}
