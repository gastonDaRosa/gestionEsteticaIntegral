ALTER TABLE public.mercado_pago_orders
    ADD COLUMN external_reference character varying(64),
    ADD COLUMN amount numeric(12,2),
    ADD COLUMN currency character varying(3);

UPDATE public.mercado_pago_orders AS mpo
SET external_reference = mpo.booking_id::text,
    amount = payment.amount,
    currency = 'UYU'
FROM public.payments AS payment
WHERE payment.id = mpo.payment_id;

ALTER TABLE public.mercado_pago_orders
    ALTER COLUMN external_reference SET NOT NULL,
    ALTER COLUMN amount SET NOT NULL,
    ALTER COLUMN currency SET NOT NULL,
    ADD CONSTRAINT ck_mp_orders_amount_positive CHECK (amount > 0),
    ADD CONSTRAINT ck_mp_orders_currency_iso CHECK (currency ~ '^[A-Z]{3}$');
