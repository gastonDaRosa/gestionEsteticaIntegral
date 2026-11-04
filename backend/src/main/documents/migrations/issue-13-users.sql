-- CU06. Ejecutar antes del deploy cuando no se utilice ddl-auto=update.
BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS display_name varchar(200);
CREATE TABLE IF NOT EXISTS user_permissions (
    user_id uuid NOT NULL REFERENCES users(id),
    permission varchar(255) NOT NULL,
    PRIMARY KEY (user_id, permission),
    CONSTRAINT valid_user_permission CHECK (permission IN ('MANAGE_SERVICES', 'MANAGE_AGENDA'))
);
CREATE TABLE IF NOT EXISTS account_invitations (
    id uuid PRIMARY KEY,
    token_hash varchar(255) NOT NULL UNIQUE,
    user_id uuid NOT NULL REFERENCES users(id),
    email varchar(255),
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    enable_on_activation boolean NOT NULL DEFAULT false,
    email_change boolean NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS ix_account_invitations_user ON account_invitations(user_id);
CREATE INDEX IF NOT EXISTS ix_users_role_created ON users(role, created_at);
COMMIT;
