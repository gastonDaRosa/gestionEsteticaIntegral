# Mercado Pago: calidad de la integración

Estado de la integración Checkout Pro vía Orders frente al panel **Calidad de la
integración** de Mercado Pago, con lo que se cambió, lo que falta y la evidencia.

**Estado al 01/12/2026, rama `feature/reforzarIntegragrionMercadoPago`.**

- **Qué está verificado:** con pruebas automatizadas locales (PostgreSQL en
  Testcontainers y un cliente de Mercado Pago simulado) y, para la creación y la
  cancelación de órdenes, con consultas directas al ambiente Prueba (sección 5.1).
- **Qué falta:** los pagos aprobado y rechazado en el checkout, la verificación en
  Azure y la medición en el panel.
- **Puntaje:** no se promete un puntaje.
- **Checklist:** está incompleto (sección 2).

## 1. Integración actual

- **Producto:** Checkout Pro vía Orders. El backend crea la orden con
  `POST /v1/orders` (`type: online`, `processing_mode: manual`) y el frontend solo
  redirige a `checkout_url`.
- **Frontend:** no hay Bricks, MercadoPago.js ni Public Key.
- **Confirmación del pago:** solo el webhook firmado, con la verificación
  `GET /v1/orders/{id}`, confirma la reserva.
- **Ya existían:** `external_reference` (id de la reserva), `X-Idempotency-Key`,
  firma del webhook, conciliación administrativa y tratamiento de pagos tardíos.

## 2. Matriz del checklist

El panel informa **9 requisitos, 8 recomendaciones y 28 buenas prácticas**. Solo
se conocen los ítems visibles en las capturas del panel. Faltan **5 requisitos, 1
recomendación y 20 buenas prácticas**, que no se completan por suposición.

| Ítem (panel) | Tipo | Aplica | Estado | Evidencia o brecha |
| --- | --- | --- | --- | --- |
| Descripción, resumen de tarjeta (`config.statement_descriptor`) | Requisito | Sí | Pendiente | Falta el texto exacto. En Prueba se aceptaron 13, 22, 23 y 40 caracteres y tildes; lo que imprime cada emisor no está documentado |
| Email del comprador (`payer.email`) | Requisito | Sí | Implementado | `HttpMercadoPagoOrdersClientTest`. Todo cliente que puede pagar tiene email: el ingreso lo exige y Google lo exige verificado |
| Modo de captura "no automático" | Requisito | Sin confirmar | Pendiente | Hoy se envía `automatic`. Prueba acepta `automatic_async` y lo devuelve en la orden. Falta ver con un pago real qué estados y webhooks produce antes de cambiarlo |
| 3DS "Liability shift" | Requisito | Sin confirmar | Pendiente | Prueba acepta `config.online.transaction_security` (`on_fraud_risk`, `required`) y lo guarda en la orden. Eso no demuestra que el checkout lo aplique: falta observarlo en un pago |
| Nombre del pagador (`payer.first_name`) | Recomendación | Sí | Implementado | Ficha del cliente |
| Apellido del comprador (`payer.last_name`) | Recomendación | Sí | Implementado | Se envía si existe |
| Identificación del comprador (`payer.identification`) | Recomendación | Sí | Implementado | Cédula opcional (V19). `GET /v1/identification_types` para Uruguay devuelve `CI` (numérica, 7 a 8) y `Otro` (5 a 20), igual que la validación local. Prueba rechaza otros tipos con 400 |
| Fecha de registro (`additional_info.payer.registration_date`) | Recomendación | Sí | Implementado | Primer acceso al sitio (`access_identities.created_at`). Se omite si el cliente no tiene acceso |
| Categoría (`items.category_id`) | Recomendación | Sí | Pendiente | `/item_categories` no tiene una categoría de estética. Propuesta: `services` ("General services"). Prueba no valida el valor (acepta uno inexistente) |
| Descripción del ítem (`items.description`) | Recomendación | Sí | Implementado | "Seña – servicio" o "Pago total – servicio", según el pago cobrado |
| SDK de backend | Recomendación | Posible | Pendiente | Se mantiene el cliente HTTP. `sdk-java` 3.7.1 soporta Orders desde 3.3.0. Migrar implica reemplazar el cliente, el mapeo de errores, los mocks y una regresión completa |
| Código del producto (`items.external_code`) | Buena práctica | Sí | Implementado | Id del servicio |
| Teléfono del comprador (`payer.phone`) | Buena práctica | Sin confirmar | No se envía | Los teléfonos tienen formato libre y no se sabe si `area_code` es código de área o de país |
| Primera compra (`is_first_purchase_online`) | Buena práctica | Depende de la definición | Pendiente | Falta definir qué cuenta como compra |
| Fecha de la última compra (`last_purchase`) | Buena práctica | Depende de la definición | Pendiente | Ídem |
| Tipo de autenticación (`authentication_type`) | Buena práctica | Sin confirmar | Pendiente | La documentación solo muestra el ejemplo `MOBILE` |
| Pago aprobado | Buena práctica | Sí | Verificado en Azure dev | Sección 5.2. Corresponde a la versión desplegada, sin los cambios de esta rama |
| Pago rechazado | Buena práctica | Sí | Pendiente en Prueba | Falta el pago con titular `OTHE` |
| Cancelación de orden vía API | Buena práctica | Sí | Implementado | Sección 4. Verificada en Prueba (sección 5.1) |
| Webhooks y referencia externa | Obligatorias (documentación) | Sí | Existente | Firma, GET y conciliación |
| Device ID | No figura en las capturas | Sin verificar | No incorporado | Ninguna página de Checkout Pro lo menciona. No se descarta sin confirmarlo |

