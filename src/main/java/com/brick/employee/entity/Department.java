package com.brick.employee.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "departments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_departments_org_name", columnNames = {"organization_id", "name"}),
                @UniqueConstraint(name = "uk_departments_org_code", columnNames = {"organization_id", "department_code"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Department {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "department_code", nullable = false, length = 50)
    private String departmentCode;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "subtitle", length = 255)
    private String subtitle;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "category", length = 50)
    private String category;

    @Column(name = "icon", length = 80)
    private String icon;

    @Column(name = "cover_image_url", columnDefinition = "TEXT")
    private String coverImageUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_department_id")
    private Department parentDepartment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_head_id")
    private User departmentHead;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "head_employee_id")
    private Employee headEmployee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assistant_department_head_id")
    private Employee assistantDepartmentHead;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporting_manager_id")
    private Employee reportingManager;

    @Column(name = "visibility", nullable = false, length = 50)
    @Builder.Default
    private String visibility = "ORGANIZATION_WIDE";

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "ACTIVE";

    @Column(name = "allow_team_creation", nullable = false)
    @Builder.Default
    private Boolean allowTeamCreation = Boolean.TRUE;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "archived_by_id")
    private User archivedBy;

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
        if (this.sortOrder == null) {
            this.sortOrder = 0;
        }
        if (this.visibility == null || this.visibility.isBlank()) {
            this.visibility = "ORGANIZATION_WIDE";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "ACTIVE";
        }
        if (this.allowTeamCreation == null) {
            this.allowTeamCreation = Boolean.TRUE;
        }
        if (this.departmentCode == null || this.departmentCode.isBlank()) {
            String clean = (this.name != null ? this.name : "DEPT").replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
            String prefix = clean.length() >= 4 ? clean.substring(0, 4) : (clean + "DEPT").substring(0, 4);
            this.departmentCode = "DEPT-" + prefix + "-" + this.id.toString().substring(0, 4).toUpperCase();
        }
        if ((this.description == null || this.description.isBlank())) {
            this.description = (this.subtitle != null && !this.subtitle.isBlank()) ? this.subtitle : this.name;
        }
    }
}
