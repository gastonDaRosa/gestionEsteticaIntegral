-- Reemplaza el booleano email_change por un propósito, para sumar la recuperación de acceso (CU07).
ALTER TABLE account_invitations ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'INVITATION';
UPDATE account_invitations SET purpose = 'EMAIL_CHANGE' WHERE email_change = true;
ALTER TABLE account_invitations ADD CONSTRAINT ck_account_invitations_purpose CHECK (purpose IN ('INVITATION','EMAIL_CHANGE','PASSWORD_RESET'));
ALTER TABLE account_invitations DROP COLUMN email_change;
ALTER TABLE account_invitations ALTER COLUMN purpose DROP DEFAULT;