## 3. Orden enviada a Mercado Pago

Ejemplo con datos ficticios. Solo se envían los datos que existen:

```json
{
  "type": "online", "processing_mode": "manual", "capture_mode": "automatic",
  "total_amount": "300.00", "external_reference": "<id de la reserva>",
  "expiration_time": "PT15M",
  "items": [{ "title": "Limpieza facial", "description": "Seña – Limpieza facial",
              "external_code": "<id del servicio>", "quantity": 1, "unit_price": "300.00" }],
  "config": { "online": { "success_url": "…", "failure_url": "…", "pending_url": "…", "auto_return": "all" } },
  "payer": { "email": "ana@example.test", "first_name": "Ana", "last_name": "Pérez",
             "identification": { "type": "CI", "number": "12345678" } },
  "additional_info": { "payer.registration_date": "2026-03-05T09:30:00.000-03:00" }
}
```

Reglas:

- **Sin email:** no se envía `payer`, porque Mercado Pago lo exige cuando se
  informa el comprador.
- **Datos opcionales:** el apellido, la cédula y la fecha de registro se omiten si
  no existen.
- **Importe:** la descripción refleja el importe cobrado; `total_amount` sigue
  siendo la suma de los ítems.
- **Reintentos:** cada intento guarda su solicitud y la reenvía igual (sección 3.1).

### 3.1 Solicitud fija por intento (idempotencia)

- **Cuándo se fija:** al crear un intento, `MercadoPagoOrderRequests` arma el cuerpo
  JSON con los datos de ese momento: comprador, ítem, importe, referencia,
  vencimiento y URLs de retorno.
- **Dónde se guarda:** en `mercado_pago_orders.request_body` (migración V21), junto
  con la clave idempotente y en el mismo commit que crea el intento. Mercado Pago
  recién se llama después. Si no se puede guardar, no se envía nada.
- **Reintentos:** reenvían ese texto tal cual, con la misma clave. Un timeout o un
  resultado desconocido nunca generan otra clave.
- **Qué no lo cambia:** la ficha del cliente, la configuración de retorno, un
  reinicio o el código. No depende de nada en memoria.
- **Concurrencia:** dos inicios simultáneos comparten el mismo intento, porque la
  reserva queda bloqueada al prepararlo, y la solicitud ya fijada no se puede
  reemplazar.
- **Datos actualizados:** solo entran en un intento realmente nuevo, que se habilita
  según las reglas actuales: después de un rechazo o una cancelación confirmados.
- **Datos guardados:** no se guardan tokens, firmas ni cabeceras. La solicitud no se
  expone en respuestas ni en logs, y el `toString` de la creación omite el cuerpo.
  Contiene solo los datos personales que se envían a Mercado Pago.

