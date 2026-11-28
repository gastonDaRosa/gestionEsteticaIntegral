-- Fotos de un servicio (hasta 5). La de posición 0 es la portada del catálogo.
-- El archivo se guarda en disco con un nombre generado; acá solo queda la referencia.
CREATE TABLE service_images (
    id           UUID         NOT NULL PRIMARY KEY,
    service_id   UUID         NOT NULL,
    file_name    VARCHAR(80)  NOT NULL,
    content_type VARCHAR(30)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    position     INTEGER      NOT NULL,
    created_at   TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_service_images_service FOREIGN KEY (service_id)
        REFERENCES services (id) ON DELETE CASCADE,
    CONSTRAINT uk_service_images_file_name UNIQUE (file_name),
    -- Diferida para poder reordenar dentro de una transacción sin choques intermedios.
    CONSTRAINT uk_service_images_position UNIQUE (service_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_service_images_position CHECK (position BETWEEN 0 AND 4),
    CONSTRAINT ck_service_images_size CHECK (size_bytes > 0)
);

CREATE INDEX idx_service_images_service ON service_images (service_id, position);
