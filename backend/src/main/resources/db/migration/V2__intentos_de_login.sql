-- Issue #98 (CU03, RNF de seguridad): bloqueo temporal tras logins fallidos consecutivos.
-- Una fila por email normalizado, exista o no la cuenta, para no revelar qué emails están registrados.
CREATE TABLE public.login_attempts (
    email character varying(254) NOT NULL,
    failed_count integer NOT NULL,
    last_failure_at timestamp(6) with time zone NOT NULL,
    locked_until timestamp(6) with time zone,
    CONSTRAINT login_attempts_pkey PRIMARY KEY (email),
    CONSTRAINT login_attempts_failed_count_check CHECK (failed_count >= 0)
);