**Intentos anteriores a la V21** (sin solicitud guardada):

| Estado del intento | Tratamiento |
| --- | --- |
| Vinculado a una orden remota | Sin cambios: se sigue con su orden y su `checkout_url`, consulta, webhook y conciliación |
| `TECHNICAL_ERROR` | Falló antes de la llamada HTTP, así que nunca se envió. Se arma su primera solicitud y se envía con su clave |
| `PREPARING` u `OUTCOME_UNKNOWN` | Pudo enviarse con otros datos. No se inventa el contenido ni se cambia la clave: responde 409 `PAYMENT_ATTEMPT_UNRECOVERABLE` sin llamar a Mercado Pago |

Recuperación segura del último caso, con los mecanismos existentes:

- **Por qué no hay doble cobro:** la clienta nunca recibió el `checkout_url` de esa
  orden, así que no pudo pagarla. La orden remota, si existe, vence sola al cumplirse
  su `expiration_time` (igual a la retención).
- **Qué pasa con la reserva:** vence con el proceso automático y la clienta puede
  reservar de nuevo.
- **Decisión del 02/12/2026:** se mantiene el bloqueo. No se habilita un intento nuevo
  con otra clave antes de ese vencimiento.

## 4. Cancelación de órdenes impagas

Al vencer una reserva, o al cancelarla la clienta o la estética:

1. **Pedido.** En la misma transacción que cambia la reserva, sus órdenes con
   orden remota y un intento activo quedan con un pedido de cancelación y una clave
   idempotente fija (migración V20).
2. **Llamada.** Después del commit, el scheduler de pagos llama a
   `POST /v1/orders/{id}/cancel` con esa clave. Cada orden se reserva un minuto
   para no llamarla dos veces.
3. **Fallas técnicas** (red, 5xx o 429): se reintenta con espera creciente, hasta
   10 veces. Después queda como `FAILED`, con el error, para revisión.
4. **Respuesta 200, 409 o 404:** el estado real se toma con el mismo GET del
   webhook.
   - Si Mercado Pago canceló la orden, el intento queda cancelado y el pago,
     rechazado.
   - Si el pago se acreditó mientras tanto, se aplica el tratamiento de pago
     tardío existente (`APPROVED_BUT_BLOCKED` o incidencia), sin cambiar su
     resolución económica. Un GET previo no elimina esa carrera; por eso el
     resultado final lo da siempre el estado remoto.
5. **Orden creada durante la cancelación:** si la reserva vence o se cancela
   mientras se crea la orden remota, la cancelación se pide al vincularla.
6. **Intentos sin id remoto** (`OUTCOME_UNKNOWN`): no se pueden cancelar por id.
   Los cubre el vencimiento propio de la orden (`expiration_time` igual a la
   retención).

## 5. Pruebas y resultados

Comandos, desde `backend/` y `frontend/`:

- backend: `./mvnw -o test`
- frontend: `npx vitest run`, `npx eslint .`, `tsc -p jsconfig.json --noEmit` y
  `npx vite build`

| Fecha | Comando | Resultado |
| --- | --- | --- |
| 01/12/2026 | Backend completo, tras la cancelación | 435 pruebas, 0 fallos, 0 errores |
| 02/12/2026 | Backend completo, tras fijar la solicitud por intento | 442 pruebas, 0 fallos, 0 errores |
| 02/12/2026 | `MercadoPagoCheckoutIdempotencyIntegrationTest` con el comportamiento anterior (rearmar la solicitud) | Falla la prueba de respuesta perdida: el reintento envía otro cuerpo |
| 01/12/2026 | Frontend completo, tras la cédula | 425 pruebas, todas aprobadas; ESLint sin errores (1 aviso previo); tsc y build correctos |

Pruebas por cambio:

- **Orden:** `HttpMercadoPagoOrdersClientTest`, que cubre el JSON completo, sin
  opcionales y sin email, y `cancel` con 200, 409, 404 y 500.
  `BookingRequestServiceIntegrationTest` cubre la seña y el total con los datos
  del comprador.
