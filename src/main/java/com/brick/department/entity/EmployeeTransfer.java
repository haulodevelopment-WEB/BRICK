package com.brick.department.entity;

import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "employee_transfers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmployeeTransfer {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_department_id")
    private Department fromDepartment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_department_id", nullable = false)
    private Department toDepartment;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Column(name = "reason", nullable = false, length = 120)
    private String reason;

    @Column(name = "additional_notes", columnDefinition = "TEXT")
    private String additionalNotes;

    @Column(name = "previous_job_title", length = 150)
    private String previousJobTitle;

    @Column(name = "new_job_title", length = 150)
    private String newJobTitle;

    @Column(name = "department_role", nullable = false, length = 100)
    @Builder.Default
    private String departmentRole = "Member";

    @Column(name = "team_action", nullable = false, length = 50)
    @Builder.Default
    private String teamAction = "REMOVE_OLD_TEAMS";

    @Column(name = "affected_teams_json", columnDefinition = "TEXT")
    private String affectedTeamsJson;

    @Column(name = "affected_projects_json", columnDefinition = "TEXT")
    private String affectedProjectsJson;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_id")
    private User approvedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transferred_by_id")
    private User transferredBy;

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
