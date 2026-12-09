package com.gestionesteticaintegral.domain;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Reusable form definition, either general or associated with one treatment. */
@Entity
@Table(name = "form_templates",
        uniqueConstraints = @UniqueConstraint(name = "uk_form_templates_code", columnNames = "code"))
public class FormTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, updatable = false, length = 80)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_templates_service"))
    private TreatmentService service;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected FormTemplate() {
        // Required by JPA.
    }

    public FormTemplate(String code, String name, TreatmentService service) {
        this.code = requireText(code, "Template code", 80).toUpperCase(Locale.ROOT);
        this.name = requireText(name, "Template name", 150);
        this.service = service;
        this.active = true;
    }

    public void rename(String name) {
        this.name = requireText(name, "Template name", 150);
    }

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " is required and must fit in " + maxLength + " characters");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public TreatmentService getService() { return service; }
    public boolean isActive() { return active; }
}
