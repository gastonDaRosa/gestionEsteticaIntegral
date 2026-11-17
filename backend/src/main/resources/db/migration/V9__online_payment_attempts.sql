-- Keep historical orders and allow one unresolved attempt per booking.
ALTER TABLE mercado_pago_orders DROP CONSTRAINT uk_mp_orders_booking;
ALTER TABLE mercado_pago_orders
    ADD COLUMN attempt_number integer NOT NULL DEFAULT 1,
    ADD COLUMN attempt_status varchar(30),
    ADD COLUMN concept varchar(150),
    ADD COLUMN expires_at timestamp(6) without time zone,
    ADD COLUMN status_detail varchar(500);

UPDATE mercado_pago_orders o SET
    attempt_status = CASE
        WHEN p.status IN ('APPROVED', 'APPROVED_BUT_BLOCKED', 'REFUNDED', 'COMPENSATED') THEN 'APPROVED'
        WHEN p.status = 'REJECTED' THEN 'REJECTED'
        WHEN o.checkout_url IS NOT NULL THEN 'CHECKOUT_READY'
        ELSE 'OUTCOME_UNKNOWN' END,
    concept = s.name,
    expires_at = COALESCE(b.held_until, o.created_at + interval '12 hours')
FROM payments p, bookings b, professional_services ps, services s
WHERE p.id = o.payment_id AND b.id = o.booking_id
    AND ps.id = b.professional_service_id AND s.id = ps.service_id;

ALTER TABLE mercado_pago_orders
    ALTER COLUMN attempt_status SET NOT NULL,
    ALTER COLUMN concept SET NOT NULL,
    ALTER COLUMN expires_at SET NOT NULL,
    ADD CONSTRAINT ck_mp_attempt_status CHECK (attempt_status IN
        ('PREPARING', 'CHECKOUT_READY', 'PROCESSING', 'OUTCOME_UNKNOWN',
         'TECHNICAL_ERROR', 'APPROVED', 'REJECTED', 'CANCELLED'));
CREATE UNIQUE INDEX uk_mp_orders_active_booking ON mercado_pago_orders (booking_id)
    WHERE attempt_status IN ('PREPARING', 'CHECKOUT_READY', 'PROCESSING', 'OUTCOME_UNKNOWN', 'TECHNICAL_ERROR');
CREATE INDEX ix_mp_orders_booking_history ON mercado_pago_orders (booking_id, created_at DESC, id DESC);

ALTER TABLE mercado_pago_orders ADD CONSTRAINT uk_mp_orders_sequence UNIQUE (booking_id, attempt_number);
CREATE UNIQUE INDEX uk_mp_orders_approved_booking ON mercado_pago_orders (booking_id)
    WHERE attempt_status = 'APPROVED';
