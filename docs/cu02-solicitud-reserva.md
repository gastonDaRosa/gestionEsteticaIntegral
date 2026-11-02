# CU02 — Solicitar una reserva: contrato del primer incremento

Este contrato fija qué debe validar el backend al solicitar una reserva. El servicio transaccional de #110 crea la reserva pendiente y su retención. La API de #111 conecta ese servicio con la identidad autenticada. CU01 puede mostrar horarios, pero CU02 siempre debe revalidar el horario seleccionado.

## Solicitud implementada

- Cliente: se obtiene de la sesión autenticada; no se acepta un identificador de cliente enviado por el navegador.
- Oferta: identificador de ProfessionalService, que determina profesional y tratamiento. No alcanza con enviar solo el identificador del tratamiento.
- Inicio: fecha y hora local de America/Montevideo. El fin se calcula en el servidor con la duración vigente del tratamiento.
- Medio de pago: MERCADO_PAGO, BANK_TRANSFER o CASH, como valores admitidos por el contrato actual. La habilitación configurable de cada medio depende de CU21; la reserva con cuponera pertenece a CU15.
- Precio, seña, estado y plazo de retención: los determina el servidor; no se aceptan como datos de entrada confiables.
- Los reintentos de la misma solicitud son idempotentes mediante una clave UUID por cliente: #110 conserva la clave y los datos originales de la operación. #111 la recibe en el encabezado Idempotency-Key.

## Contrato HTTP de #111

POST /api/v1/bookings, con sesión autenticada e Idempotency-Key (UUID generado
por el cliente para esta intención de reserva). Ejemplo de cuerpo:

~~~json
{
  "professionalServiceId": "00000000-0000-0000-0000-000000000001",
  "startsAt": "2035-06-08T10:00:00",
  "paymentMethod": "MERCADO_PAGO"
}
~~~

Una creación exitosa, incluido un reintento con la misma clave, responde 201 con bookingId, professionalServiceId,
startsAt, endsAt, agreedPrice, agreedDeposit, paymentMethod, status y heldUntil.
Las fechas y horas locales se interpretan en America/Montevideo. Repetir la
misma clave con el mismo cuerpo devuelve la misma operación; usarla con otro
cuerpo produce conflicto. El servicio de #110 ya persiste esta garantía.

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

## Resultado implementado en #110

Una solicitud aceptada crea una reserva pendiente con identificador, oferta, inicio, fin, precio y seña acordados, medio de pago, estado y vencimiento de la retención. No se presenta como confirmada antes de cumplirse la condición correspondiente:

- MERCADO_PAGO: PENDING_PAYMENT hasta la confirmación del pago.
- BANK_TRANSFER: PENDING_PAYMENT; al presentar comprobante pasa a PENDING_TRANSFER_VALIDATION hasta su validación.
- CASH: PENDING_CASH_APPROVAL hasta la aprobación administrativa; el cobro se registra al asistir.

La configuración actual prevé 12 horas para pago en línea o transferencia y 24 horas para aprobación de efectivo. #110 aplica esos plazos al crear la reserva pendiente. El registro pendiente ocupa el horario en la validación de disponibilidad. #19 deberá marcar como vencida la reserva y liberar el horario al terminar el plazo. Los importes acordados se conservan aunque cambie después el catálogo.

## Respuestas de error

Una solicitud inválida no altera la agenda. La API responde 401 sin sesión, 400 ante datos mal formados o faltantes, 422 sin ficha Client o ante una regla de negocio incumplida, 404 si la oferta no existe, 409 si el horario se ocupó o la clave ya corresponde a otra intención, y 500 genérico ante un fallo inesperado. El cliente puede consultar horarios nuevos y volver a intentarlo. La confirmación de pago, la validación de transferencia y las notificaciones quedan en sus casos de uso respectivos.

## Alcance pendiente

El servicio de #110 recibe un clientId interno. La API de #111 lo obtiene de la sesión autenticada mediante la ficha Client; el navegador solo envía oferta, inicio, medio de pago y la clave de idempotencia. La entidad conserva precio, seña, medio de pago y vencimiento acordados. Aún no hay una fuente de condiciones comerciales versionadas para guardar su texto histórico; esto queda pendiente de definir e implementar antes de cerrar el entregable correspondiente de #110. La liberación automática de retenciones vencidas corresponde a #19. La migración SQL de referencia para request_key y request_signature está en backend/src/main/documents/migrations/issue-15-booking-request.sql y debe incorporarse al esquema versionado cuando se complete #103.
## Flujo web de #112

CU01 deberá enlazar al horario elegido con la ruta
/reservar?professionalServiceId=<UUID>&startsAt=<fecha-hora-local>.
Sin ambos parámetros, la pantalla explica que primero debe elegirse un horario;
no inventa disponibilidad. CU02 consulta
GET /api/v1/bookings/preview?professionalServiceId=<UUID>&startsAt=<fecha-hora-local>
para mostrar tratamiento, profesional, duración, precio y seña vigentes. Esta
consulta pública no retiene el horario: el POST vuelve a comprobarlo.

La pantalla móvil permite escoger Mercado Pago, transferencia o efectivo y
envía el POST con una clave de idempotencia por intención de reserva. Un reintento
tras un fallo de red conserva esa clave mientras la pantalla siga abierta. Si
el horario se ocupa, muestra el conflicto y retira la acción de envío. La
respuesta exitosa muestra número de reserva, importes acordados, vencimiento y
el siguiente paso, siempre como pendiente. Si es necesario iniciar sesión, el
enlace de ingreso o registro conserva la selección del turno.

La selección pública de horarios de CU01 aún no enlaza a esta ruta. La
configuración administrativa de medios de pago y las condiciones comerciales
versionadas tampoco están disponibles; por ahora se muestran los tres medios
admitidos por el contrato de CU02 y las condiciones de confirmación que sí están
definidas. No se inicia ningún cobro ni se carga un comprobante en este flujo.
