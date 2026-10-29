package com.gestionesteticaintegral.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Ordered group of fields within a single version of a form. */
@Entity
@Table(name = "form_sections",
        uniqueConstraints = @UniqueConstraint(name = "uk_form_sections_version_position",
                columnNames = { "version_id", "position" }))
public class FormSection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "version_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_sections_version"))
    private FormVersion version;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "position", nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 20)
    private FormScope scope;

    @OneToMany(mappedBy = "section", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<FormField> fields = new ArrayList<>();

    protected FormSection() {
        // Required by JPA.
    }

    public FormSection(FormVersion version, String title, int position, FormScope scope) {
        this.version = Objects.requireNonNull(version, "Form version is required");
        setDefinition(title, position, scope);
        version.addSection(this);
    }

    public void updateDefinition(String title, int position, FormScope scope) {
        requireDraft();
        for (FormSection other : version.getSections()) {
            if (other != this && other.position == position) {
                throw new IllegalArgumentException("Section position is already used in this version");
            }
        }
        setDefinition(title, position, scope);
    }

    private void setDefinition(String title, int position, FormScope scope) {
        if (title == null || title.isBlank() || title.trim().length() > 150) {
            throw new IllegalArgumentException("Section title is required and must fit in 150 characters");
        }
        if (position <= 0) {
            throw new IllegalArgumentException("Section position must be positive");
        }
        this.title = title.trim();
        this.position = position;
        this.scope = Objects.requireNonNull(scope, "Section scope is required");
    }

    void addField(FormField field) {
        requireDraft();
        if (version.hasFieldKey(field.getFieldKey())) {
            throw new IllegalArgumentException("Field key is already used in this version");
        }
        for (FormField other : fields) {
            if (other.getPosition() == field.getPosition()) {
                throw new IllegalArgumentException("Field position is already used in this section");
            }
        }
        fields.add(field);
    }

    public void removeField(FormField field) {
        requireDraft();
        if (!fields.remove(field)) {
            throw new IllegalArgumentException("Field does not belong to this section");
        }
    }

    void requireDraft() {
        if (!version.isEditable()) {
            throw new IllegalStateException("Published or retired form versions cannot be edited");
        }
    }

    boolean hasPosition(int candidate, FormField except) {
        return fields.stream().anyMatch(field -> field != except && field.getPosition() == candidate);
    }

    public UUID getId() { return id; }
    public FormVersion getVersion() { return version; }
    public String getTitle() { return title; }
    public int getPosition() { return position; }
    public FormScope getScope() { return scope; }
    public List<FormField> getFields() { return Collections.unmodifiableList(fields); }
}
