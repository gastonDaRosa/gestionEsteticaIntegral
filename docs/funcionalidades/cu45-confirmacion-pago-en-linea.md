# CU45 / issue #23: procesar la confirmación de un pago en línea

## Alcance y regla funcional acordada

Procesamiento de pagos de reservas iniciados en CU11, conservando la integración
Checkout Pro / Orders existente. Esta entrega no incorpora compras de cuponeras
ni CU48; ese flujo debe completarse junto con la compra y emisión de cuponeras.
El criterio de aceptación con Mercado Pago se valida en el entorno de pruebas.

**Ajuste explícito de A4 y RN5:** al vencer la retención el horario se libera.
Una aprobación tardía no lo garantiza ni lo restablece por sí sola. CU46 puede
confirmar automáticamente si una nueva validación completa encuentra el horario
libre y habilitado. La validación y la asignación se realizan en una misma
transacción, bajo el bloqueo de agenda utilizado al crear reservas y editar su
configuración. Si el horario ya no está disponible, se conserva el pago aprobado
y se deriva la reserva a coordinación con administración. No se asigna otro horario.

Esta regla sustituye, para este alcance, la prohibición de confirmación tardía
automática del documento original. Una reserva cancelada no se reactiva por pagar.

## Procesamiento financiero y continuación

1. El webhook verifica la firma y la coherencia del evento. El retorno del navegador
   solo consulta el estado local y no aprueba pagos.
2. El backend obtiene la orden directamente de Mercado Pago y contrasta su
   identificador, referencia, importe, moneda, vendedor y aplicación con el intento local.
3. Una transacción independiente registra el resultado financiero verificado, su
   evidencia y las tareas persistentes de continuación y notificación. Si no se puede
   guardar, no se llama a CU46 y se permite reprocesar el resultado.
4. Después del commit, otra transacción ejecuta CU46. Guarda la confirmación o la
   necesidad de revisión junto con la finalización de la tarea. Una falla técnica
   revierte solamente esta etapa: el pago aprobado permanece registrado.
5. Otra tarea prepara los registros de Notification para CU49. Su fallo tampoco
   modifica el pago ni el turno. El envío efectivo por WhatsApp corresponde al
   despachador de notificaciones/n8n; esta entrega deja el evento y su destinatario.

`online_payment_continuations` es una cola persistente por intento aprobado:

| Estado | Significado |
| --- | --- |
| PENDING | El pago está aprobado; falta completar o reintentar CU46. |
| CONFIRMED | La reserva está confirmada. La tarea no vuelve a ejecutar sus efectos. |
| REVIEW | No corresponde confirmar automáticamente; requiere coordinación administrativa. |

La reserva y el pago conservan estados independientes. El cliente ve
**Pago aprobado, turno pendiente** cuando la continuación sigue pendiente, incluso
si la retención terminó. La pantalla no ofrece otro cobro por esa misma obligación.
Los resultados rechazados/cancelados conservan las reglas de reintento de CU11.

## Idempotencia, reintentos y recuperación

- La aplicación bloquea reserva e intento al registrar el resultado. Los índices de
  CU11 impiden otro intento activo o dos acreditaciones de la misma obligación.
- La continuación es única por orden. Sus cambios y el resultado de CU46 se guardan
  juntos. Dos webhooks concurrentes no confirman dos veces la reserva.
- Cada evento de aviso es único por orden y tipo. La preparación de Notification
  y la finalización de su tarea se guardan en la misma transacción.
- Las tareas no finalizadas sobreviven a reinicios y se recuperan desde la base.
  Se procesan lotes de hasta 50 tareas cada cinco segundos, con reintentos espaciados
  hasta un máximo de cinco minutos entre intentos. No consultan ni cobran nuevamente
  en Mercado Pago para reintentar CU46 o preparar un aviso.
- Los casos REVIEW no vuelven a intentar asignar el horario automáticamente.
- Las tareas financieras no envían solicitudes de cobro. Un resultado transitorio
  o una falla en la consulta al proveedor conserva el último estado verificado.

Configuración opcional: `app.payments.processing.enabled` (true por defecto),
`app.payments.processing.interval-ms` (5000) y
`app.payments.processing.initial-delay-ms` (10000). El perfil de pruebas desactiva
el temporizador; las pruebas invocan los mismos procesadores de la cola persistente.

## API y seguimiento administrativo

| Método | Ruta efectiva | Uso |
| --- | --- | --- |
| POST | `/api/v1/webhooks/mercado-pago/orders` | Recepción firmada del proveedor. |
| POST | `/api/v1/admin/mercado-pago/orders/{orderId}/reconcile` | Consulta y verifica nuevamente la orden sin volver a cobrar. |
| GET | `/api/v1/admin/mercado-pago/verifications?page=0&reviewOnly=true` | Evidencia y discrepancias; lotes de 25. Con reviewOnly=false incluye verificaciones correctas y duplicadas. |
| GET | `/api/v1/admin/mercado-pago/continuations?page=0` | Continuaciones pendientes o en revisión; lotes de 25. |
| POST | `/api/v1/admin/mercado-pago/continuations/{id}/retry` | Reintenta una continuación PENDING sin consultar al proveedor ni generar otro cobro. |

