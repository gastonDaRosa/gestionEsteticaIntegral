-- CU20: agenda única del centro. Ejecutar con el backend detenido.
-- No modifica tablas de profesionales, servicios, usuarios ni reservas.
BEGIN;
CREATE TABLE IF NOT EXISTS agenda_configuration (
    id bigint PRIMARY KEY CHECK (id = 1),
    version bigint NOT NULL,
    definition text NOT NULL
);
-- Se crea la fila al confirmar la primera configuración desde la interfaz.
COMMIT;
