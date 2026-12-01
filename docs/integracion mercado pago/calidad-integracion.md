# Mercado Pago: calidad de la integración

Estado de la integración Checkout Pro vía Orders frente al panel **Calidad de la
integración** de Mercado Pago, con lo que se cambió, lo que falta y la evidencia.

**Estado al 01/12/2026, rama `feature/reforzarIntegragrionMercadoPago`.**

- **Qué está verificado:** solo con pruebas automatizadas locales (PostgreSQL en
  Testcontainers y un cliente de Mercado Pago simulado).
- **Qué falta:** probar en el ambiente Prueba de Mercado Pago, verificar en Azure
  y medir en el panel.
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
| Descripción, resumen de tarjeta (`config.statement_descriptor`) | Requisito | Sí | Pendiente | Falta el texto exacto. La documentación no publica el largo máximo |
| Email del comprador (`payer.email`) | Requisito | Sí | Implementado | `HttpMercadoPagoOrdersClientTest`. Todo cliente que puede pagar tiene email: el ingreso lo exige y Google lo exige verificado |
| Modo de captura "no automático" | Requisito | Sin confirmar | Pendiente | Hoy se envía `automatic`. Checkout Pro documenta `automatic` y `automatic_async`. Hay que evaluarlo en Prueba con el webhook |
| 3DS "Liability shift" | Requisito | Sin confirmar | Pendiente | `transaction_security` solo está documentado para Checkout API. Que Prueba lo acepte no demuestra que aplique |
| Nombre del pagador (`payer.first_name`) | Recomendación | Sí | Implementado | Ficha del cliente |
| Apellido del comprador (`payer.last_name`) | Recomendación | Sí | Implementado | Se envía si existe |
| Identificación del comprador (`payer.identification`) | Recomendación | Sí | Implementado | Cédula opcional (V16). Tipo `CI` según el ejemplo oficial. La lista real de tipos queda pendiente de la credencial |
| Fecha de registro (`additional_info.payer.registration_date`) | Recomendación | Sí | Implementado | Primer acceso al sitio (`access_identities.created_at`). Se omite si el cliente no tiene acceso |
| Categoría (`items.category_id`) | Recomendación | Sí | Pendiente | El listado oficial no se pudo consultar (403 sin credencial) |
| Descripción del ítem (`items.description`) | Recomendación | Sí | Implementado | "Seña – servicio" o "Pago total – servicio", según el pago cobrado |
| SDK de backend | Recomendación | Posible | Pendiente | Se mantiene el cliente HTTP. `sdk-java` 3.7.1 soporta Orders desde 3.3.0. Migrar implica reemplazar el cliente, el mapeo de errores, los mocks y una regresión completa |
| Código del producto (`items.external_code`) | Buena práctica | Sí | Implementado | Id del servicio |
| Teléfono del comprador (`payer.phone`) | Buena práctica | Sin confirmar | No se envía | Los teléfonos tienen formato libre y no se sabe si `area_code` es código de área o de país |
| Primera compra (`is_first_purchase_online`) | Buena práctica | Depende de la definición | Pendiente | Falta definir qué cuenta como compra |
| Fecha de la última compra (`last_purchase`) | Buena práctica | Depende de la definición | Pendiente | Ídem |
| Tipo de autenticación (`authentication_type`) | Buena práctica | Sin confirmar | Pendiente | La documentación solo muestra el ejemplo `MOBILE` |
| Pago aprobado | Buena práctica | Sí | Pendiente en Prueba | Guía del equipo disponible. Falta ejecutarla con la credencial confirmada |
| Pago rechazado | Buena práctica | Sí | Pendiente en Prueba | Ídem |
| Cancelación de orden vía API | Buena práctica | Sí | Implementado | Sección 4 |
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
- **Riesgo de idempotencia:** el reintento de un intento reutiliza su clave
  idempotente. Si entre reintentos cambia un dato del comprador (por ejemplo, se
  carga la cédula), el pedido ya no es idéntico. La documentación no dice cómo
  responde Mercado Pago en ese caso.

## 4. Cancelación de órdenes impagas

Al vencer una reserva, o al cancelarla la clienta o la estética:

1. **Pedido.** En la misma transacción que cambia la reserva, sus órdenes con
   orden remota y un intento activo quedan con un pedido de cancelación y una clave
   idempotente fija (migración V17).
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
| 01/12/2026 | Frontend completo, tras la cédula | 425 pruebas, todas aprobadas; ESLint sin errores (1 aviso previo); tsc y build correctos |

Pruebas por cambio:

- **Orden:** `HttpMercadoPagoOrdersClientTest`, que cubre el JSON completo, sin
  opcionales y sin email, y `cancel` con 200, 409, 404 y 500.
  `BookingRequestServiceIntegrationTest` cubre la seña y el total con los datos
  del comprador.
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

**No ejecutado:** pruebas en Prueba de Mercado Pago (aprobado, rechazado, captura y
3DS), despliegue en Azure y medición en el panel.

## 6. Pendientes y configuración manual

1. Obtener el checklist completo desde el panel y completar la matriz.
2. Confirmar el origen de la credencial del `.env` local antes de usarla.
3. Definir el texto de `statement_descriptor`.
4. Con la credencial confirmada:
   - consultar `GET /v1/identification_types` y la categoría adecuada;
   - evaluar `capture_mode` y 3DS;
   - ejecutar los pagos aprobado y rechazado.
5. Definir qué cuenta como compra (primera y última) y si se envía el teléfono.
6. Decidir la migración al SDK Java.
7. Desplegar las migraciones V16 y V17 junto con el backend. Ninguna variable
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
