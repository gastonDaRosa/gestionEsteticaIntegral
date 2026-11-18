CREATE TABLE online_payment_continuations (
    id uuid PRIMARY KEY, order_id uuid NOT NULL UNIQUE REFERENCES mercado_pago_orders(id),
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'REVIEW')),
    attempts integer NOT NULL DEFAULT 0, next_attempt_at timestamp(6) NOT NULL,
    last_error varchar(500), created_at timestamp(6) NOT NULL
);
CREATE INDEX ix_online_payment_continuations_due ON online_payment_continuations(next_attempt_at) WHERE status = 'PENDING';
CREATE TABLE online_payment_notices (
    id uuid PRIMARY KEY, order_id uuid NOT NULL REFERENCES mercado_pago_orders(id),
    event_type varchar(100) NOT NULL, completed boolean NOT NULL DEFAULT false,
    attempts integer NOT NULL DEFAULT 0, next_attempt_at timestamp(6) NOT NULL,
    last_error varchar(500), created_at timestamp(6) NOT NULL,
    UNIQUE (order_id, event_type)
);
CREATE INDEX ix_online_payment_notices_due ON online_payment_notices(next_attempt_at) WHERE completed = false;
CREATE TABLE online_payment_verifications (
    id uuid PRIMARY KEY, order_id uuid REFERENCES mercado_pago_orders(id),
    external_order_id varchar(150), result varchar(50) NOT NULL, remote_status varchar(50),
    remote_detail varchar(150), remote_amount numeric(12,2), remote_currency varchar(10),
    detail varchar(500) NOT NULL, review_required boolean NOT NULL, created_at timestamp(6) NOT NULL
);
CREATE INDEX ix_online_payment_verifications_order ON online_payment_verifications(external_order_id, created_at DESC);
CREATE INDEX ix_online_payment_verifications_review ON online_payment_verifications(created_at DESC) WHERE review_required;
-- Preserve terminal history; recover any legacy approval not followed by confirmation.
INSERT INTO online_payment_continuations (id, order_id, status, next_attempt_at, created_at)
SELECT gen_random_uuid(), o.id,
    CASE WHEN b.status IN ('CONFIRMED', 'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW') THEN 'CONFIRMED'
         WHEN p.status IN ('APPROVED_BUT_BLOCKED', 'REFUNDED', 'COMPENSATED') THEN 'REVIEW'
         ELSE 'PENDING' END, (CURRENT_TIMESTAMP AT TIME ZONE 'America/Montevideo'), (CURRENT_TIMESTAMP AT TIME ZONE 'America/Montevideo')
FROM mercado_pago_orders o JOIN payments p ON p.id = o.payment_id JOIN bookings b ON b.id = o.booking_id
WHERE p.status IN ('APPROVED', 'APPROVED_BUT_BLOCKED', 'REFUNDED', 'COMPENSATED');
