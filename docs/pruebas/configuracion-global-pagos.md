# Validación de configuración global de pagos

## Recorrido manual

1. Iniciar PostgreSQL, backend y frontend según el README. Flyway aplica V8 sin
   borrar datos. Entrar como ADMIN y abrir `/admin/pagos`.
2. Verificar los medios heredados, la cuenta existente y plazos iniciales 12/24.
3. Agregar dos cuentas en UYU, habilitar transferencia y pago al asistir, cambiar
   plazos a 6/30 y guardar. Recargar y comprobar persistencia.
4. Intentar 0, negativos y decimales: no deben guardarse. Transferencia sin cuenta
   y Mercado Pago sin integración disponible también deben rechazarse.
5. Abrir la configuración en dos sesiones. Guardar en una y luego en la otra:
   la segunda recibe conflicto, debe recargar y no sobrescribe datos.
6. Verificar con un cliente y un colaborador que no pueden consultar ni modificar
   `/api/v1/admin/payment-settings`.
7. En Servicios, configurar un precio de $1000 y una seña de $200. El diálogo solo
   configura modalidad y seña; los medios se administran globalmente.
8. Como cliente, elegir seña: el importe anticipado es $200 y el saldo presencial
   $800. Elegir total: el importe anticipado es $1000. Repetir con transferencia y,
   si está disponible en Prueba, Mercado Pago. Verificar el importe del checkout.
9. Con transferencia, elegir la segunda cuenta. Crear la reserva y luego editar
   o quitar esa cuenta desde ADMIN: el detalle de la reserva conserva sus datos.
10. Aprobar el pago de la seña: debe poder confirmarse la reserva sin cobrar ni
    exigir el saldo dentro del flujo web.
11. Configurar seña fija $0. Elegir **Pagar al asistir — requiere aprobación de
    Leniza**: importe $0, estado `PENDING_ADMIN_APPROVAL`, plazo global de aprobación.
    Aprobar desde Pendientes; se confirma sin crear un registro de pago.
12. Con el mismo servicio, elegir pagar total por transferencia o Mercado Pago:
    estado `PENDING_PAYMENT`; confirmar por aprobación del pago sin paso manual
    adicional de solicitud sin anticipo.
13. Deshabilitar pago al asistir: deja de ofrecerse en nuevas reservas. No debe
    permitir eludir una seña positiva. Los servicios gratuitos siguen sujetos a
    aprobación sin cobro.
14. Verificar el vencimiento cercano al inicio del turno: nunca lo supera. Cambiar
    los plazos y repetir una solicitud con su misma clave: conserva la operación y
    vencimiento originales. Una solicitud nueva usa los nuevos plazos.

## Pruebas automatizadas

- `PaymentSettingsControllerTest`: permisos y horas inválidas, incluido decimal.
- `BookingPaymentPolicyTest`: seña/total, aprobación sin anticipo, plazos, cuenta
  elegida, cambios globales y reintentos con condiciones históricas.
- `BookingRequestServiceIntegrationTest`: persistencia, checkout por seña y demás
  flujos de reserva, con PostgreSQL real mediante Testcontainers.
- Pruebas del frontend: configuración global, edición de seña y elección del
  cliente con Mercado Pago, reintentos y conservación de la selección.

El recorrido manual y un cobro en ambiente de Prueba deben registrarse como
ejecutados solo después de realizarlos; las pruebas con mocks no los reemplazan.

## Verificación ejecutada — 15/11/2026

- Backend: `mvn test` con JDK 25, 271 pruebas aprobadas. Incluye PostgreSQL de
  Testcontainers, aplicación de V8, configuración de múltiples cuentas y aprobación
  de una seña de Mercado Pago mediante respuesta simulada del proveedor.
- Frontend: `npm.cmd test`, 199 pruebas aprobadas.
- `npm.cmd run build`: build de producción y generación PWA correctos.
- `npm.cmd run lint`: sin errores; dos advertencias preexistentes de Fast Refresh
  en `AuthContext.jsx` y `TreatmentCatalog.jsx`.
- `git diff --check`: sin errores de espacios.

No se ejecutó una compra contra el entorno externo de Mercado Pago ni el recorrido
manual en navegador. La verificación de Mercado Pago usa respuestas simuladas.
