package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;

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

/** The value of one field in a submitted form snapshot. */
@Entity
@Table(name = "form_answers",
        uniqueConstraints = @UniqueConstraint(name = "uk_form_answers_submission_field",
                columnNames = { "submission_id", "field_id" }))
public class FormAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_answers_submission"))
    private FormSubmission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "field_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_answers_field"))
    private FormField field;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "value_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode valueJson;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected FormAnswer() {
        // Required by JPA.
    }

    FormAnswer(FormSubmission submission, FormField field, JsonNode value, Instant recordedAt) {
        this.submission = Objects.requireNonNull(submission, "Form submission is required");
        this.field = Objects.requireNonNull(field, "Form field is required");
        updateValue(value, recordedAt);
    }

    void updateValue(JsonNode value, Instant recordedAt) {
        submission.requireDraft();
        Objects.requireNonNull(recordedAt, "Recording time is required");
        field.validateValue(value);
        this.valueJson = value.deepCopy();
        this.recordedAt = recordedAt;
    }

    public UUID getId() { return id; }
    public FormSubmission getSubmission() { return submission; }
    public FormField getField() { return field; }
    public JsonNode getValueJson() { return valueJson.deepCopy(); }
    public Instant getRecordedAt() { return recordedAt; }
}
