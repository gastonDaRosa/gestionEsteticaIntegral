# CU02 — Solicitar una reserva: contrato del primer incremento

Este contrato fija qué debe validar el backend al solicitar una reserva. La API, la creación de la reserva y la retención efectiva del horario corresponden a los siguientes incrementos (#110 y #111). CU01 puede mostrar horarios, pero CU02 siempre debe revalidar el horario seleccionado.

## Solicitud prevista

- Cliente: se obtiene de la sesión autenticada; no se acepta un identificador de cliente enviado por el navegador.
- Oferta: identificador de ProfessionalService, que determina profesional y tratamiento. No alcanza con enviar solo el identificador del tratamiento.
- Inicio: fecha y hora local de America/Montevideo. El fin se calcula en el servidor con la duración vigente del tratamiento.
- Medio de pago: MERCADO_PAGO, BANK_TRANSFER o CASH, según las condiciones habilitadas. La reserva con cuponera pertenece a CU15.
- Precio, seña, estado y plazo de retención: los determina el servidor; no se aceptan como datos de entrada confiables.
- Los reintentos de la misma solicitud serán idempotentes mediante Idempotency-Key; #110 persistirá la clave de operación antes de exponer la API.

## Contrato HTTP previsto para #111

POST /api/v1/bookings, con sesión autenticada e Idempotency-Key (UUID generado
por el cliente para esta intención de reserva). Ejemplo de cuerpo:

~~~json
{
  "professionalServiceId": "00000000-0000-0000-0000-000000000001",
  "startsAt": "2035-06-08T10:00:00",
  "paymentMethod": "MERCADO_PAGO"
}
~~~

Una creación exitosa responde 201 con bookingId, professionalServiceId,
startsAt, endsAt, agreedPrice, agreedDeposit, paymentMethod, status y heldUntil.
Las fechas y horas locales se interpretan en America/Montevideo. Repetir la
misma clave con el mismo cuerpo devuelve la misma operación; usarla con otro
cuerpo produce conflicto. #110 implementará la persistencia de esta garantía.

## Reglas que se comprueban antes de guardar

1. La cuenta está activa y existe una ficha Client; el tratamiento está publicado y ProfessionalService está habilitada para un profesional activo.
2. La agenda del centro está configurada y se cumple su antelación mínima. Las restricciones por fecha, franja y tratamiento se aplican a todas las ofertas.
3. GENERAL requiere que el intervalo completo esté cubierto por el horario habitual del centro y por el horario recurrente vigente del profesional.
4. SPECIFIC_WINDOWS requiere una ventana fechada publicada o una regla semanal publicada de esa oferta. Puede estar fuera del horario habitual del centro, pero no elude sus restricciones.
5. Un bloqueo del profesional prevalece sobre todos sus tratamientos. Una ventana exclusiva de otro tratamiento suspende las demás ofertas solo para ese profesional.
6. Una reserva vigente del mismo profesional impide superponer otra, cualquiera sea el tratamiento. Las reservas de otros profesionales no ocupan su horario.
7. El intervalo se vuelve a comprobar en la misma transacción que insertará la reserva. Una consulta previa de CU01 no garantiza que el horario continúe libre.

ProfessionalAvailability define el horario habitual del profesional.
ServiceAvailability define fechas puntuales para un ProfessionalService y
RecurringServiceAvailability define su regla semanal. ProfessionalService es el
vínculo entre profesional y tratamiento; la regla no duplica ese vínculo.

La disponibilidad específica puede configurarse mediante ventanas de fechas puntuales
o mediante una regla semanal con día, horario y período de vigencia. La regla
se aplica automáticamente a cada semana del período; no hay un máximo de días
por mes ni está limitada al tratamiento láser. Leniza puede ofrecerlo un día
aislado, varios días o semanalmente. El alquiler de la máquina, cuando
corresponda, se organiza fuera de la aplicación y no es un dato ni una
validación de estas reglas.

## Resultado previsto

Una solicitud aceptada crea una reserva pendiente con identificador, oferta, inicio, fin, precio y seña acordados, medio de pago, estado y vencimiento de la retención. No se presenta como confirmada antes de cumplirse la condición correspondiente:

- MERCADO_PAGO: PENDING_PAYMENT hasta la confirmación del pago.
- BANK_TRANSFER: PENDING_PAYMENT; al presentar comprobante pasa a PENDING_TRANSFER_VALIDATION hasta su validación.
- CASH: PENDING_CASH_APPROVAL hasta la aprobación administrativa; el cobro se registra al asistir.

La configuración actual prevé 12 horas para pago en línea o transferencia y 24 horas para aprobación de efectivo. #110 y #18 deben aplicar esos plazos al crear y retener; #19 liberará las reservas vencidas. Los importes acordados se conservan aunque cambie después el catálogo.

## Fallos previstos

Una solicitud inválida no altera la agenda. La API deberá distinguir autenticación ausente, oferta no disponible, datos inválidos y conflicto porque el horario se ocupó o cambió. El cliente puede consultar horarios nuevos y volver a intentarlo. La confirmación de pago, la validación de transferencia y las notificaciones quedan en sus casos de uso respectivos.