# Issue #10 — Configurar disponibilidad de la agenda (CU20)

## Alcance implementado

Un ADMIN activo puede configurar la agenda única del centro desde `/admin/agenda`:

- Horario habitual semanal: varias franjas por día; sin franjas significa cerrado.
- Restricciones: día completo, rango de días inclusivo o la misma franja horaria
  aplicada a cada día de un rango.
- Bloqueo completo o habilitación exclusiva de servicios publicados de CU19.
- Consulta y modificación de restricciones existentes, sin eliminación en la UI.
- Edición local, cancelación y confirmación explícita antes de persistir.
- Antelación configurable por días calendario de Uruguay. Según lo acordado,
  el valor inicial es 1: se permite reservar hasta las 23:59 del día anterior,
  nunca para el mismo día. Un valor de 2 exige al menos dos días calendario.

Se rechazan franjas y restricciones superpuestas. Los extremos horarios son
semiabiertos: 09:00–10:00 y 10:00–11:00 no se superponen. Las fechas de las
restricciones son inclusivas. Una franja no cruza medianoche. Las restricciones
solo reducen el horario habitual; no abren días ni horarios cerrados.

La restricción se aplica si intersecta cualquier parte del tratamiento, no solo
su hora de inicio. Los intervalos habituales adyacentes permiten atención continua;
un hueco entre franjas no admite tratamientos que lo atraviesen.

La interfaz contempla carga, reintento, agenda sin configurar, servicios no
publicados, confirmación, cancelación y errores de validación o permisos. Usa los
componentes y estilos del proyecto, con formularios adaptables y etiquetas de campos.

## Reservas existentes y concurrencia

Se rechaza cualquier configuración que deje una reserva vigente, actual o futura,
fuera del horario habitual, dentro de un bloqueo o con su servicio no permitido.
La reserva y la configuración anterior permanecen intactas. Los estados vigentes
son pendientes de pago, validación de transferencia o aprobación de efectivo,
confirmadas y pendientes de confirmación de asistencia. Reservas canceladas,
expiradas y finalizadas no bloquean la configuración. Un pendiente no se libera
solo por su fecha de retención: debe cambiar efectivamente a EXPIRED.

La antelación solo afecta nuevas reservas, nunca invalida una existente.
La configuración completa se guarda en una transacción. `version` impide que un
administrador sobrescriba cambios que no vio y se bloquea la fila durante la
validación y el guardado. Ante un error técnico se registra el incidente mediante
el manejador global y se devuelve un error sin confirmar cambios parciales.

## API administrativa

Ambas operaciones exigen JWT propio válido, usuario ACTIVE y rol ADMIN:

| Método | URL                    | Resultado                                                          |
| ------ | ---------------------- | ------------------------------------------------------------------ |
| GET    | `/api/v1/admin/agenda` | Snapshot con `version` y `definition`                              |
| PUT    | `/api/v1/admin/agenda` | Valida y reemplaza el snapshot completo; devuelve la nueva versión |

Ejemplo de cuerpo PUT:

```json
{
  "version": -1,
  "definition": {
    "weeklySlots": [{ "weekday": 1, "startTime": "09:00", "endTime": "18:00" }],
    "restrictions": [
      {
        "id": "2161cb15-0d77-47d9-930a-0ebdf28e605a",
        "startDate": "2035-06-08",
        "endDate": "2035-06-10",
        "startTime": null,
        "endTime": null,
        "type": "BLOCK",
        "serviceIds": []
      }
    ],
    "minimumAdvanceDays": 1
  }
}
```

`version: -1` representa una agenda aún no guardada; después se debe enviar la
versión recibida. Para restringir servicios, usar `ALLOW_SERVICES` y un conjunto
no vacío de UUID de servicios publicados. `BLOCK` requiere `serviceIds: []`.
Los UUID identifican cada restricción y se mantienen al editar. El documento
admite hasta 100 franjas semanales y 500 restricciones; antelación de 1 a 365 días.

