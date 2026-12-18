package com.brick.security.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "access_levels")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccessLevel {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 16)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "hierarchy_order", nullable = false, unique = true)
    private int hierarchyOrder;

    @Column(name = "default_membership_role", nullable = false, length = 30)
    private String defaultMembershipRole;

    @Column(name = "scope_type", nullable = false, length = 30)
    private String scopeType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
