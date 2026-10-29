package com.gestionesteticaintegral.domain;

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

/** Approved answer to a frequent question, optionally about one treatment. */
@Entity
@Table(name = "frequent_content")
public class FrequentContent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", foreignKey = @ForeignKey(name = "fk_frequent_content_service"))
    private TreatmentService service;

    @Column(name = "topic", nullable = false, length = 150)
    private String topic;

    @Column(name = "answer", nullable = false, columnDefinition = "text")
    private String answer;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected FrequentContent() {
        // Required by JPA.
    }

    public FrequentContent(TreatmentService service, String topic, String answer) {
        this.service = service;
        update(topic, answer);
        this.active = true;
    }

    public void update(String topic, String answer) {
        this.topic = requireText(topic, "Topic", 150);
        this.answer = requireText(answer, "Answer", 10000);
    }

    public void deactivate() { this.active = false; }
    public void activate() { this.active = true; }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " is required and must fit in " + maxLength + " characters");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public TreatmentService getService() { return service; }
    public String getTopic() { return topic; }
    public String getAnswer() { return answer; }
    public boolean isActive() { return active; }
}
