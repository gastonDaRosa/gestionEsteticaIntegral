package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A numbered snapshot of a form template. Published versions are never
 * edited; changes to sections or fields require a new draft version.
 */
@Entity
@Table(name = "form_versions",
        uniqueConstraints = @UniqueConstraint(name = "uk_form_versions_template_number",
                columnNames = { "template_id", "version_number" }))
public class FormVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_versions_template"))
    private FormTemplate template;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FormVersionStatus status;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected FormVersion() {
        // Required by JPA.
    }

    public FormVersion(FormTemplate template, int versionNumber) {
        this.template = Objects.requireNonNull(template, "Form template is required");
        if (versionNumber <= 0) {
            throw new IllegalArgumentException("Version number must be positive");
        }
        this.versionNumber = versionNumber;
        this.status = FormVersionStatus.DRAFT;
    }

    /**
     * The application service must validate the version's sections and fields
     * before calling this method.
     */
    public void publish(Instant publishedAt) {
        Objects.requireNonNull(publishedAt, "Publication time is required");
        if (status != FormVersionStatus.DRAFT) {
            throw new IllegalStateException("Only a draft form version can be published");
        }
        if (!template.isActive()) {
            throw new IllegalStateException("An inactive form template cannot be published");
        }
        this.status = FormVersionStatus.PUBLISHED;
        this.publishedAt = publishedAt;
    }

    public void retire() {
        if (status != FormVersionStatus.PUBLISHED) {
            throw new IllegalStateException("Only a published form version can be retired");
        }
        this.status = FormVersionStatus.RETIRED;
    }

    public boolean isEditable() {
        return status == FormVersionStatus.DRAFT;
    }

    public UUID getId() { return id; }
    public FormTemplate getTemplate() { return template; }
    public int getVersionNumber() { return versionNumber; }
    public FormVersionStatus getStatus() { return status; }
    public Instant getPublishedAt() { return publishedAt; }
}
