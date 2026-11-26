-- Conserva el evento de cancelación aunque falte un teléfono de contacto.
ALTER TABLE notifications ALTER COLUMN destination_phone DROP NOT NULL;
ALTER TABLE notifications ADD CONSTRAINT notifications_destination_required
    CHECK (destination_phone IS NOT NULL OR event_type = 'BOOKING_CANCELLED_BY_BUSINESS');
