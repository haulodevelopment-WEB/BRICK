package com.brick.project.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Project {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private ProjectStatus status = ProjectStatus.ACTIVE;

    @Column(name = "health", nullable = false, length = 30)
    @Builder.Default
    private String health = "ON_TRACK";

    @Column(name = "priority", nullable = false, length = 30)
    @Builder.Default
    private String priority = "MEDIUM";

    @Column(name = "project_type", length = 100)
    @Builder.Default
    private String projectType = "General";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(name = "project_code", length = 50)
    private String projectCode;

    @Column(name = "team_id")
    private UUID teamId;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "team_name", length = 150)
    private String teamName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_lead_id")
    private User teamLead;

    @Column(name = "cover_image_url", length = 500)
    private String coverImageUrl;

    @Column(name = "client_name", length = 200)
    private String clientName;

    @Column(name = "goals", columnDefinition = "TEXT")
    private String goals;

    @Column(name = "deliverables", columnDefinition = "TEXT")
    private String deliverables;

    @Column(name = "progress")
    @Builder.Default
    private Integer progress = 0;

    @Column(name = "visibility_scope", nullable = false, length = 40)
    @Builder.Default
    private String visibilityScope = "TEAM_RESTRICTED";

    @Column(name = "access_policy", nullable = false, length = 60)
    @Builder.Default
    private String accessPolicy = "ASSIGNED_TEAM_AND_MANAGEMENT";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "completed_at")
    private Instant completedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.status == null) {
            this.status = ProjectStatus.ACTIVE;
        }
        if (this.health == null) {
            this.health = "ON_TRACK";
        }
        if (this.priority == null) {
            this.priority = "MEDIUM";
        }
        if (this.projectType == null) {
            this.projectType = "General";
        }
        if (this.progress == null) {
            this.progress = 0;
        }
        if (this.visibilityScope == null || this.visibilityScope.isBlank()) {
            this.visibilityScope = "TEAM_RESTRICTED";
        }
        if (this.accessPolicy == null || this.accessPolicy.isBlank()) {
            this.accessPolicy = "ASSIGNED_TEAM_AND_MANAGEMENT";
        }
    }
}
