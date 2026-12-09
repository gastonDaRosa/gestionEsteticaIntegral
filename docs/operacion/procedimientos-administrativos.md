# Procedimientos de operación administrativa (issue #38)

Guía para la administradora y las colaboradoras: cómo registrar, resolver,
cancelar y reprogramar reservas desde el panel, qué efectos tiene cada
operación sobre pagos y retenciones, y cómo repetir la demostración del
Sprint 3 comprobando los resultados esperados.

Describe el comportamiento de `dev` a diciembre de 2026. Cada procedimiento
enlaza con su CU y con la evidencia de la [issue #37](../pruebas/issue-37-validacion-desplegada.md).
Cuando el código y este documento no coincidan, manda el código y hay que
actualizar este archivo.

## 1. Roles y permisos

El servidor controla todos los permisos. Ocultar un botón en la interfaz no
alcanza: cada endpoint vuelve a comprobar rol, profesional asignado y estado.

| Operación | Administradora | Colaboradora | CU |
| --- | --- | --- | --- |
| Consultar la agenda | Todas las profesionales, con filtros | Solo sus turnos (**Mis turnos**) | CU28 |
| Registrar una reserva | Para cualquier profesional habilitada | Solo turnos propios y con el permiso **Configurar disponibilidad** (`MANAGE_AGENDA`) | CU29 |
| Aprobar o rechazar efectivo al asistir | Todas | Solo de sus turnos | CU24, CU46 |
| Aprobar una solicitud sin anticipo | Sí | No | CU46 |
| Validar o rechazar una transferencia | Sí | No | CU23 |
| Revisión tardía de una transferencia | Sí | No | CU23, CU25 |
| Cancelar una reserva | Todas | Solo de sus turnos | CU30 |
| Reprogramar una reserva | Todas | Solo de sus turnos | CU31 |
| Registrar una devolución | Sí | No | CU30 |

Si una colaboradora intenta operar una reserva de otra profesional, el
servidor deniega el acceso (403 al cancelar) o responde como si la reserva no
existiera (404 al reprogramar, consultar o decidir efectivo). Sin sesión, la
respuesta es 401.

> Diferencia a validar con el equipo: registrar una reserva exige el permiso
> `MANAGE_AGENDA`, pero cancelar y reprogramar un turno propio no lo exigen.
> Ver la sección 9.

## 2. Estados de una reserva

| Estado | Significado | ¿Retiene el horario? |
| --- | --- | --- |
| `PENDING_PAYMENT` | Espera el pago en línea o el comprobante de transferencia | Sí, hasta `heldUntil` |
| `PENDING_TRANSFER_VALIDATION` | Comprobante subido, espera revisión | Sí, hasta `heldUntil` |
| `PENDING_CASH_APPROVAL` | Pide pagar en efectivo al asistir | Sí, hasta `heldUntil` |
| `PENDING_ADMIN_APPROVAL` | Servicio sin anticipo, espera aprobación | Sí, hasta `heldUntil` |
| `CONFIRMED` | Turno confirmado | Sí |
| `EXPIRED` | Venció la retención sin resolverse | No |
| `PAYMENT_REJECTED` | Mercado Pago rechazó el pago | No |
| `CASH_REJECTED` | El personal rechazó la solicitud en efectivo | No |
| `CANCELLED_BY_CLIENT` | La clienta canceló desde la web | No |
| `CANCELLED_BY_BUSINESS` | La estética canceló, o rechazó la transferencia | No |

Los estados `PENDING_ATTENDANCE_CONFIRMATION`, `ATTENDED` y `NO_SHOW` existen
en el modelo, pero su registro corresponde a CU32 (Sprint 5).

## 3. Plazos

| Plazo | Valor | Dónde se cambia |
| --- | --- | --- |
| Retención para pagar en línea o subir el comprobante | Configurable (horas) | **Pagos → Para pagar o subir el comprobante** |
| Retención para aprobar efectivo o una solicitud sin anticipo | Configurable (horas) | **Pagos → Para aprobar solicitudes sin anticipo** |
| Validación de una transferencia desde que se sube el comprobante | 24 h | `app.business-rules.transfer-validation-hold-hours` |
| Antelación mínima para que la clienta cancele o reprograme sola | 24 h (con 24 h exactas todavía puede) | `CancellationPolicy` |
| Reprogramaciones que la clienta puede hacer sola | 1 por reserva | `Booking.MAX_CLIENT_RESCHEDULES` |
| Revisión de retenciones vencidas | Cada minuto | `app.business-rules.hold-expiration-interval` |

Ninguna retención supera el inicio del turno: si el plazo terminaría después,
vence al comenzar el turno. Al vencer, un proceso automático pasa la reserva a
`EXPIRED`, libera el horario y deja una auditoría `Booking:EXPIRE` sin
responsable. La agenda ya muestra como vencida una retención pasada aunque el
proceso todavía no haya corrido.

## 4. Procedimientos

### 4.1 Registrar una reserva (CU29, issue #33)

1. Ir a **Agenda → Registrar reserva**.
2. Buscar a la clienta por nombre, teléfono o correo. Si no existe, cargar
   nombre y al menos un teléfono o correo. La ficha nueva se guarda en ese
   momento, sin cuenta ni invitación.
3. Elegir servicio, profesional, fecha y uno de los horarios ofrecidos.
4. Revisar el resumen: precio, condiciones, importe requerido y saldo.
5. Si el servicio exige seña o pago total, confirmar que se recibió **en
   efectivo** el importe exacto mostrado. Si el dinero todavía no se recibió,
   no se puede registrar por este medio.
6. Confirmar.

**Resultado esperado.** La reserva queda `CONFIRMED`, sin retención. Si hubo
importe requerido, se crea un pago `CASH` aprobado por ese importe. Si no, la
reserva queda con `NO_UPFRONT` y sin pago. Se audita `Booking:REGISTER_BY_STAFF`.

**Si algo cambia.** Si el horario se ocupa o cambian las condiciones del
servicio, el diálogo vuelve a los horarios. La ficha ya creada se conserva.
Reenviar la misma solicitud devuelve la reserva existente, no crea otra.

Evidencia: L01 en la [matriz local de #37](../pruebas/issue-37-regresion-local.md#matriz-de-escenarios).
Detalle técnico: [CU29](../funcionalidades/cu29-registro-administrativo-reserva.md).

### 4.2 Resolver una solicitud en efectivo al asistir (CU24 y CU46, issue #36)

1. Ir a **Pendientes → Aprobar** y abrir la solicitud. La tarjeta muestra el
   plazo de retención, las reservas anteriores y las inasistencias.
2. **Aprobar**: la reserva pasa a `CONFIRMED`. **No** se registra un cobro: la
   clienta paga al asistir.
3. **Rechazar**: se puede indicar un motivo de hasta 500 caracteres. La reserva
   pasa a `CASH_REJECTED` y el horario se libera.

Solo se puede decidir mientras la retención siga vigente. Si dos personas
deciden a la vez, se registra una sola decisión y la otra recibe un conflicto.
La clienta ve «Solicitud rechazada» y la invitación a reservar con otro medio.

Evidencia: EF01 (E14 a E17) en el [informe desplegado](../pruebas/issue-37-validacion-desplegada.md#ef01--efectivo-aprobado-sin-registrar-el-cobro)
y L08 en la matriz local. Detalle: [CU24](../funcionalidades/cu24-decision-efectivo.md).

### 4.3 Aprobar una solicitud sin anticipo (CU46)

Solo la administradora, desde **Pendientes → Aprobar**. La reserva pasa a
`CONFIRMED` y el precio completo queda como saldo a cobrar al asistir. Si la
retención vence antes, la reserva expira y la clienta debe volver a pedirla.

### 4.4 Validar o rechazar una transferencia (CU23, issues #25 y #26)

1. Ir a **Pendientes → Pagos** y abrir el comprobante con **Ver comprobante**.
2. **Aprobar**: la reserva pasa a `CONFIRMED` y el pago y el comprobante quedan
   aprobados.
3. **Rechazar**: el motivo es obligatorio (hasta 500 caracteres). El
   comprobante y el pago quedan rechazados y la reserva pasa a
   `CANCELLED_BY_BUSINESS`, con el horario liberado. Se guardan el responsable,
   el motivo y los estados anteriores (`Booking:REJECT_TRANSFER`).

**Revisión tardía.** Si la retención venció sin revisión, el comprobante sigue
en **Historial de comprobantes** con la acción de revisión tardía:

- Si el turno es futuro y el horario sigue libre, se confirma la misma reserva
  con el mismo pago.
- Si el turno ya pasó o el horario se ocupó, no cambia nada y hay que
  coordinar a mano con la clienta.
- Si la reserva había sido cancelada por la estética, el pago queda
  acreditado pero bloqueado y pasa a **Devoluciones**. La reserva no se
  reactiva.

Evidencia: E01 a E08 en el [informe desplegado](../pruebas/issue-37-validacion-desplegada.md#2-inventario-y-resultado-observado),
L05, L06 y L13 en la matriz local, y los documentos de [#24](../pruebas/issue-24-comprobantes-azure.md),
[#25](../pruebas/issue-25-carga-comprobantes.md) y [#26](../pruebas/issue-26-revision-transferencias.md).

### 4.5 Pago en línea con Mercado Pago (CU11 y CU45)

No requiere acción del personal: el webhook confirma la reserva cuando la
orden queda acreditada. Si el pago llega después del vencimiento, la
reconciliación revisa si el horario sigue libre antes de confirmar. Para
verificar un caso, abrir la reserva en **Agenda** y comprobar estado y pago.

Evidencia: MP01 (E09 a E13) en el [informe desplegado](../pruebas/issue-37-validacion-desplegada.md#mp01--orden-de-prueba-acreditada-evidencia-aportada-por-el-usuario),
L09 y L10 en la matriz local. Detalle: [CU45](../funcionalidades/cu45-confirmacion-pago-en-linea.md).

### 4.6 Cancelar una reserva (CU30, issue #34)

1. En **Agenda**, abrir la reserva y elegir **Cancelar reserva**.
2. Revisar el resumen: reserva, pagos registrados e importe a devolver.
3. Escribir el motivo (obligatorio, hasta 500 caracteres).
4. Si la reserva tiene sesiones de cuponera reservadas, elegir si se liberan o
   se consumen (ver sección 7).
5. Confirmar.

**Cuándo se puede.** Reservas confirmadas y solicitudes con retención vigente,
siempre antes del inicio del turno. No tiene límite de antelación: el límite
de 24 horas es solo para la clienta.

**Resultado esperado.** La reserva pasa a `CANCELLED_BY_BUSINESS`, el horario
se libera y se audita `Booking:CANCEL_BY_BUSINESS` con responsable, motivo,
valores previos e importe a devolver. Se registra el aviso a la clienta (ver
sección 8). La clienta ve «Reserva cancelada por la estética».

**Si algo cambió.** Si entre la consulta y la confirmación cambió el horario,
el estado, un pago o un comprobante, no se cancela: el diálogo muestra el
resumen actualizado para confirmar de nuevo.

**Efecto sobre pagos.** Los pagos aprobados quedan como devolución pendiente
(sección 4.8). Un comprobante pendiente se puede revisar después: si se
acredita, el importe pasa a devoluciones y la reserva sigue cancelada.

Evidencia: L04, L05 y L07 en la matriz local. Detalle: [CU30](../funcionalidades/cu30-cancelacion-administrativa.md).

### 4.7 Reprogramar una reserva (CU31, issue #35)

1. En **Agenda**, abrir una reserva **confirmada** y elegir **Reprogramar**.
2. Elegir fecha y uno de los horarios libres de la misma profesional y el
   mismo servicio.
3. Revisar el resumen y confirmar.

**Cuándo se puede.** Solo reservas `CONFIRMED`, antes del inicio y con el
servicio todavía publicado. Las solicitudes pendientes no se reprograman: se
resuelven primero.

**Resultado esperado.** Cambia el horario de la misma reserva. Se conservan
el identificador, los pagos y los comprobantes, y se audita `Booking:RESCHEDULE`.
El horario anterior queda libre. La reprogramación de la estética **no**
consume la única reprogramación que tiene la clienta.

**Si algo cambió.** Si el turno ya no tiene el horario que se mostró, o el
destino se ocupó, se conserva el horario original y hay que volver a elegir.
Si falla el registro del aviso, el cambio igual queda guardado y la agenda
muestra una advertencia.

Evidencia: L02, L03 y L07 en la matriz local. Detalle: [CU31](../funcionalidades/cu31-reprogramacion-administrativa.md).

### 4.8 Registrar una devolución (CU30)

1. Hacer la devolución por el medio que corresponda (fuera del sistema).
2. Ir a **Pendientes → Devoluciones**. **Ver cancelación** muestra turno,
   responsable, fecha, motivo y pago.
3. Elegir **Registrar devolución** e indicar la referencia.

El pago pasa a `REFUNDED` y se guardan importe, fecha, referencia y
responsable. Repetir la operación no la duplica. Solo aparecen pagos de
reservas **canceladas por la estética** (ver sección 9).

## 5. Reglas de la clienta que cambian con estas operaciones

| Situación | Lo que puede hacer la clienta |
| --- | --- |
| Cancelar sola (CU14) | En pendiente de pago, comprobante en revisión, pendiente de aprobación o confirmada, con 24 h o más de antelación. Con menos, el sitio le pide comunicarse con la estética. |
| Reprogramar sola (CU15) | Solo confirmada o con comprobante en revisión, con 24 h o más, y una sola vez por reserva. El plazo de validación del comprobante no cambia. |
| Después de una cancelación de la estética | No puede reprogramar ni cancelar. Ve «Reserva cancelada por la estética». Si pagó, la estética coordina la devolución. |
| Después de un rechazo de efectivo | La reserva queda cerrada; puede pedir un turno nuevo con otro medio. |
| Después de una reprogramación de la estética | Ve el nuevo horario. Mantiene su reprogramación disponible si no la había usado. |
| Si cancela con un pago aprobado | El pago queda registrado y el sitio le avisa que la estética la va a contactar para devolverlo o dejarlo a favor. |

Cuando la clienta reprograma sola, también se registra un aviso para cada
administradora con teléfono cargado (`CLIENT_BOOKING_RESCHEDULED`).

## 6. Auditoría

Toda decisión queda en `audit_logs` con responsable, fecha, estado anterior y
nuevo. Entidades usadas: `Booking:REGISTER_BY_STAFF`, `Booking:CONFIRM`,
`Booking:REJECT_CASH`, `Booking:REJECT_TRANSFER`, `Booking:CANCEL`,
`Booking:CANCEL_BY_BUSINESS`, `Booking:RESCHEDULE`, `Booking:EXPIRE` y
`Payment:APPROVE_CANCELLED_BOOKING`.

## 7. Flujos pendientes de otras iteraciones

Estos flujos dependen de funciones que todavía no existen. El procedimiento
de Sprint 3 los deja preparados, pero no se pueden demostrar de punta a punta.

| Flujo | Qué existe hoy | Escenario pendiente | Iteración |
| --- | --- | --- | --- |
| Cuponeras al cancelar | El diálogo de cancelación pide liberar o consumir las sesiones reservadas y registra el movimiento | Cancelar una reserva hecha con cuponera y verificar el movimiento y el saldo. Hoy no hay forma de crear esa reserva (CU18) | Sprint 4: [#45](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/45) CU18, [#47](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/47) CU25, [#48](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/48) QA, [#49](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/49) reglas de sesiones |
| Envío externo de avisos | Se registra la notificación en la tabla `notifications` (cancelación, reprogramación, decisión de efectivo). Sin teléfono, queda pendiente y la agenda lo indica | Comprobar que el aviso llega a la clienta y que los fallos se reintentan | Sprint 6: [#65](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/65) CU49 |
| Reservas por WhatsApp | Nada: las reservas del Sprint 3 son solo web o del panel | Registrar, cancelar y reprogramar una reserva hecha por WhatsApp y comprobar coherencia con la web | Sprint 6: [#60](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/60), [#61](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/61), [#67](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/67), [#68](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/68) |
| Asistencia e inasistencia | Los estados existen; la tarjeta de efectivo cuenta inasistencias previas | Registrar el resultado de la atención | Sprint 5: [#54](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/54) CU32 |

## 8. Avisos a la clienta

Las operaciones guardan primero el cambio y después registran el aviso. Si el
aviso falla o la clienta no tiene teléfono, la operación no se revierte: la
respuesta incluye `noticeQueued = false` y la agenda muestra la advertencia.
El envío real por WhatsApp o correo corresponde a CU49 (sección 7).

## 9. Brechas detectadas al documentar

1. **Permiso de las colaboradoras.** Registrar exige `MANAGE_AGENDA`; cancelar
   y reprogramar un turno propio no. Confirmar con Leniza si una colaboradora
   sin ese permiso debe poder cancelar o reprogramar sus turnos.
2. **Devolución cuando cancela la clienta.** Si la clienta cancela con un pago
   aprobado, el sitio le promete contacto para devolver o dejar a favor, pero
   **Devoluciones** solo lista cancelaciones de la estética. Mientras tanto, la
   administradora debe buscar esas reservas en **Agenda → Historial**.
3. **Comprobante pendiente cuando cancela la clienta.** Si la clienta cancela
   con el comprobante en revisión, este deja de aparecer en **Pendientes** y
   la revisión tardía no lo acepta. La transferencia se coordina a mano.
4. **Pagos fuera de plazo.** La revisión tardía cubre transferencias; la
   gestión completa de incidencias es CU25 (Sprint 4, #47).

## 10. Demostración repetible

### Preparación

- Ambiente: local con perfil `dev` o Azure dev. Anotar commit de frontend y
  backend y la URL del ambiente antes de empezar.
- Cuentas: `admin@demo.example.test`, `agenda@demo.example.test`,
  `sinpermisos@demo.example.test` y `cliente@demo.example.test`
  ([usuarios demo](../desarrollo/demo-users.md)). Hacen falta además dos
  profesionales con usuario colaborador para probar el alcance por profesional.
- Datos: al menos un servicio publicado con seña, uno sin anticipo y uno con
  efectivo al asistir habilitado, y horarios cargados para los próximos días.
  Ver [precarga de servicios](../desarrollo/precarga-servicios.md).
- Usar solo datos sintéticos y los comprobantes de `docs/pruebas/datos/`.

### Escenarios

| # | Escenario | Pasos | Resultado esperado | Evidencia de referencia |
| --- | --- | --- | --- | --- |
| D01 | Registrar con seña | Admin registra para una clienta nueva un servicio con seña y confirma el efectivo | `CONFIRMED`, pago `CASH` aprobado por la seña, saldo visible | L01 |
| D02 | Registrar sin permiso | Ingresar con `sinpermisos` | No aparece **Registrar reserva**; el endpoint responde 403 | L07 |
| D03 | Horario disputado | Dos sesiones intentan el mismo horario | Una sola reserva; la otra vuelve a elegir horario | L01 |
| D04 | Aprobar efectivo | Clienta pide efectivo; colaboradora de ese turno aprueba | `CONFIRMED` y «Se paga en efectivo al asistir», sin pago registrado | EF01, E17, L08 |
| D05 | Rechazar efectivo | Clienta pide efectivo; admin rechaza con motivo | `CASH_REJECTED`, horario libre, motivo en auditoría | E14, L08 |
| D06 | Rechazar transferencia | Clienta sube comprobante; admin rechaza con motivo | `CANCELLED_BY_BUSINESS`, pago y comprobante rechazados, responsable y motivo visibles | E06, L13 |
| D07 | Pago en línea | Clienta paga con Mercado Pago de prueba | Webhook 200, pago aprobado, reserva confirmada | MP01, E09–E13 |
| D08 | Cancelar con pago | Admin cancela una reserva con seña aprobada | `CANCELLED_BY_BUSINESS`, horario libre, aparece en **Devoluciones** | L04, L05 |
| D09 | Registrar devolución | Admin registra la referencia de D08 | Pago `REFUNDED`, sale de **Devoluciones** | CU30 |
| D10 | Cancelar turno ajeno | Colaboradora intenta cancelar un turno de otra profesional | No lo ve en su agenda; el endpoint de cancelación responde 403 y el de reprogramación 404 | L07 |
| D11 | Reprogramar | Admin reprograma una reserva confirmada | Mismo identificador y pagos, horario anterior libre; la clienta conserva su reprogramación | L02 |
| D12 | Reprogramar con datos viejos | Abrir la reprogramación en dos sesiones y confirmar en las dos | La segunda recibe conflicto y conserva el horario de la primera | L02, L03 |
| D13 | Vencimiento | Dejar vencer una solicitud en efectivo e intentar aprobarla | `EXPIRED`, horario libre, la aprobación responde «El plazo de esta solicitud venció» | L06 |
| D14 | Reglas de la clienta | Con menos de 24 h, intentar cancelar y reprogramar desde la web; reprogramar dos veces con más de 24 h | Mensajes de «comunicate con la estética» y de límite de una reprogramación | L07 |

Registrar cada corrida con fecha, ambiente, commit, escenario, resultado y
brechas, con el mismo formato del [informe de #37](../pruebas/issue-37-validacion-desplegada.md#4-registro-de-ejecución-y-procedencia).

### Pruebas automatizadas relacionadas

Desde `backend`, con Docker en ejecución:

```bash
mvn "-Dtest=BookingRequestServiceIntegrationTest,BookingCancellationIntegrationTest,ClientRescheduleIntegrationTest,TransferReviewIntegrationTest,StaffBookingRegistrationTest,CancellationPolicyTest,ReschedulePolicyTest" test
```

Desde `frontend`:

```bash
npm test -- StaffBookings AdminPanelPages AdminTransferProofsPage BookingRescheduleDialog StaffBookingRegistrationDialog
```

En Windows usar `mvnw.cmd` y `npm.cmd`.
