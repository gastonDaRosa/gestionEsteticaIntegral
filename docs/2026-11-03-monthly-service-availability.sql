-- Aplicar una vez a bases PostgreSQL existentes antes de crear reglas mensuales.
-- Una fila sin week_of_month conserva su comportamiento semanal.
-- Incorporar este cambio a Flyway cuando se complete la tarea #103.
ALTER TABLE recurring_service_availabilities
    ADD COLUMN IF NOT EXISTS week_of_month integer;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'recurring_service_availabilities'::regclass
          AND conname = 'recurring_service_availabilities_week_of_month_check'
    ) THEN
        ALTER TABLE recurring_service_availabilities
            ADD CONSTRAINT recurring_service_availabilities_week_of_month_check
            CHECK (week_of_month IS NULL OR week_of_month BETWEEN 1 AND 5);
    END IF;
END $$;
