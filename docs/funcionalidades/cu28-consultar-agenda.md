# Consultar la agenda (CU28, issue #32)

Desde **Agenda** o **Mis turnos profesionales**, el personal empieza en la semana actual de Uruguay. Puede navegar entre semanas, ir a una fecha o consultar un rango de hasta 31 días en **Historial**. La consulta admite servicio y estado. La administradora también puede elegir un profesional. Los colaboradores consultan el ámbito de su ficha profesional.

## Semana e historial

- La semana muestra reservas, retenciones vigentes, bloques del centro y del profesional, y los inicios disponibles por servicio y profesional. La disponibilidad considera la duración, la espera, los horarios, las restricciones y la ocupación, incluso cuando se filtra la lista de reservas por estado o servicio. La visualización administrativa permite consultar días pasados y el día actual con independencia de la antelación exigida para reservar en línea.
- Un período sin turnos sigue mostrando los horarios y bloqueos configurados para las ofertas habilitadas. Los horarios disponibles de cada día se despliegan desde su resumen.
- El historial incluye canceladas, rechazadas y vencidas. Una retención con plazo cumplido aparece como vencida desde la consulta, aunque la tarea de expiración todavía no haya actualizado la base.
- El detalle vuelve a solicitar la reserva, muestra por separado estado de la reserva, medio y estado del pago, comprobantes y uso de cuponera cuando corresponde. Revalida el detalle antes de abrir Cancelar, Reprogramar o Pendientes. CU30 y CU31 aplican sus propias validaciones al guardar. CU29 y CU32 requieren sus flujos administrativos correspondientes.

## API

Ambos recursos son de solo lectura y requieren rol administrativo o colaborador con ficha profesional.

| Recurso | Parámetros y respuesta |
| --- | --- |
| `GET /api/v1/staff/bookings/agenda` | `from` y `through` inclusivos en formato ISO `YYYY-MM-DD`. Opcionales `professionalId`, `serviceId`, `status` y `history`. Devuelve reservas del período, opciones de servicio del ámbito autorizado y el próximo vencimiento pertinente. La vista semanal incluye disponibilidad, bloqueos y jornadas especiales. |
| `GET /api/v1/staff/bookings/{bookingId}/agenda-detail` | Devuelve estado efectivo, estado de pago, comprobantes y acciones habilitadas para la reserva. |

Las fechas y horas de atención son locales al negocio (`America/Montevideo`), y los plazos de actualización se entregan como instantes. La API reutiliza las reglas y entidades de agenda, reservas y pagos existentes. Un período fuera de rango o un servicio ajeno al ámbito devuelve 422. Solicitar otro profesional o su reserva como colaborador devuelve 404.

## Verificación

| Escenario | Evidencia |
| --- | --- |
| Filtros, historial, semana vacía, comprobantes y estado de pago | `StaffBookings.test.jsx`. |
| Detalle modificado antes de una acción y reintento ante error | `StaffBookings.test.jsx`. |
| Retención vencida en el límite, pago separado y consulta sin mutación | `StaffAgendaServiceTest`. |
| Permisos, filtros, disponibilidad, bloqueos y retenciones con PostgreSQL | `AdminAgendaIntegrationTest`, mediante Testcontainers. |

Resultado local de la entrega. Pasaron las 366 pruebas de frontend y las 23 pruebas seleccionadas del backend con JDK 25. Pasaron también la compilación y el chequeo de tipos del frontend. Testcontainers requiere un entorno Docker para ejecutar las pruebas contra PostgreSQL.

Para una revisión manual, abrir Agenda con un administrador y con dos colaboradores. Configurar un servicio, un bloqueo y una reserva en una semana de prueba. Seleccionar el servicio, navegar al día y comprobar que el bloqueo no se ofrece como disponible. Cancelar la reserva desde otra sesión y volver a abrir su detalle o intentar una acción sobre el detalle abierto. Confirmar el cambio en la semana y buscar la reserva cancelada en el historial del mismo período.
