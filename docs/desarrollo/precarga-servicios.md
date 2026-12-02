# Precarga del catálogo

Flyway aplica la migración V16 al arrancar el backend. Con el perfil local `dev` la carga está habilitada por defecto. El workflow de Azure la habilita para la rama `dev` y la deshabilita para `main`. Flyway registra V16 una vez por base, incluso si se ejecutó con la carga deshabilitada. El valor de `SEED_INITIAL_SERVICES` debe estar configurado antes del primer arranque con V16.

La migración incorpora los 43 tratamientos acordados en estado publicado. Inserta los faltantes y conserva los servicios con el mismo nombre, comparado sin distinguir mayúsculas ni espacios en los extremos. Conserva las descripciones disponibles, almacena cero cuando no se informó seña y omite las fichas sin precio, las categorías y las cuponeras. Para que se puedan reservar, deben estar asociados a un profesional con disponibilidad.

## Orden del despliegue en dev

1. Confirmar que la Container App y PostgreSQL corresponden a dev y respaldar la base.
2. Consultar la fila de V16 en `flyway_schema_history`. Si V16 ya figura aplicada, verificar el checksum y el contenido del cat?logo. Un despliegue no reaplica V16.
3. Ejecutar la limpieza revisada de servicios de prueba antes de desplegar, especialmente si hay nombres que coinciden con V16.
4. Confirmar que existe la cuenta ADMIN `leniza@demo.example` en dev. El workflow habilita la asociaci?n de Leniza sin un secreto adicional. Consultar la [gu?a de usuarios demo](demo-users.md#profesional-leniza-en-dev).
5. Desplegar backend y frontend desde dev. Verificar el login en `/admin` y que Leniza est? asociada a todos los servicios publicados.

## Limpieza puntual de datos de prueba

Ejecutá la limpieza únicamente en la base local o en la base del ambiente desplegado desde `dev`. Identificá primero los UUID de prueba en cada base. La auditoría de condiciones de pago cuenta como referencia y se conserva. Si un servicio de prueba debe conservarse por sus referencias y tiene el mismo nombre que uno de la precarga, V16 conserva ese registro aunque esté inactivo. Revisá ese caso antes del primer arranque con V16.

```sql
SELECT id, name, status, duration_minutes, current_price, current_deposit
FROM public.services
ORDER BY name, id;
```

En la misma sesión, completá la lista con los UUID revisados. La transacción deja en estado inactivo los seleccionados con dependencias y borra los demás. Revisá las filas devueltas y, para aplicar el cambio, ejecutá el bloque con `COMMIT` como última instrucción. El bloque de ejemplo termina en `ROLLBACK` para previsualizar.

```sql
BEGIN;

-- Evita que cambien las referencias de agenda durante la limpieza.
LOCK TABLE public.agenda_configuration IN SHARE MODE;

CREATE TEMP TABLE selected_test_services (id uuid PRIMARY KEY) ON COMMIT DROP;
-- Agregar aquí los UUID verificados para esta base.
-- INSERT INTO selected_test_services (id) VALUES ('uuid-verificado');

-- Bloquea las filas elegidas antes de comprobar sus referencias.
SELECT s.id, s.name
FROM public.services s
JOIN selected_test_services selected ON selected.id = s.id
ORDER BY s.id
FOR UPDATE OF s;

CREATE TEMP TABLE test_services_with_references ON COMMIT DROP AS
SELECT selected.id
FROM selected_test_services selected
WHERE EXISTS (SELECT 1 FROM public.professional_services r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.form_templates r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.frequent_content r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.voucher_lines r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.voucher_type_services r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.payment_conditions_revisions r WHERE r.service_id = selected.id)
   OR EXISTS (SELECT 1 FROM public.service_images r WHERE r.service_id = selected.id)
   OR EXISTS (
       SELECT 1 FROM public.agenda_configuration r
       WHERE strpos(lower(r.definition), selected.id::text) > 0
   );

UPDATE public.services s
SET status = 'INACTIVE', version = version + 1
FROM test_services_with_references r
WHERE s.id = r.id AND s.status <> 'INACTIVE'
RETURNING s.id, s.name, s.status;

DELETE FROM public.services s
USING selected_test_services selected
WHERE s.id = selected.id
  AND NOT EXISTS (SELECT 1 FROM test_services_with_references r WHERE r.id = s.id)
RETURNING s.id, s.name;

ROLLBACK;
```
