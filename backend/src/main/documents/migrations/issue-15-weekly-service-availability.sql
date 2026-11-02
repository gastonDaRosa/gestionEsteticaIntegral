-- CU02/CU01: recurring weekly windows for any professional treatment offering.
-- Reference SQL for PostgreSQL; include it in Flyway when schema migrations are adopted.
BEGIN;
CREATE TABLE IF NOT EXISTS recurring_service_availabilities (
    id uuid PRIMARY KEY,
    professional_service_id uuid NOT NULL,
    weekday integer NOT NULL,
    start_time time NOT NULL,
    end_time time NOT NULL,
    effective_from date NOT NULL,
    effective_until date,
    exclusive_for_professional boolean NOT NULL,
    published boolean NOT NULL,
    CONSTRAINT fk_recurring_service_availabilities_offering
        FOREIGN KEY (professional_service_id) REFERENCES professional_services(id),
    CONSTRAINT ck_recurring_service_weekday CHECK (weekday BETWEEN 1 AND 7),
    CONSTRAINT ck_recurring_service_hours CHECK (start_time < end_time),
    CONSTRAINT ck_recurring_service_period
        CHECK (effective_until IS NULL OR effective_until >= effective_from)
);
CREATE INDEX IF NOT EXISTS idx_recurring_service_availability_lookup
    ON recurring_service_availabilities (professional_service_id, weekday, effective_from, effective_until)
    WHERE published = true;
COMMIT;