# CU21 — Condiciones de pago de servicios (issue #17)

## Alcance y decisiones acordadas

ADMIN puede consultar y configurar las condiciones de pago de un servicio desde
**Servicios → Condiciones de pago**. La pantalla reutiliza los diálogos, botones,
colores y adaptación móvil del panel existente. Primero se edita, luego se revisa
un resumen y finalmente se confirma; volver a editar o cancelar no guarda datos.

Esta entrega cubre servicios. Las cuponeras quedan fuera del alcance acordado.
Mercado Pago puede habilitarse por servicio cuando el backend tiene configurada
la integración Checkout Pro vía Orders.

Reglas acordadas que precisan la especificación original:

- El servicio conserva su precio y la seña inicial cargados al darlo de alta.
- Se puede configurar pago total o seña fija/porcentual. La seña fija admite 0:
  significa **sin anticipo**, no pago total. Un porcentaje debe ser mayor que 0 y
  hasta 100; una seña fija no puede superar el precio.
- Cuando se admite seña, el cliente puede elegir pagar la seña o el total. El
  backend calcula el importe; no acepta un importe arbitrario del navegador.
- Los precios gratuitos son válidos. Tanto los servicios gratuitos como las
  reservas con seña 0 solicitadas sin pago requieren aprobación de ADMIN.
- Transferencia solo puede habilitarse desde esta configuración cuando existen
  datos bancarios válidos. El cliente recibe los datos acordados con la reserva;
  el comprobante no confirma el turno: debe revisarlo ADMIN.
- El efectivo al asistir solamente puede habilitarse para servicios con precio
  positivo que aceptan reserva sin seña (seña fija de $0). No permite evitar una
  seña obligatoria ni un pago total previo. Conserva su aprobación existente;
  las reservas ya iniciadas mantienen sus condiciones anteriores.
- Plazos fijos: 12 horas para presentar el pago por transferencia y 24 horas para
  aprobar efectivo o solicitudes sin anticipo. Nunca se supera el inicio del turno.
  La revisión de un comprobante presentado conserva el plazo de validación del
  flujo de transferencias existente.
- Si el importe requerido es positivo debe habilitarse transferencia o Mercado
  Pago. El efectivo no sustituye ese anticipo.
- Mercado Pago solo puede habilitarse con precio positivo y con la integración
  configurada en el backend. Siempre cobra el precio completo, incluso si el
  servicio admite una seña.
- Los porcentajes se calculan sobre el precio vigente y se redondean a dos
  decimales con HALF_UP. Se rechazan porcentajes que, con precio positivo,
  produzcan una seña inferior a un centésimo.
- Una seña fija mayor al nuevo precio impide bajar el precio. Si la condición es
  porcentual o de pago total, cambiar el precio recalcula el importe vigente.
- Tras configurar las condiciones, el formulario general no permite cambiar la
  seña independientemente: el backend también protege esta regla.

En la interfaz administrativa, la modalidad se muestra como **Seña**, con la
aclaración de que $0 permite solicitar sin anticipo. Editar servicio no incluye
el campo de seña: se administra desde Condiciones de pago. El alta conserva ese
campo para definir el importe inicial. El checkbox de Mercado Pago se deshabilita
si el precio no es positivo o si la integración del backend no está configurada.
El cliente solo ve Mercado Pago cuando está habilitado para ese servicio y la
integración está disponible.

Los plazos y la revisión de transferencias se documentan aquí; el diálogo de
configuración no muestra ese bloque informativo.

## Arquitectura y persistencia

El caso de uso vive en `payments/controller`, `payments/service` y `payments/dto`.
`PaymentConditions` es un valor de dominio embebido en `TreatmentService`:
mantiene una única política y el campo existente `currentDeposit` como importe
calculado compatible con catálogo y reservas. Los repositorios siguen en
`repository/`; la creación, aprobación y vencimiento de reservas siguen en
`bookings/`. No se modifica la arquitectura del README.

La migración `V3__service_payment_conditions.sql` agrega modalidad, tipo, valor,
medios habilitados y versión en `services`, además de
`payment_conditions_revisions`. Se migran los servicios existentes como seña fija
con su importe original, incluido 0; se conserva su disponibilidad anterior de
transferencia/efectivo, aunque la transferencia solamente se ofrece si hay datos
bancarios. Una confirmación administrativa revalida la disponibilidad bancaria.

La migración `V7__enable_mercado_pago_per_service.sql` agrega el permiso por
servicio con valor inicial `false`; las migraciones V1–V6 no se modifican. El
snapshot de cada revisión registra este permiso junto con los demás términos.

La migración agrega una revisión inicial sin usuario atribuible. Las posteriores
guardan el identificador del usuario autenticado, fecha/hora, versión y una copia
de los valores. La configuración y la auditoría se guardan en la misma
transacción: si falla una escritura, se revierte todo. Las revisiones forman parte
de la misma base y de sus respaldos; no se crea un almacenamiento separado.

`@Version` en el servicio y la versión enviada desde el formulario impiden
sobrescribir una edición concurrente. Un conflicto devuelve 409 y exige recargar
la configuración. La creación de una reserva bloquea y refresca el servicio
mientras obtiene precio y política para guardar una combinación consistente.

Cada nueva reserva conserva `requestedPaymentAmount`, `paymentChoice` y
`paymentConditionsSnapshot`, además de precio, seña, banco y plazo acordados.
Cambiar las condiciones o deshabilitar un medio no altera reservas previas ni
impide revisar sus comprobantes. Los reintentos idempotentes se resuelven antes de
consultar las condiciones actuales. La firma incluye elección de importe y
versión del resumen en las solicitudes nuevas.

