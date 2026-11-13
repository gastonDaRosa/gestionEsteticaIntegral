-- CU21: keep existing price/deposit values and all bookings intact.
ALTER TABLE services ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE services ADD COLUMN payment_mode varchar(20) NOT NULL DEFAULT 'DEPOSIT';
ALTER TABLE services ADD COLUMN deposit_type varchar(20) DEFAULT 'FIXED_AMOUNT';
ALTER TABLE services ADD COLUMN deposit_value numeric(12,2);
ALTER TABLE services ADD COLUMN transfer_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE services ADD COLUMN cash_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE services ADD COLUMN payment_conditions_configured boolean NOT NULL DEFAULT false;
UPDATE services SET deposit_value = current_deposit;
ALTER TABLE services ADD CONSTRAINT services_payment_conditions_check CHECK (
    (payment_mode = 'FULL_PAYMENT' AND deposit_type IS NULL AND deposit_value IS NULL)
    OR (payment_mode = 'DEPOSIT' AND deposit_type IS NOT NULL AND deposit_value IS NOT NULL
        AND ((deposit_type = 'FIXED_AMOUNT' AND deposit_value >= 0 AND deposit_value <= current_price)
             OR (deposit_type = 'PERCENTAGE' AND deposit_value > 0 AND deposit_value <= 100))));

CREATE TABLE payment_conditions_revisions (
    id uuid PRIMARY KEY,
    service_id uuid NOT NULL REFERENCES services(id),
    changed_by uuid REFERENCES users(id),
    changed_at timestamp NOT NULL,
    version bigint NOT NULL,
    snapshot varchar(2000) NOT NULL
);
CREATE INDEX payment_conditions_revisions_service_idx ON payment_conditions_revisions(service_id, changed_at DESC);
-- Imported baseline has no attributable administrator. Subsequent UI changes record the authenticated user.
INSERT INTO payment_conditions_revisions(id, service_id, changed_at, version, snapshot)
SELECT gen_random_uuid(), id, CURRENT_TIMESTAMP, 0,
       'Imported baseline: price=' || current_price || ';deposit=' || current_deposit
FROM services;

ALTER TABLE bookings ADD COLUMN requested_payment_amount numeric(12,2);
ALTER TABLE bookings ADD COLUMN payment_choice varchar(20);
ALTER TABLE bookings ADD COLUMN payment_conditions_snapshot varchar(2000);
-- Historical transfer requests retain their previous amount semantics.
UPDATE bookings SET requested_payment_amount = CASE WHEN agreed_deposit > 0 THEN agreed_deposit ELSE agreed_price END;
ALTER TABLE bookings ADD CONSTRAINT bookings_requested_amount_check CHECK (
    requested_payment_amount >= 0 AND requested_payment_amount <= agreed_price);
ALTER TABLE bookings ADD CONSTRAINT bookings_payment_choice_check CHECK (payment_choice IN ('DEPOSIT', 'FULL'));
ALTER TABLE bookings DROP CONSTRAINT bookings_payment_method_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_payment_method_check CHECK (
    payment_method IN ('MERCADO_PAGO', 'BANK_TRANSFER', 'CASH', 'NO_UPFRONT'));
ALTER TABLE bookings DROP CONSTRAINT bookings_status_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_status_check CHECK (status IN (
    'PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL', 'PENDING_ADMIN_APPROVAL',
    'CONFIRMED', 'EXPIRED', 'PAYMENT_REJECTED', 'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS',
    'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW'));
