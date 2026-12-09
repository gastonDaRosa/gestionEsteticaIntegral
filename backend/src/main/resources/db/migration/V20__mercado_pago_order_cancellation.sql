-- Cancelación de órdenes impagas de Mercado Pago al vencer o cancelar la reserva.
-- Se pide en la misma transacción que cambia la reserva y se ejecuta después del commit, con reintentos.
ALTER TABLE mercado_pago_orders
    ADD COLUMN cancel_requested_at timestamp(6) without time zone,
    ADD COLUMN cancel_idempotency_key uuid,
    ADD COLUMN cancel_attempts integer NOT NULL DEFAULT 0,
    ADD COLUMN cancel_next_attempt_at timestamp(6) without time zone,
    ADD COLUMN cancel_finished_at timestamp(6) without time zone,
    ADD COLUMN cancel_result character varying(30),
    ADD COLUMN cancel_last_error character varying(500);

CREATE INDEX ix_mp_orders_cancel_due ON mercado_pago_orders (cancel_next_attempt_at)
    WHERE cancel_requested_at IS NOT NULL AND cancel_finished_at IS NULL;
