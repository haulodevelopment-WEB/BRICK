package com.brick.project.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_document_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectDocumentHistory {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private ProjectDocument document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "editor_id", nullable = false)
    private User editor;

    @Column(name = "action", nullable = false, length = 30)
    private String action; // CREATED | EDITED

    @Column(name = "changed_fields", nullable = false, length = 255)
    private String changedFields;

    @Column(name = "previous_title", length = 255)
    private String previousTitle;

    @Column(name = "new_title", length = 255)
    private String newTitle;

    @Column(name = "previous_category", length = 50)
    private String previousCategory;

    @Column(name = "new_category", length = 50)
    private String newCategory;

    @Column(name = "previous_content", columnDefinition = "text")
    private String previousContent;

    @Column(name = "new_content", columnDefinition = "text")
    private String newContent;

    @CreationTimestamp
    @Column(name = "edited_at", nullable = false, updatable = false)
    private Instant editedAt;
}
