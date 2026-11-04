-- Aplicar una vez a bases PostgreSQL creadas antes de agregar CENTER_HOURS.
-- Conservar esta modificación al incorporar Flyway (#103).
ALTER TABLE professional_services
    DROP CONSTRAINT IF EXISTS professional_services_availability_mode_check;

ALTER TABLE professional_services
    ADD CONSTRAINT professional_services_availability_mode_check
    CHECK (availability_mode IN ('CENTER_HOURS', 'GENERAL', 'SPECIFIC_WINDOWS'));
