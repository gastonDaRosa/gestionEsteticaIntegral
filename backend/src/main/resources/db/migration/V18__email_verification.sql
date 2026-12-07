-- Verificación del correo en el registro con contraseña (CU04).
-- email_verified_at queda en NULL mientras la persona no abra el enlace del mail.
ALTER TABLE users ADD COLUMN email_verified_at timestamp(6) with time zone;

-- Cuentas existentes que ya demostraron ser dueñas del correo:
-- el personal (lo da de alta la administradora), las que entran con Google
-- (Google lo verificó) y las que usaron un enlace enviado a ese correo.
UPDATE users u SET email_verified_at = u.created_at
WHERE u.email_access IS NOT NULL
  AND (u.role <> 'CUSTOMER'
       OR EXISTS (SELECT 1 FROM access_identities a WHERE a.user_id = u.id AND a.provider = 'GOOGLE')
       OR EXISTS (SELECT 1 FROM account_invitations i
                  WHERE i.user_id = u.id AND i.used_at IS NOT NULL AND i.email = u.email_access));

ALTER TABLE account_invitations DROP CONSTRAINT ck_account_invitations_purpose;
ALTER TABLE account_invitations ADD CONSTRAINT ck_account_invitations_purpose
    CHECK (purpose IN ('INVITATION','EMAIL_CHANGE','PASSWORD_RESET','EMAIL_VERIFICATION'));