Las reservas históricas conservan su estado e importe de pago anterior. No se
convierten retroactivamente las reservas antiguas con seña 0 en solicitudes sin
anticipo.

## API

Todas las rutas incluyen el prefijo `/api/v1` agregado por `WebConfig`.

| Método | Ruta | Acceso y resultado |
| --- | --- | --- |
| GET | `/admin/services/{id}/payment-conditions` | ADMIN; configuración vigente, importe calculado, disponibilidad bancaria, disponibilidad de Mercado Pago y versión |
| PUT | `/admin/services/{id}/payment-conditions` | ADMIN; valida y guarda atómicamente |
| GET | `/admin/services/{id}/payment-conditions/history` | ADMIN; historial de cambios |
| GET | `/bookings/preview` | Resumen público de un turno; incluye condiciones comerciales y medios disponibles |
| POST | `/bookings` | Cliente autenticado; revalida condiciones y disponibilidad |
| POST | `/staff/bookings/{id}/approve-without-upfront` | Solo ADMIN; aprueba una solicitud sin anticipo dentro de su plazo |

Ejemplo de actualización:

```json
{
  "paymentMode": "DEPOSIT",
  "depositType": "PERCENTAGE",
  "depositValue": "25.00",
  "transferEnabled": true,
  "cashEnabled": false,
  "mercadoPagoEnabled": false,
  "version": 3
}
```

Para pago total usar `paymentMode: "FULL_PAYMENT"`, `depositType: null` y
`depositValue: null`. Para seña 0 usar `DEPOSIT`, `FIXED_AMOUNT` y `"0.00"`.
La respuesta agrega `mercadoPagoEnabled` (permiso del tratamiento) y
`mercadoPagoAvailable` (solo indica si la integración está configurada en el
backend; nunca incluye credenciales).

El POST de reservas agrega `paymentChoice` (`DEPOSIT` o `FULL`) y
`conditionsVersion` obtenido del resumen. `paymentMethod: "NO_UPFRONT"` solamente
es válido si el importe elegido es 0. Ese caso crea `PENDING_ADMIN_APPROVAL`,
ocupa el horario y vence automáticamente igual que las otras retenciones. La
aprobación sin anticipo está separada de `approve-cash` y no registra un pago.

Errores: 400 para DTO inválido, 401 sin sesión, 403 sin permisos, 404 si no existe,
409 para configuración concurrente o resumen desactualizado y 422 para reglas
inconsistentes, servicio inactivo o medio no disponible. Los errores técnicos
devuelven el mensaje genérico existente y se registran en los logs.

## Validación y recorrido manual de Mercado Pago

1. Iniciar sesión como Admin.
2. Ir a `/admin/servicios`.
3. Abrir **Condiciones de pago** de un tratamiento con precio positivo.
4. Activar Mercado Pago y guardar.
5. Recargar y comprobar que continúa activo.
6. Iniciar sesión como Cliente.
7. Seleccionar ese tratamiento, profesional, fecha y horario.
8. Ver Mercado Pago como medio disponible.
9. Seleccionarlo y comprobar que aparece **Continuar a Mercado Pago**.
10. Confirmar que el backend crea la reserva pendiente y devuelve el checkout.
11. Deshabilitarlo desde Admin y comprobar que deja de mostrarse al cliente.

Si la integración no está configurada, el checkbox debe permanecer deshabilitado
y el backend debe rechazar tanto el intento de habilitarlo como una reserva
manipulada. También verificar el precio cero, el pago completo mediante Mercado
Pago aunque el servicio use modalidad de seña, y que transferencia y efectivo
conserven su comportamiento.

Para el resto de condiciones de pago: iniciar PostgreSQL y backend según el
README; comprobar que transferencia requiere datos bancarios, que un importe
positivo requiere transferencia o Mercado Pago, que los conflictos de versión
obligan a recargar, y que se mantienen las reservas sin anticipo, aprobaciones y
retenciones vigentes.

Pruebas automatizadas: `PaymentConditionsTest`,
`AdminPaymentConditionsControllerTest`, `PaymentConditionsIntegrationTest` y
los casos de CU21 en `BookingRequestServiceIntegrationTest`; en frontend,
`PaymentConditionsDialog.test.jsx`, `BookingPage.test.jsx`,
`AdminPanelPages.test.jsx` y `paymentAmounts.test.js`.

Comandos desde cada módulo:

```powershell
# backend, JDK 25 y Docker en ejecución
mvn test

# frontend
npm.cmd test
npm.cmd run lint
npm.cmd run build
```

No guardar credenciales en el código ni enviarlas al frontend. Configurar los
secretos únicamente en el backend mediante las variables de entorno documentadas
en la guía de integración Mercado Pago.

## Evidencia de validación — 13/11/2026

- Backend: suite completa, 222 pruebas aprobadas, sin errores ni fallos. Las
  integraciones utilizan PostgreSQL 16 real mediante Testcontainers y aplican
  V1, V2 y V3 con Flyway; Hibernate valida el esquema resultante.
- Frontend: 174 pruebas aprobadas en 28 archivos.
- ESLint: sin errores; se mantienen dos advertencias anteriores de Fast Refresh
  en `AuthContext.jsx` y `TreatmentCatalog.jsx`.
- Compilación de producción y generación de PWA: correctas.
- `git diff --check`: sin errores.
- La revisión visual con el navegador integrado no pudo ejecutarse por un fallo
  de conexión de la herramienta. Las interacciones se comprobaron con pruebas de
  componentes; el recorrido manual anterior permite completar la inspección visual.
