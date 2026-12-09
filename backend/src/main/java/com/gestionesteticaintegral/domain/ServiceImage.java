package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Una foto de un servicio del catálogo. La posición 0 es la portada. */
@Entity
@Table(name = "service_images")
public class ServiceImage {
    public static final int MAX_PER_SERVICE = 5;
    private static final Set<String> CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    // El id se asigna antes de guardar porque también nombra el archivo en disco.
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_service_images_service"))
    private TreatmentService service;

    @Column(name = "file_name", nullable = false, updatable = false, length = 80)
    private String fileName;

    @Column(name = "content_type", nullable = false, updatable = false, length = 30)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ServiceImage() {
        // Requerido por JPA.
    }

    public ServiceImage(UUID id, TreatmentService service, String fileName, String contentType,
            long sizeBytes, int position, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "El id es obligatorio");
        this.service = Objects.requireNonNull(service, "El servicio es obligatorio");
        this.fileName = Objects.requireNonNull(fileName, "El archivo es obligatorio");
        if (!CONTENT_TYPES.contains(contentType))
            throw new IllegalArgumentException("Tipo de imagen no admitido");
        if (sizeBytes <= 0) throw new IllegalArgumentException("La imagen está vacía");
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        moveTo(position);
        this.createdAt = Objects.requireNonNull(createdAt, "La fecha es obligatoria");
    }

    public void moveTo(int position) {
        if (position < 0 || position >= MAX_PER_SERVICE)
            throw new IllegalArgumentException("Posición de imagen inválida");
        this.position = position;
    }

    public UUID getId() { return id; }
    public TreatmentService getService() { return service; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public int getPosition() { return position; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
