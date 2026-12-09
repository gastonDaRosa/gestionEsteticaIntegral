CREATE TABLE public.mercado_pago_orders (
    id uuid NOT NULL PRIMARY KEY,
    booking_id uuid NOT NULL,
    payment_id uuid NOT NULL,
    idempotency_key uuid NOT NULL,
    external_order_id character varying(150),
    checkout_url character varying(2048),
    created_at timestamp(6) without time zone NOT NULL,
    CONSTRAINT uk_mp_orders_booking UNIQUE (booking_id),
    CONSTRAINT uk_mp_orders_payment UNIQUE (payment_id),
    CONSTRAINT uk_mp_orders_idempotency UNIQUE (idempotency_key),
    CONSTRAINT uk_mp_orders_external UNIQUE (external_order_id),
    CONSTRAINT ck_mp_orders_checkout_pair CHECK (
        (external_order_id IS NULL) = (checkout_url IS NULL)
    ),
    CONSTRAINT fk_mp_orders_booking FOREIGN KEY (booking_id) REFERENCES public.bookings(id),
    CONSTRAINT fk_mp_orders_payment FOREIGN KEY (payment_id) REFERENCES public.payments(id)
);