- **Solicitud fija:** `MercadoPagoCheckoutIdempotencyIntegrationTest` usa el cliente HTTP
  real contra un Mercado Pago simulado y PostgreSQL de Testcontainers. Cubre:
  - respuesta perdida y reintento con la misma clave y el mismo cuerpo, aunque
    cambien el nombre, la cédula, el correo y la URL de retorno, desde otra
    instancia del servicio y del cliente;
  - un intento nuevo, después de un rechazo, con los datos actualizados;
  - dos inicios simultáneos;
  - fallo al guardar, sin ningún envío;
  - intentos anteriores a la V21.

  `MercadoPagoOrderRequestsTest` cubre el armado del cuerpo.
- **Cancelación:** `BookingCancellationIntegrationTest` cubre:
  - una sola llamada después del commit;
  - el reintento con la misma clave;
  - la carrera con la acreditación;
  - la carrera al crear la orden;
  - la cancelación administrativa.
- **Cédula:** `AdminUsersIntegrationTest` (normalización, inválida sin cambios,
  quitarla, solo para Cliente y sin unicidad) y `BookingRequestServiceIntegrationTest`
  (alta por HTTP). En el frontend, `AdminUsersPage.test.jsx` y
  `StaffBookingRegistrationDialog.test.jsx`.

### 5.1 Consultas al ambiente Prueba (01/12/2026)

Credencial de un usuario de prueba de Uruguay (`GET /users/me`: sitio MLU, etiqueta
`test_user`), leída del `.env` local sin mostrarla. Datos del comprador ficticios
e importes de UYU 10. Las 13 órdenes creadas se cancelaron al terminar.

| Consulta | Resultado |
| --- | --- |
| `GET /v1/identification_types` | `CI` numérica de 7 a 8; `Otro` de 5 a 20 caracteres |
| `GET /item_categories` | 23 categorías; ninguna específica de estética (`services` es "General services") |
| Orden con el request actual (payer, identification, description, external_code, registration_date) | 201, `created`, `checkout_url` en mercadopago.com.uy |
| Misma orden con `capture_mode: automatic_async` | 201; la orden guarda `automatic_async` |
| Misma orden con `transaction_security` (`on_fraud_risk`, `required`) | 201; la orden lo guarda en `config.online` |
| `payer.identification.type` inexistente | 400 `property_value`: solo `CI` u `Otro` |
| `payer.identification.number` de 2 dígitos o con letras | 201: el número no se valida al crear |
| `statement_descriptor` de 13, 22, 23 y 40 caracteres y con tildes | 201 en todos los casos |
| `category_id` inexistente | 201: no se valida al crear |
| `GET /v1/orders/{id}` | No devuelve `payer` ni `additional_info` |
| `POST /v1/orders/{id}/cancel` | 200, `canceled` / `canceled` |
| Segunda cancelación de la misma orden | 409 `order_already_canceled` |
| `GET` después de cancelar | `canceled` / `canceled` |

Que Mercado Pago acepte un campo no demuestra que lo use ni que mejore el puntaje.

### 5.2 Pago aprobado desde la app en Azure dev (01/12/2026)

Recorrido de la guía del equipo, hecho por el equipo con el comprador de prueba y
titular `APRO`. Capturas en `QA/Sprint3/Mercado Pago/09` a `13`. Lectura con
`GET /v1/orders/{id}`, sin escribir en dev.

| Comprobación | Resultado |
| --- | --- |
| Orden `ORDTST01M8SC0NH9S2GJM3CBK3SZ51G5` | `processed` / `accredited`, UYU 900, pagado 900, tarjeta de crédito |
| Modo de la orden | `processing_mode: manual`, `capture_mode: automatic`, sin `transaction_security` (versión desplegada) |
| Webhook | `order.processed` entregado con HTTP 200 |
| Reserva B452F839 (`external_reference` coincidente) | Turno confirmado, pago aprobado |
| Webhooks del 01/12 | Ningún `order.canceled` de las órdenes de la sección 5.1: esas cancelaciones no escribieron en dev |

Esta evidencia corresponde a la versión desplegada en dev. **No incluye** los cambios
de esta rama (comprador, ítem, cancelación), que no están desplegados.

**No ejecutado:** pago rechazado (`OTHE`), el efecto real de `automatic_async` y
de 3DS durante un pago, esta rama desplegada y la medición en el panel.

