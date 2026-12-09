# Issue #26: revisión y trazabilidad de transferencias

Validación de la bandeja de Pendientes, la consulta del comprobante y la
aprobación o el rechazo de una transferencia, con sus efectos sobre el pago y la
reserva.

**Estado: implementado y probado en local. La aceptación depende de la prueba
manual.** Las pruebas automatizadas de esta página se ejecutaron el 29/11/2026 en
la rama `feature/trazabilidadTransferenciaRechazada`, creada desde `dev`
(`c0b2fae`) y actualizada después con `dev` (`07544bb`, que incluye la #25).
Son pruebas locales con PostgreSQL de Testcontainers y no constituyen evidencia
del entorno desplegado. La prueba manual de la sección 6
todavía no se ejecutó: no cerrar la issue hasta registrarla en la sección 7.

Marcas: **[V]** verificado con pruebas automatizadas, **[P]** pendiente.

## 1. Alcance

- ADMIN ve las transferencias pendientes en Pendientes y abre el comprobante.
  También puede aprobarlas o rechazarlas.
- **Aprobar** confirma la reserva, aprueba el pago y acepta el comprobante. Solo
  vale si la retención sigue en plazo: una transferencia vencida se resuelve con
  la revisión tardía de
  [Comprobantes de transferencia](../funcionalidades/comprobantes-transferencia.md#revisión-tardía-reservas-vencidas).
- **Rechazar** exige un motivo. Rechaza el comprobante y el pago, y cancela la
  reserva (`CANCELLED_BY_BUSINESS`), lo que libera el horario.
- Fuera de alcance:
  - la carga del comprobante ([issue #25](issue-25-carga-comprobantes.md), en
    otra rama);
  - el almacenamiento en Azure ([issue #24](issue-24-comprobantes-azure.md));
  - Mercado Pago.

## 2. Criterios de aceptación y estado

Todas las pruebas citadas están en `TransferReviewIntegrationTest` salvo que se
indique otra clase.

| Criterio | Estado | Prueba |
| --- | --- | --- |
| ADMIN consulta la bandeja y el archivo del comprobante | [V] | `onlyAdminsSeeAndResolveTransfers` |
| La clienta y el colaborador reciben 403; sin sesión, 401 | [V] | `onlyAdminsSeeAndResolveTransfers` |
| Aprobar confirma la reserva, aprueba el pago, acepta el comprobante y audita al responsable | [V] | `approvalConfirmsTheBookingOnceAndLaterResolutionsChangeNothing` |
| La aprobación ordinaria no confirma una retención vencida | [V] | `BookingRequestServiceIntegrationTest.expiredTransferHoldCannotBeApproved` (422 `BOOKING_HOLD_EXPIRED`, sin cambios) |
| El rechazo exige motivo: vacío, solo espacios, ausente o de más de 500 caracteres no cambia nada | [V] | `invalidReasonsLeaveTheTransferPending` |
| El rechazo actualiza comprobante, pago y reserva, y libera el horario | [V] | `rejectionRecordsTheAuthenticatedAdminTheReasonAndEveryState` |
| El rechazo registra al responsable autenticado, la fecha, el motivo y los estados anterior y nuevo | [V] | `rejectionRecordsTheAuthenticatedAdminTheReasonAndEveryState` |
| Sin un responsable existente no hay rechazo | [V] | `aRejectionWithoutAKnownResponsibleChangesNothing` |
| Un fallo de la auditoría o de la base revierte todo el rechazo | [V] | `aFailedAuditOrWriteRollsBackTheWholeRejection` |
| Repetir la aprobación o el rechazo no tiene efectos nuevos | [V] | `approvalConfirms…`, `rejectionRecords…` |
| Aprobación y rechazo simultáneos dejan un único resultado | [V] | `approvalAndRejectionAtOnceLeaveASingleResult` |
| Dos rechazos simultáneos dejan una sola decisión y una sola auditoría | [V] | `twoRejectionsAtOnceRecordASingleDecision` |
| Una resolución concurrente con el vencimiento no deja estados contradictorios | [V] | `aRejectionWaitingForAnExpirationDoesNotOverwriteIt`, `anExpirationWaitingForARejectionFindsItResolved` |
| Una resolución concurrente con una cancelación de la clienta no revive la reserva | [V] | `resolutionsWaitingForACancellationDoNotReviveTheBooking` |
| Una aprobación concurrente con una cancelación administrativa no reconfirma el turno; si la transferencia se acreditó, la revisión tardía deja el pago `APPROVED_BUT_BLOCKED` para devolución | [V] | `anAdministrativeCancellationKeepsTheTransferForItsEconomicResolution` |
| Revisión tardía: confirma una sola vez, valida turno futuro y disponibilidad, y no reabre rechazados | [V] | `TransferProofAdministrationIntegrationTest` (pruebas `lateReview…`), sin cambios |
| Pendientes recarga la bandeja cuando otra persona ya resolvió la transferencia | [V] | `AdminPanelPages.test.jsx`, "si otra persona ya resolvió la transferencia…" |
| Recorrido completo en el navegador | [P] | Sección 6 |

## 3. Trazabilidad del rechazo

`POST /api/v1/admin/transfers/{proofId}/reject` con el body `{"reason": "..."}`.

El responsable es el usuario de la sesión: el controlador lo toma de la
autenticación y el body solo admite el motivo. Si ese usuario no existe, la
operación se rechaza sin cambios.

En la misma transacción que rechaza el comprobante y el pago y cancela la reserva
se guarda un registro de `audit_logs`:

| Campo | Contenido |
| --- | --- |
| `actor_user_id` | ADMIN que rechazó |
| `entity` | `Booking:REJECT_TRANSFER` |
| `entity_id` | Reserva |
| `previous_state` | `PENDING_TRANSFER_VALIDATION; comprobante=<id>:PENDING; pago=<id>:PENDING_VALIDATION` |
| `new_state` | `CANCELLED_BY_BUSINESS; comprobante=REJECTED; pago=REJECTED; motivo=<motivo>` |
| `occurred_at` | Fecha y hora del rechazo |

Además, el motivo queda en el pago (`status_reason`) y en la reserva
(`cancellation_reason`). La fecha de revisión del comprobante coincide con la de
cancelación de la reserva.

La aprobación ya registraba `Booking:CONFIRM` con el ADMIN como responsable, por
medio de `BookingConfirmationService`. No cambió.

## 4. Un único resultado

Orden de bloqueos en la revisión ordinaria: primero el comprobante y después la
reserva, igual que en la revisión tardía. El estado de la reserva se valida
después de bloquearla.

| Situación | Resultado |
| --- | --- |
| Aprobación y rechazo a la vez, o dos rechazos | El bloqueo del comprobante las pone en fila. La primera resuelve; la segunda recibe 422 `TRANSFER_NOT_PENDING` sin cambios. |
| Rechazo mientras vence la retención | Si gana el vencimiento, la reserva queda `EXPIRED`, el comprobante sigue pendiente (puede ir a revisión tardía) y el rechazo recibe 422. Si gana el rechazo, el vencimiento la encuentra resuelta y no la toca. |
| Aprobación o rechazo mientras la clienta o la estética cancelan | La reserva queda cancelada, el comprobante y el pago siguen pendientes, y la resolución recibe 422. Si la estética canceló y la transferencia se acreditó, la revisión tardía la registra para devolución sin reconfirmar el turno. |
| Repetición de una resolución ya hecha | 422 `TRANSFER_NOT_PENDING`, sin otra auditoría ni otro evento de confirmación |

**Defecto corregido.** Antes, la aprobación y el rechazo leían la reserva sin
bloquearla: el rechazo nunca la bloqueaba y la aprobación lo hacía después de
decidir. Si un vencimiento o una cancelación terminaba en ese intervalo, la
decisión tomada con el estado viejo lo pisaba: el rechazo dejaba
`CANCELLED_BY_BUSINESS` sobre `EXPIRED`, y la aprobación confirmaba una reserva
ya cancelada por la clienta o por la estética. Las pruebas de carrera con el
vencimiento y con las cancelaciones fallaron con el código anterior y pasan con
el corregido.

Las pruebas concurrentes no usan pausas fijas. La primera operación se detiene
con un latch al auditar su cambio, con la reserva bloqueada. La segunda arranca
recién entonces, y la primera sigue cuando PostgreSQL (`pg_locks`) muestra a la
segunda esperando el bloqueo.

No hay interbloqueos nuevos:

- el vencimiento automático y las cancelaciones bloquean la reserva y no el
  comprobante;
- la revisión tardía bloquea la agenda, el comprobante y la reserva, en ese
  orden, que es compatible con el de la revisión ordinaria.

## 5. Pantalla de Pendientes

- "Ver comprobante" abre el visor compartido (sin cambios).
- Un rechazo pide el motivo con opciones y texto libre.
- Si el servidor responde que la transferencia ya no está pendiente, la pantalla
  muestra el mensaje y recarga la bandeja para reflejar el resultado vigente.
  Antes la tarjeta seguía en la lista y se podía reintentar sin éxito.

## 6. Prueba manual pendiente (local)

Requisitos:

- backend y frontend locales;
- una cuenta ADMIN y dos de clienta;
- datos bancarios configurados en Configuración de pagos;
- un servicio con transferencia habilitada y seña mayor a cero.

1. Como clienta, reservar un turno con transferencia y subir
   `docs/pruebas/datos/comprobante-sintetico-issue-24.png`.
2. Como ADMIN, abrir Pendientes y luego "Ver comprobante". Esperado: el visor
   muestra la imagen y permite descargarla.
3. Rechazar con "Otro" y el texto vacío. Esperado: "Escribí el motivo del
   rechazo." y la transferencia sigue pendiente.
4. Rechazar con "El monto no coincide". Esperado:
   - la tarjeta sale de Pendientes;
   - en Comprobantes, el comprobante figura rechazado y la reserva cancelada;
   - en el detalle de la clienta, la reserva aparece cancelada.
5. Como la otra clienta, reservar el mismo horario. Esperado: está disponible.
6. Repetir los pasos 1 y 2 con otro turno y aprobar. Esperado: la reserva queda
   confirmada y el comprobante aceptado.
7. Con dos pestañas de ADMIN sobre la misma transferencia pendiente, rechazar en
   una y luego aprobar en la otra. Esperado: la segunda muestra "La transferencia
   ya no está pendiente" y la bandeja se actualiza.
8. Consultar la auditoría en la base local:

   ```sql
   select entity, actor_user_id, previous_state, new_state, occurred_at
   from audit_logs
   where entity_id = '<id de la reserva>'
   order by occurred_at;
   ```

   Esperado: un único `Booking:REJECT_TRANSFER` con el ADMIN y el motivo.

Las carreras con el vencimiento y con la cancelación, y los fallos de la base,
están cubiertos solo por pruebas automatizadas: reproducirlos a mano exige
coincidir en el mismo instante.

## 7. Registro de ejecución

### Pruebas automatizadas: 29/11/2026, rama `feature/trazabilidadTransferenciaRechazada`

| Comando | Resultado |
| --- | --- |
| `backend: ./mvnw -o test` (PostgreSQL 16 en Testcontainers) | 389 pruebas, 0 fallos, 0 errores |
| `backend: ./mvnw -o test -Dtest=TransferReviewIntegrationTest`, tres veces seguidas antes de agregar la prueba de cancelación administrativa | 11 pruebas, 0 fallos en cada ejecución; con esa prueba, 12 de 12 |
| Mismas pruebas con el `TransferReviewService` anterior a la corrección | Fallan `aRejectionWaitingForAnExpiration…`, `anExpirationWaitingForARejection…`, `resolutionsWaitingForACancellation…` y `anAdministrativeCancellation…` (esta última, ejecutada aparte) |
| `frontend: npx vitest run` | 397 pruebas en 50 archivos, todas aprobadas |
| `frontend: npx eslint src` | 0 errores (1 aviso previo en `AuthContext.jsx`) |
| `frontend: tsc -p jsconfig.json` (TypeScript 5.6.3 del lockfile) | Sin diagnósticos |
| `frontend: npx vite build` | Correcto |
| `git diff --check dev...HEAD` | Sin errores |

### Después de integrar `dev` con la #25: 29/11/2026, merge `80ea8bc`

| Comando | Resultado |
| --- | --- |
| `backend: ./mvnw -o test` (PostgreSQL 16 en Testcontainers) | 421 pruebas, 0 fallos, 0 errores (`TransferReviewIntegrationTest`: 12 de 12) |
| `frontend: npx vitest run` | 416 pruebas en 51 archivos, todas aprobadas |
| `frontend: npx eslint src` | 0 errores (1 aviso previo en `AuthContext.jsx`) |
| `frontend: tsc -p jsconfig.json` (TypeScript 5.6.3 del lockfile) | Sin diagnósticos |
| `frontend: npx vite build` | Correcto |
| `git diff --check dev...HEAD` | Sin errores |

### Prueba manual (sección 6)

| Paso | Fecha | Responsable | Resultado observado |
| --- | --- | --- | --- |
| 1 | | | |
| 2 | | | |
| 3 | | | |
| 4 | | | |
| 5 | | | |
| 6 | | | |
| 7 | | | |
| 8 | | | |

## 8. Brechas y observaciones

- **Entorno desplegado:** no se probó en Azure. Esta evidencia es solo local.
- **Responsable de la aprobación ordinaria:** si el usuario autenticado no existe
  en la base, la aprobación sigue adelante con el actor vacío en
  `Booking:CONFIRM` (comportamiento previo, sin cambios). En la práctica requiere
  un token válido de un usuario borrado. No se cambió porque hay pruebas
  existentes que aprueban con un identificador inventado.
- **Rechazo concurrente con una cancelación administrativa:** se probó la
  aprobación contra la cancelación administrativa y el rechazo contra la de la
  clienta. El rechazo contra la administrativa usa el mismo bloqueo, pero no
  tiene una prueba propia.
- **Referencias de la aprobación:** `Booking:CONFIRM` no incluye los
  identificadores del comprobante y del pago. Se pueden obtener por la reserva,
  que tiene un solo pago por transferencia.
- **Integración con la #25:** la rama ya incorpora `dev` con la #25 (merge
  `80ea8bc`). El único conflicto fue el índice `docs/README.md`, que conserva
  los dos enlaces. Las pruebas nuevas suben un PNG completo y pasan con la
  validación de contenido de la #25 (sección 7).

## 9. Responsable y motivo en el historial de comprobantes

En Comprobantes (`/admin/comprobantes`), cada comprobante rechazado muestra, entre
"Enviado: … · Revisado: …" y los estados "Comprobante · Reserva":

- **Rechazado por:** sale de la auditoría `Booking:REJECT_TRANSFER` de ese
  comprobante. Como la reserva puede tener varios comprobantes, la auditoría se
  identifica por `comprobante=<id>:`, no por ser la última de la reserva.
- **Nombre:** se aplica el mismo criterio que en Usuarios: el nombre visible y, si
  no hay, el de la ficha de clienta. Nunca se muestra el correo.
- **Motivo:** sale del pago de ese comprobante (`status_reason` con el pago
  rechazado), no de la cancelación de la reserva.
- **Registros históricos o datos faltantes:** la API devuelve el dato vacío y la
  pantalla muestra "No registrado". Cada dato se muestra aunque falte el otro.
  Los rechazos anteriores a la #26 conservan el motivo, pero no el responsable.
  No se modificaron datos históricos.
- **Pendientes y aceptados:** no muestran estas líneas, y la API los devuelve
  vacíos.
- **Datos expuestos:** la API agrega solo `rejectedBy` y `rejectionReason`. No
  incluye la auditoría, el correo, el estado anterior ni la ruta del archivo.
- **Consultas:** se mantienen la autorización ADMIN, los filtros y la paginación.
  Se hace una consulta de auditorías y otra de fichas por página, no una por
  tarjeta.
- **Presentación:** el motivo se muestra como texto (React no interpreta HTML),
  respeta los saltos de línea y los textos largos se ajustan sin empujar
  "Ver comprobante".

| Prueba | Qué verifica |
| --- | --- |
| `TransferProofAdministrationIntegrationTest.adminHistoryShowsWhoRejectedEachProofAndWhy` | Responsable y motivo reales de dos rechazos. El comprobante histórico de la misma reserva no hereda responsable ni motivo de la cancelación. Usa el nombre de la ficha cuando falta el visible y nunca el correo. Pendientes y aceptados quedan vacíos. Sin auditoría ni rutas en la respuesta. Clienta y colaborador reciben 403. Una consulta de auditorías por página. |
| `AdminTransferProofsPage.test.jsx` (tres pruebas nuevas) | Orden de las líneas. Solo aparecen en rechazados. "No registrado" en cada dato faltante. Motivo con etiquetas y caracteres especiales mostrado como texto, completo aunque sea largo. |

Revisión visual del 29/11/2026 con el build local y la API simulada con datos
ficticios. Se hizo en el navegador integrado, no con Playwright:

- **1280 px:** las líneas quedan en el orden pedido, el botón sigue en una sola
  línea y no hay líneas de rechazo en pendientes ni aceptados.
- **390 px:** nombres y motivos largos, incluso sin espacios, se ajustan en
  varias líneas, sin desplazamiento horizontal y sin superponerse con
  "Ver comprobante".

| Comando, después del cambio | Resultado |
| --- | --- |
| `backend: ./mvnw -o test` (Testcontainers) | 422 pruebas, 0 fallos, 0 errores |
| `frontend: npx vitest run` | 419 pruebas en 51 archivos, todas aprobadas |
| `frontend: npx eslint .` | 0 errores (1 aviso previo en `AuthContext.jsx`) |
| `frontend: tsc -p jsconfig.json --noEmit` (TypeScript 5.6.3) | Sin diagnósticos |
| `frontend: npx vite build` | Correcto |

Verificación manual pendiente, en local:

1. Reiniciar el backend.
2. Rechazar un comprobante desde Pendientes.
3. En Comprobantes, filtrar por "Rechazado".
4. Revisar en la tarjeta el nombre de quien rechazó (no su correo) y el motivo
   elegido.

Un rechazo anterior a este cambio muestra "Rechazado por: No registrado". No se
verificó en Azure.

## Evidencia complementaria centralizada en #37 — 01/12/2026

Consultar el [registro visual de Azure dev](issue-37-validacion-desplegada.md) y su manifiesto. E01 muestra un turno con pago aprobado; E02/E06 comparten reserva y muestran revisión/rechazo, responsable y motivo. No sustituyen las pruebas transaccionales.

Los estados y pendientes anteriores describen la evidencia de su fecha. Esta adenda incorpora capturas parciales, conserva sus límites y no declara completada la aceptación ni modifica el estado remoto de la issue.