Errores: 400 para campos/formato inválidos, 401 sin autenticación, 403 sin permisos,
422 (`INVALID_AGENDA`, `UNAVAILABLE_SERVICES`) para reglas de configuración,
409 (`AGENDA_CHANGED`, `EXISTING_BOOKINGS`) para conflictos y 500 ante fallas técnicas.
Si cambia la versión, la interfaz obliga a recargar antes de guardar otra vez.

## Integración con CU01 y CU02

En esta rama, AgendaService.isAvailable(professionalServiceId, start, end) toma
una oferta concreta de tratamiento y profesional. Combina publicación y estado
de la oferta, antelación, horario y restricciones del centro, horario recurrente
o ventana especial publicada, bloqueos del profesional y reservas vigentes de
ese mismo profesional. Una ventana especial puede quedar fuera del horario
semanal del centro, pero siempre respeta sus restricciones.

CU02 debe llamar a AgendaService.requireAvailableForBooking(...) dentro de la
misma transacción que inserta la reserva. El método bloquea la configuración
del centro hasta terminar esa transacción, de modo que la revalidación y la
inserción se serialicen con otros escritores que usen el mismo método. La
consulta pública de horarios de CU01, la creación de la reserva, la retención
y la liberación siguen siendo incrementos separados.
## Ejecución local y actualización de la base

No se agregaron dependencias ni se requieren nuevas credenciales. Usar JDK 25,
PostgreSQL y las variables de autenticación ya configuradas. En desarrollo,
reiniciar el backend crea la nueva tabla mediante `ddl-auto: update`.
Para actualización explícita, con PostgreSQL levantado y backend detenido:

```powershell
Get-Content -Raw backend/src/main/documents/migrations/issue-10-agenda.sql | docker compose -f docker/docker-compose.yml exec -T postgres psql -v ON_ERROR_STOP=1 -U estetica_admin -d estetica_db
```

No se modifica automáticamente la base del usuario desde esta implementación.
La tabla arranca sin configuración: no se inventan horarios y no hay disponibilidad
hasta que el administrador los guarde. No existe carga inicial de usuarios ADMIN.
`MINIMUM_BOOKING_ADVANCE_DAYS` configura el valor inicial de la antelación antes del
primer guardado; luego prevalece el valor persistido desde la interfaz.

La representación del esquema está en
`backend/src/main/documents/MER-CU20-agenda.md`.

## Validación

Desde `backend`, con `JAVA_HOME` apuntando a JDK 25: `mvn test` (o `./mvnw.cmd test`).
Desde `frontend`: `npm.cmd test`, `npm.cmd run lint`, `npm.cmd run build`.

Las pruebas nuevas cubren reglas temporales y corte de medianoche en Uruguay,
superposiciones, días cerrados, duración completa, bloques diarios, servicios
permitidos, permisos, persistencia, edición, versión desactualizada, protección de
reservas, ocupación y rollback real después de escribir SQL. Las pruebas de React
cubren carga, cancelación, confirmación, edición de restricciones, servicios
publicados, errores, recarga y sesión vencida.

Resultados registrados el 01/11/2026:

- Backend: 135 pruebas aprobadas, sin fallos, errores ni pruebas omitidas; 19
  corresponden a CU20 (7 de reglas y 12 de integración).
- Frontend: 67 pruebas aprobadas, incluidas 8 nuevas de la pantalla de agenda.
  Se ajustó la prueba de navegación anterior porque `/admin/agenda` exige ahora
  autenticación en lugar de mostrar un placeholder público.
- ESLint: sin errores; permanece la advertencia previa de Fast Refresh en
  `AuthContext.jsx`.
- Build de producción: correcto. `git diff --check`: correcto.
- Browser no pudo conectarse por un error de la herramienta; no se acredita
  revisión visual en navegador.
- Docker no está disponible en este entorno de ejecución; el script no se
  aplicó sobre PostgreSQL ni sobre los datos locales del usuario.

Maven se ejecutó con JDK 25 ajustando `JAVA_HOME` en la terminal, porque el Java
que usaba Maven inicialmente no soportaba `release 25`. Maven y esbuild requirieron
ejecución fuera de las restricciones de acceso del entorno. No se cambiaron
variables globales ni configuraciones de Java de la máquina.
