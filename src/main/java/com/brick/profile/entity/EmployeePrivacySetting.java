package com.brick.profile.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Stores user-configurable visibility preferences per organization while mandatory
 * HR and private data restrictions remain enforced in the security layer.
 */
@Entity
@Table(
        name = "employee_privacy_settings",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_emp_privacy_org_user",
                columnNames = {"organization_id", "user_id"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmployeePrivacySetting {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "phone_visibility", nullable = false, length = 30)
    @Builder.Default
    private String phoneVisibility = "MANAGEMENT";

    @Column(name = "bio_visibility", nullable = false, length = 30)
    @Builder.Default
    private String bioVisibility = "ORGANIZATION";

    @Column(name = "email_visibility", nullable = false, length = 30)
    @Builder.Default
    private String emailVisibility = "ORGANIZATION";

    @Column(name = "date_of_birth_visibility", nullable = false, length = 30)
    @Builder.Default
    private String dateOfBirthVisibility = "PRIVATE";

    @Column(name = "address_visibility", nullable = false, length = 30)
    @Builder.Default
    private String addressVisibility = "PRIVATE";

    @Column(name = "emergency_contact_visibility", nullable = false, length = 30)
    @Builder.Default
    private String emergencyContactVisibility = "HR_ONLY";

    @Column(name = "performance_visibility", nullable = false, length = 30)
    @Builder.Default
    private String performanceVisibility = "MANAGEMENT";

    @Column(name = "documents_visibility", nullable = false, length = 30)
    @Builder.Default
    private String documentsVisibility = "EXPLICIT";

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
    }
}
