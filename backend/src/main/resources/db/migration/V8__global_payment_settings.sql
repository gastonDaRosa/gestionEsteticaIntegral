CREATE TABLE payment_settings (
    id varchar(255) PRIMARY KEY,
    transfer_enabled boolean NOT NULL,
    cash_enabled boolean NOT NULL,
    mercado_pago_enabled boolean NOT NULL,
    payment_hold_hours integer NOT NULL CHECK (payment_hold_hours > 0),
    approval_hold_hours integer NOT NULL CHECK (approval_hold_hours > 0),
    revision bigint NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0
);

-- Preserve the enabled methods when moving from per-service to global settings.
INSERT INTO payment_settings (id, transfer_enabled, cash_enabled, mercado_pago_enabled,
    payment_hold_hours, approval_hold_hours)
SELECT 'MAIN', COALESCE(bool_or(transfer_enabled), false), COALESCE(bool_or(cash_enabled), false),
    COALESCE(bool_or(mercado_pago_enabled), false), 12, 24 FROM services;
