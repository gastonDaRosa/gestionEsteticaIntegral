-- Distingue una solicitud rechazada de un cobro rechazado o una cancelación.
ALTER TABLE public.bookings DROP CONSTRAINT bookings_status_check;
ALTER TABLE public.bookings ADD CONSTRAINT bookings_status_check CHECK (
    status IN ('PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL',
        'PENDING_ADMIN_APPROVAL', 'CONFIRMED', 'EXPIRED', 'PAYMENT_REJECTED', 'CASH_REJECTED', 'CANCELLED_BY_CLIENT',
        'CANCELLED_BY_BUSINESS', 'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW')
);
