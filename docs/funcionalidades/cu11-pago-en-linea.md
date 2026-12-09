# CU11 / issue #22: iniciar un pago en línea para una reserva

## Alcance

Pago de la seña o del total elegido al reservar, mediante la integración existente
Checkout Pro / Orders de Mercado Pago. Esta entrega agrega historial, recuperación
segura y reintentos tras resultados definitivos. No incorpora compras de cuponeras
ni cobros de saldo. El entorno de aceptación utiliza cuentas y credenciales de prueba.

CU11 inicia el intento. CU45 verifica el resultado con el proveedor; CU46 centraliza
la confirmación del turno, también para pagos tardíos con disponibilidad revalidada.
El navegador no puede aprobar un pago ni confirmar una reserva.

## API y permisos

Ambas rutas requieren autenticación y verifican que la reserva pertenezca al usuario.
Una reserva ajena o inexistente devuelve 404; sin sesión se devuelve 401.

| Método | Ruta | Resultado |
| --- | --- | --- |
| POST | `/api/v1/bookings/{bookingId}/mercado-pago/checkout` | Crea un intento, recupera el mismo tras una falla técnica o reutiliza su checkout. |
| GET | `/api/v1/bookings/{bookingId}/mercado-pago/attempts` | Importe, moneda, plazo original, permiso `canContinue` e historial ordenado del más reciente al más antiguo. No genera cobros. |

El POST no recibe un importe del cliente. Usa el importe elegido y guardado en la
reserva. El GET devuelve identificador local, concepto, importe, moneda, fecha,
estado y detalle público de cada intento; no expone credenciales ni claves idempotentes.

## Estados y reintentos

- `PREPARING`: intento local registrado antes de llamar al proveedor.
- `CHECKOUT_READY`: existe una URL para continuar el mismo intento.
- `PROCESSING`: el proveedor informa procesamiento; el POST devuelve 409
  `PAYMENT_PROCESSING` y no inicia otra transacción.
- `OUTCOME_UNKNOWN`: falló la comunicación y no se puede afirmar si existe una orden remota.
- `TECHNICAL_ERROR`: no fue posible iniciar por una condición técnica conocida.
- `APPROVED`, `REJECTED`, `CANCELLED`: resultado definitivo verificado por CU45.

Las recuperaciones de un intento conservan su clave idempotente y la solicitud
original (concepto, importe y duración). Un error de retorno, el abandono del
navegador o una recarga no crean un nuevo intento ni prueban un rechazo.

Un rechazo o cancelación confirmados dejan el pago anterior en el historial y
permiten un nuevo intento mientras la reserva esté `PENDING_PAYMENT` y su plazo
original siga vigente. Se conserva la retención del horario, sin renovarla. Las
reservas históricas que ya quedaron `PAYMENT_REJECTED` no se reabren automáticamente.
Cuando vence el plazo no se permite crear ni recuperar un checkout para pagar.
Los resultados pendientes siguen disponibles para consulta y conciliación.

Un bloqueo de la reserva serializa la preparación con el procesamiento de resultados.
Un índice parcial permite como máximo un intento activo por reserva y otro impide
registrar dos intentos aprobados. Los clics concurrentes pueden repetir la llamada
idempotente al proveedor, usando la misma solicitud y clave, pero no crean pagos
locales independientes. Los pagos aprobados, compensados o reembolsados impiden
volver a cobrar esta misma obligación inicial.

Las notificaciones administrativas por pagos tardíos se preparan después del
commit del pago, en una transacción independiente de `notifications/service/`.
Si fallan, el pago y la incidencia permanecen registrados; conciliar nuevamente
la orden reintenta el aviso sin acreditar otro pago ni duplicar avisos existentes.

## Persistencia y arquitectura

La migración `V9__online_payment_attempts.sql` elimina la unicidad de orden por
reserva, agrega estado, número de intento, concepto y vencimiento originales,
y convierte las órdenes existentes conservando sus identificadores y referencias.
No se modifican migraciones anteriores. La numeración debe revisarse si otro PR
incorpora nuevas migraciones antes de integrar esta rama.

Entidades y estados: `domain/`. Consultas y bloqueos: `repository/`.
Inicio, consulta y verificación: `payments/service/`. Contratos HTTP:
`payments/dto/`. Controladores: `payments/controller/`. La confirmación y auditoría
de reservas permanecen en `bookings/service/BookingConfirmationService`.

La interfaz está en `features/booking/components/OnlinePaymentPanel.jsx`, siguiendo
la organización por funcionalidades ya integrada en dev; consume el cliente de
`api/bookingsApi.js`. Consulta el estado cada cinco segundos mientras haya un
intento activo y permite actualizarlo manualmente. La vista muestra el estado del
pago y las acciones disponibles. El servidor siempre revalida
los permisos y el plazo al recibir el POST.

## Verificación

Las pruebas de integración usan PostgreSQL 16 de Testcontainers y el proveedor
simulado. Cubren reintento después de rechazo, conservación del plazo, historial,
solicitud idempotente inmutable, dos inicios concurrentes, permisos, procesamiento,
importe acordado, webhook duplicado y pago tardío. Las pruebas del panel cubren
recuperación, errores de consulta, reintento sin mostrar el historial, bloqueo por procesamiento y vencimiento.

Para aceptación con el proveedor real en modo prueba, seguir la
[guía del equipo](../integracion%20mercado%20pago/guia-pruebas-equipo.md): iniciar
una reserva, verificar el importe en Mercado Pago, regresar sin confirmar desde
la URL y comprobar el resultado después del webhook firmado. Repetir con rechazo,
fallo de red y dos pestañas. Registrar referencias y resultados sin secretos ni
información sensible de tarjetas. La suite automática no sustituye esa evidencia.

### Evidencia automática de esta entrega

- Suite backend: 279 pruebas aprobadas, incluidas nueve migraciones en PostgreSQL 16.
- Suite frontend: 259 pruebas aprobadas tras integrar el rediseño del retorno de Mercado Pago y los enlaces de calendario desde dev.
- `npm.cmd run typecheck` y `npm.cmd run build`: correctos.
- `npm.cmd run lint`: sin errores; se mantiene la advertencia existente de Fast Refresh en AuthContext.
- La verificación de Mercado Pago se realizó con un cliente simulado; no se ejecutaron cobros reales ni una prueba contra la cuenta de Mercado Pago.

Comandos: `mvn test` con JDK 25 desde `backend/`; `npm.cmd test`,
`npm.cmd run lint`, `npm.cmd run typecheck` y `npm.cmd run build` desde `frontend/`.

## Continuación de la entrega en CU45

El procesamiento posterior a la aprobación se completa en
[CU45](cu45-confirmacion-pago-en-linea.md). La aprobación se guarda antes de
intentar CU46; la continuación y los avisos usan tareas persistentes recuperables.
El cliente puede ver un pago aprobado cuyo turno aún está pendiente, sin que
eso habilite otro cobro. Se conserva la confirmación automática tardía únicamente
tras una nueva validación completa y asignación atómica del horario.