Las rutas administrativas exigen ADMIN. La pantalla Pendientes incorpora el
seguimiento de turnos pendientes de confirmación o coordinación. La lista se
actualiza cada cinco segundos mientras la pestaña está visible, al volver a ella
y después de un reintento administrativo. Los registros de
verificación se conservan para diagnóstico mediante la API administrativa. Los clientes consultan únicamente
sus reservas; el DTO agrega paymentContinuationStatus sin exponer la evidencia interna.

El webhook devuelve 200 para resultados aplicados o duplicados, 401 para una firma
inválida, 422 para discrepancias y 503 cuando no se puede verificar o conservar el
resultado. Un pago ya guardado devuelve 200 aunque su continuación quede pendiente:
la tarea persistente se ocupa del reintento.

## Evidencia y seguridad

`online_payment_verifications` conserva fecha, referencia de orden, resultado de
verificación, estado/detalle remoto, importe, moneda y motivo de revisión. Registra
comunicaciones inválidas, transacciones desconocidas, discrepancias, errores técnicos,
resultados pendientes, aprobaciones, rechazos y duplicados. No guarda secretos,
firmas, datos de tarjetas ni el cuerpo completo del webhook. Si la base no permite
guardar un incidente, queda un registro de error sin contenido sensible.

Una transacción anteriormente rechazada que luego aparezca aprobada, o un cobro
adicional cuando la obligación ya está acreditada, queda señalada para revisión.
No se acredita automáticamente por segunda vez ni se elimina la evidencia remota.

## Migración y arquitectura

`V10__online_payment_processing.sql` agrega las tres tablas duraderas y sus índices.
Las aprobaciones anteriores se conservan; las que no completaron su reserva quedan
preparadas para recuperación. No modifica V1-V9. Revisar el número libre al integrar
si otro PR agrega migraciones antes.

Entidades en domain/, repositorios en repository/, procesamiento y recuperación
financiera en payments/service/, contratos en payments/dto/ y endpoints en
payments/controller/. CU46 y el bloqueo de agenda permanecen en bookings/.
La preparación de avisos pertenece a notifications/service/. El frontend consume
clientes HTTP en api/ y mantiene los componentes y vistas en las funcionalidades
ya organizadas del proyecto. No se cambia el README para justificar otra arquitectura.

## Respaldo y restauración (RNF05)

Los intentos, pagos, referencias, verificaciones y tareas se incluyen en el respaldo
completo de PostgreSQL. No dependen de una cola en memoria. El procedimiento operativo
es respaldar y restaurar la base completa, verificar Flyway y la integridad de las
relaciones, y habilitar el procesador para recuperar tareas PENDING/no completadas.
Las tareas finalizadas mantienen sus marcas e identificadores para evitar repetir efectos.

Después de restaurar una copia anterior a actividad del proveedor, deben conciliarse
las operaciones posteriores al punto de respaldo antes de reabrir nuevos cobros.
La base restaurada por sí sola no puede conocer transacciones posteriores a esa copia.
No se modifica ni se restaura la base de desarrollo del usuario como parte de las pruebas.

## Pruebas y aceptación

Ejecutar `mvn test` con JDK 25 y Docker, y en frontend `npm.cmd test`,
`npm.cmd run lint`, `npm.cmd run typecheck` y `npm.cmd run build`.
Las pruebas usan PostgreSQL 16 real con Flyway y proveedor simulado. Incluyen:

- aprobación conservada ante una falla de CU46 y recuperación desde la tarea guardada;
- fallo al persistir la aprobación sin ejecutar CU46 y reprocesamiento seguro;
- dos webhooks simultáneos, sin duplicar confirmaciones ni tareas;
- aprobación tardía con horario libre, ocupado y compitiendo con otra reserva;
- pago de reserva cancelada, discrepancias persistidas, firma inválida y permisos;
- errores de notificaciones sin revertir el pago y preparación sin duplicados;
- visualización del pago aprobado con turno pendiente y reintento administrativo.

**Pendiente de aceptación externa:** registrar al menos un flujo aprobado real en
el entorno de pruebas de Mercado Pago. Utilizar cuentas/credenciales de prueba,
una URL HTTPS pública para el webhook y la
[guía de integración del equipo](../integracion%20mercado%20pago/guia-pruebas-equipo.md).
Conservar referencias no sensibles de reserva y orden, evidencia de la aprobación
verificada, la confirmación del turno y la ausencia de duplicados al repetir el evento.
La suite con proveedor simulado no acredita ese criterio ni la entrega efectiva por WhatsApp.

### Evidencia automática de esta entrega

- Backend: 286 pruebas aprobadas; Flyway aplicó las diez migraciones en PostgreSQL 16 de Testcontainers.
- Frontend: 263 pruebas aprobadas.
- Comprobación de tipos y build de producción correctos.
- Lint sin errores; se conserva la advertencia previa de Fast Refresh en AuthContext.
- Sin cobros reales ni prueba contra la cuenta del proveedor. No se acredita aquí una restauración operativa de backups ni el envío efectivo de WhatsApp.
