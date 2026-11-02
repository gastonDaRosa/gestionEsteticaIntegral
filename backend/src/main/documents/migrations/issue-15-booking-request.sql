-- CU02: idempotency columns for autonomous booking requests.
-- Reference SQL for PostgreSQL; include in Flyway when schema migrations are adopted.
BEGIN;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS request_key uuid;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS request_signature varchar(128);
CREATE UNIQUE INDEX IF NOT EXISTS uk_bookings_client_request_key
    ON bookings (client_id, request_key)
    WHERE request_key IS NOT NULL;
COMMIT;