## 6. Pendientes y configuración manual

1. Obtener el checklist completo desde el panel y completar la matriz.
2. Definir el texto de `statement_descriptor`.
3. Confirmar la categoría propuesta (`services`).
4. Ejecutar el pago rechazado (`OTHE`). Con esta rama desplegada, repetir aprobado
   y rechazado y observar los estados y webhooks con `automatic_async` y 3DS antes
   de cambiarlos.
5. Definir qué cuenta como compra (primera y última) y si se envía el teléfono.
6. Decidir la migración al SDK Java.
7. Desplegar las migraciones V19, V20 y V21 junto con el backend. Ninguna variable
   nueva es obligatoria.

## 7. Fuentes oficiales (consultadas el 01/12/2026)

En `https://www.mercadopago.com.uy/developers/es`:

- `/reference/online-payments/checkout-pro/create-order/post`
- `/reference/online-payments/checkout-pro/cancel-order/post`
- `/reference/online-payments/checkout-pro/get-order/get`
- `/docs/checkout-pro-orders/create-order`
- `/docs/checkout-pro-orders/payment-management/status/order-status`
- `/docs/checkout-pro-orders/integration-quality`
- `/docs/checkout-pro-orders/refunds-cancellations`
- `/docs/checkout-api-orders/payment-management/integrate-3ds`
- `/reference/online-payments/checkout-api/identification-types/get`

SDK: `https://github.com/mercadopago/sdk-java` (README y CHANGELOG).

Las tablas detalladas de campos de la referencia no se pudieron expandir, así que
los límites por campo no están confirmados. El listado `item_categories` respondió
403 sin credencial.

## Compatibilidad de migraciones con dev — 08/12/2026

Después del merge local `aecfe9e`, se conserva sin cambios el SQL de V1–V18
procedente de dev `59798de`. Las migraciones de esta integración se renumeraron
sin modificar su contenido:

| Migración de Mercado Pago | Versión anterior en esta rama | Versión final |
| --- | --- | --- |
| Documento del cliente | V17 | V19 |
| Cancelación de órdenes | V18 | V20 |
| Solicitud original para reintentos | V19 | V21 |

V17 (`invitation_purpose`) y V18 (`email_verification`) pertenecen a dev.
No se debe ejecutar `repair` para sustituirlas por las anteriores de Mercado Pago.
Una base que ya aplicó la numeración antigua de esta rama requiere revisar su
historial y esquema por separado; este cambio no adapta esas bases ni autoriza
borrarlas. No se consultó ni modificó la base de Azure.

Validación ejecutada con Java 25 y PostgreSQL 16.15 mediante Testcontainers,
en bases descartables:

- Instalación vacía: se aplicaron las 21 migraciones y Flyway validó sus checksums.
- Actualización desde V18: se aplicaron únicamente V19–V21; se conservaron todas
  las filas anteriores de `flyway_schema_history` y un dato testigo de la prueba.
- Se comprobó la existencia de las columnas de dev y Mercado Pago. Una segunda
  ejecución no aplicó migraciones adicionales.
- Pruebas de idempotencia del checkout: 5 casos aprobados, con arranque del
  contexto de Spring y validación del esquema por Hibernate.
- Total: 7 pruebas, sin fallos, errores ni omisiones. No equivale a una prueba
  contra Mercado Pago real ni a una validación del despliegue de Azure.

Comando ejecutado desde `backend` (perfil test, proveedor externo deshabilitado
mediante una URL local sin servicio y rutas de archivos bajo `target`):

```powershell
./mvnw.cmd clean test '-Dtest=MercadoPagoMigrationIntegrationTest,MercadoPagoCheckoutIdempotencyIntegrationTest' '-Dspring.profiles.active=test'
```

Usar `clean` en la primera compilación tras renumerar evita que permanezcan los
SQL antiguos en `target/classes`. Los informes están en `target/surefire-reports`.
También se verificaron `git status`, `git log`, `git diff --check` y la igualdad
con dev de V1–V18 mediante `git diff`. Los únicos cambios de SQL fueron los tres
renombres; las referencias en documentación y comentarios se actualizaron.