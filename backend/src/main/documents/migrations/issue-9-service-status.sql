-- Ejecutar con el backend detenido sobre la base existente.
-- Conserva servicios, relaciones y reservas; exige publicar explícitamente el catálogo anterior.
BEGIN;
ALTER TABLE IF EXISTS services
    ADD COLUMN IF NOT EXISTS status varchar(20) NOT NULL DEFAULT 'DRAFT'
    CHECK (status IN ('DRAFT', 'PUBLISHED', 'INACTIVE'));
COMMIT;
