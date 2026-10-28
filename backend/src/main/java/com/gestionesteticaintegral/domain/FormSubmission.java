package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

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
import jakarta.persistence.Table;

/** One dated set of answers for a client under a published form version. */
@Entity
@Table(name = "form_submissions")
public class FormSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_submissions_client"))
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "version_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_submissions_version"))
    private FormVersion version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attendance_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_submissions_attendance"))
    private Attendance attendance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "completed_by_user_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_submissions_author"))
    private User completedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FormSubmissionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @OneToMany(mappedBy = "submission", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FormAnswer> answers = new ArrayList<>();

    protected FormSubmission() {
        // Required by JPA.
    }

    public FormSubmission(Client client, FormVersion version, Attendance attendance,
            User completedBy, Instant createdAt) {
        this.client = Objects.requireNonNull(client, "Client is required");
        this.version = Objects.requireNonNull(version, "Form version is required");
        this.completedBy = Objects.requireNonNull(completedBy, "Author is required");
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
        if (version.getStatus() != FormVersionStatus.PUBLISHED) {
            throw new IllegalArgumentException("A new submission requires a published form version");
        }
        if (version.hasAttendanceSection() && attendance == null) {
            throw new IllegalArgumentException("Attendance-scoped fields require an attendance");
        }
        if (attendance != null && !sameClient(client, attendance.getBooking().getClient())) {
            throw new IllegalArgumentException("Attendance belongs to another client");
        }
        this.attendance = attendance;
        this.status = FormSubmissionStatus.DRAFT;
    }

    public FormAnswer answer(FormField field, JsonNode value, Instant recordedAt) {
        requireDraft();
        Objects.requireNonNull(field, "Form field is required");
        Objects.requireNonNull(recordedAt, "Recording time is required");
        if (recordedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Answer cannot precede submission creation");
        }
        if (!sameVersion(version, field.getSection().getVersion())) {
            throw new IllegalArgumentException("Field does not belong to the submitted version");
        }
        for (FormAnswer existing : answers) {
            if (sameField(existing.getField(), field)) {
                existing.updateValue(value, recordedAt);
                return existing;
            }
        }
        FormAnswer answer = new FormAnswer(this, field, value, recordedAt);
        answers.add(answer);
        return answer;
    }

    public void removeAnswer(FormField field) {
        requireDraft();
        Objects.requireNonNull(field, "Form field is required");
        if (!answers.removeIf(answer -> sameField(answer.getField(), field))) {
            throw new IllegalArgumentException("This field has no answer in the draft");
        }
    }

    public void submit(Instant submittedAt) {
        requireDraft();
        Objects.requireNonNull(submittedAt, "Submission time is required");
        if (submittedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Submission cannot precede creation");
        }
        for (FormSection section : version.getSections()) {
            for (FormField field : section.getFields()) {
                if (field.isRequired() && answers.stream()
                        .noneMatch(answer -> sameField(answer.getField(), field))) {
                    throw new IllegalStateException("Required field is unanswered: " + field.getFieldKey());
                }
            }
        }
        this.submittedAt = submittedAt;
        this.status = FormSubmissionStatus.SUBMITTED;
    }

    public void voidSubmission() {
        if (status == FormSubmissionStatus.VOIDED) {
            throw new IllegalStateException("Submission is already voided");
        }
        status = FormSubmissionStatus.VOIDED;
    }

    void requireDraft() {
        if (status != FormSubmissionStatus.DRAFT) {
            throw new IllegalStateException("Only a draft submission can be edited");
        }
    }

    private static boolean sameClient(Client first, Client second) {
        return first == second || first.getId() != null && first.getId().equals(second.getId());
    }

    private static boolean sameVersion(FormVersion first, FormVersion second) {
        return first == second || first.getId() != null && first.getId().equals(second.getId());
    }

    private static boolean sameField(FormField first, FormField second) {
        return first == second || first.getId() != null && first.getId().equals(second.getId());
    }

    public UUID getId() { return id; }
    public Client getClient() { return client; }
    public FormVersion getVersion() { return version; }
    public Attendance getAttendance() { return attendance; }
    public User getCompletedBy() { return completedBy; }
    public FormSubmissionStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public List<FormAnswer> getAnswers() { return Collections.unmodifiableList(answers); }
}
