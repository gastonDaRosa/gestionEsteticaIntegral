-- Cédula de identidad opcional del cliente, para identificar al comprador en Mercado Pago.
-- Se guarda solo con números (7 u 8), sin puntos ni guion. No es única: no se agregan restricciones comerciales.
ALTER TABLE clients ADD COLUMN identity_document character varying(8);
ALTER TABLE clients ADD CONSTRAINT chk_clients_identity_document
    CHECK (identity_document IS NULL OR identity_document ~ '^[0-9]{7,8}$');
