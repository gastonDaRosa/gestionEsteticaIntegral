-- Solicitud de creación de cada intento de Mercado Pago, tal como se envía a POST /v1/orders.
-- Se guarda antes de la primera llamada y se reutiliza en cada reintento con la misma clave idempotente,
-- para que un cambio posterior del cliente o de la configuración no altere la solicitud.
-- Los intentos anteriores quedan en NULL: no se reconstruye un contenido que pudo enviarse con otros datos.
-- No contiene tokens, firmas ni cabeceras.
ALTER TABLE mercado_pago_orders ADD COLUMN request_body text;
