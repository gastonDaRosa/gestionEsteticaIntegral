# Checkout Pro vía Orders: archivos y configuración

Alcance de esta integración: pago de **la seña o el total elegido para una reserva**, con la aplicación Mercado Pago Checkout Pro / Orders. Los medios se habilitan globalmente en Configuración de pagos; la seña se define por servicio. No hay cobro de saldo presencial ni cuponeras, ni uso de Public Key o SDK de tarjeta en React.

## Configuración privada

| Valor | Archivo o lugar | Uso |
| --- | --- | --- |
| `MP_ACCESS_TOKEN` | `.env` local en la raíz; llega al backend por `.vscode/launch.json` (`envFile`) | Access Token del entorno **Prueba** de la aplicación nueva. Solo servidor. |
| `MP_WEBHOOK_SECRET` | `.env` local | Firma secreta que entrega la configuración de webhooks del entorno Prueba. Solo servidor. |
| `MP_APPLICATION_ID` | `.env` local | Identificador de la aplicación esperada en la Order consultada. Evita aceptar orders de otra integración. |
| `MP_SELLER_USER_ID` | `.env` local | Identificador de la cuenta vendedora esperada. Evita cruzar orders de otro vendedor. |
| `MP_CURRENCY` | `.env` local | Moneda acordada y validada, `UYU` en esta integración. |
| `MP_RETURN_BASE_URL` | `.env` local | URL HTTPS pública del **frontend** durante la prueba. Forma las rutas `/reservas/{id}/pago/retorno/{resultado}`. |
| `MP_API_BASE_URL` | `.env` local o valor predeterminado de `application.yml` | Mantener `https://api.mercadopago.com`; solo cambiar para una prueba HTTP controlada. |
| `MP_TUNNEL_HOST` | entorno del proceso Vite | Host temporal, sin protocolo, que Vite permite durante una prueba con Quick Tunnel. No es un secreto. |
| URL de webhook | Panel Mercado Pago > aplicación nueva > Configuración de webhooks > Prueba | `https://<host-publico>/api/v1/webhooks/mercado-pago/orders`, evento **Order (Mercado Pago)**; no es una variable del backend. |

El ambiente compartido usa el frontend `https://esteticafront.z9.web.core.windows.net` y el backend `https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io`. La configuración completa está en [despliegue-azure-dev.md](despliegue-azure-dev.md). `MP_TUNNEL_HOST` se conserva solo para pruebas locales opcionales.

`.env.example` contiene únicamente nombres y valores de ejemplo. `.env` no se versiona. Si se inicia Spring Boot directamente desde PowerShell o la tarea Maven de VS Code, las variables del `.env` **no se cargan automáticamente**; exportarlas antes o usar la configuración de lanzamiento Java con `envFile`. No registrar tokens, secretos ni respuestas HTTP con credenciales en logs o capturas.

## Archivos de implementación

| Archivo o grupo | Qué hace y qué se configura |
| --- | --- |
| `backend/src/main/resources/application.yml`, `.env.example` | Declaran las variables `MP_*`. Los secretos reales se suministran fuera de Git. |
| `backend/src/main/resources/db/migration/V5__mercado_pago_orders.sql` | Crea la vinculación única entre reserva, pago, clave idempotente y order remota. |
| `backend/src/main/resources/db/migration/V4__booking_payment_rejected.sql` | Permite `PAYMENT_REJECTED` en la restricción de estado de reserva. |
| `backend/src/main/resources/db/migration/V6__mercado_pago_order_snapshot.sql` | Agrega la referencia, el importe y la moneda inmutables usados para contrastar la Order remota. |
| `backend/src/main/java/com/gestionesteticaintegral/domain/MercadoPagoOrder.java`, `repository/MercadoPagoOrderRepository.java` | Persisten el intento y su snapshot acordado, y evitan duplicar la order local para una reserva. |
| `backend/src/main/java/com/gestionesteticaintegral/payments/service/MercadoPagoOrdersClient.java`, `HttpMercadoPagoOrdersClient.java` | Contrato y cliente HTTP de `POST /v1/orders` y `GET /v1/orders/{id}`. El importe se toma del precio histórico en la reserva. |
| `backend/src/main/java/com/gestionesteticaintegral/payments/service/MercadoPagoCheckoutService.java`, `MercadoPagoCheckoutController.java` | Crean o reutilizan la order y entregan `checkout_url` al cliente autenticado. |
| `backend/src/main/java/com/gestionesteticaintegral/payments/service/MercadoPagoWebhookSignature.java`, `MercadoPagoWebhookController.java`, `MercadoPagoWebhookService.java` | Validan firma y evento, consultan la order remota y guardan la aprobación y su evidencia antes de continuar la reserva mediante una tarea persistente. El retorno del navegador no confirma el pago. |
| `backend/src/main/java/com/gestionesteticaintegral/payments/controller/MercadoPagoReconciliationController.java` | Permite a Admin reprocesar de forma idempotente una order conocida mediante `POST /api/v1/admin/mercado-pago/orders/{orderId}/reconcile`. |
| `backend/src/main/java/com/gestionesteticaintegral/bookings/service/BookingHoldExpirationService.java`, `bookings/service/AgendaService.java` | Vencen retenciones y revalidan el horario si un pago llega tarde. |
| `backend/src/main/java/com/gestionesteticaintegral/payments/controller/LatePaymentIncidentController.java`, `repository/LatePaymentIncidentRepository.java`, `repository/NotificationRepository.java` | Registran el pago aprobado sin horario y lo muestran al administrador; también dejan una notificación en la base. **El envío por WhatsApp aún requiere un despachador n8n y no forma parte de esta integración.** |
| `backend/src/main/java/com/gestionesteticaintegral/bookings/service/BookingQueryService.java`, `domain/Booking.java`, `domain/BookingStatus.java`, `repository/BookingRepository.java`, `repository/PaymentRepository.java` | Exponen estado de pago y reserva, vencimiento y motivos en detalle e historial. |
| `frontend/src/features/booking/pages/BookingPage.jsx`, `api/bookingsApi.js`, `api/mercadoPagoRedirect.js` | Inician la solicitud, piden la order y redirigen solo a un host HTTPS de Mercado Pago. |
| `frontend/src/pages/MercadoPagoReturnPage.jsx`, `BookingDetailsPage.jsx`, `components/bookingStatusInfo.js` | Muestran el estado real leído desde el backend. El retorno consulta cada 2,5 segundos, hasta unos 25 segundos, y nunca confía en el estado de la URL. |
| `frontend/src/auth/bookingReturnPath.js`, `frontend/src/App.jsx`, formularios de ingreso | Protegen las rutas de retorno, conservan únicamente destinos internos permitidos y regresan al cliente a la misma reserva después de autenticarse. |
| `frontend/.env.azure-dev`, `frontend/public/404.html`, `frontend/src/spaFallback.js` | Construyen contra la API de Azure y recuperan rutas profundas cuando Azure Storage devuelve el documento de error del sitio estático. |
| `frontend/src/pages/AdminBookingsPage.jsx`, `components/StaffPendingBookings.jsx` | Muestran pagos tardíos por resolver y el estado de pagos rechazados. |

También se ajustaron `BookingRequestService.java`, `GlobalExceptionHandler.java` y `frontend/src/App.jsx` para admitir el medio, manejar errores y registrar la ruta de retorno. Los tests de `backend/src/test` y `frontend/src` cubren creación, firma, notificación, vencimiento, estados y retorno. La guía del ambiente compartido está en [despliegue-azure-dev.md](despliegue-azure-dev.md), la guía reproducible en [guia-pruebas-equipo.md](guia-pruebas-equipo.md) y el detalle local en [mercado-pago-webhook-pruebas.md](mercado-pago-webhook-pruebas.md).

Los datos del comprador y del ítem que se envían, la cancelación de órdenes impagas (migraciones V19 y V20) y el estado frente al panel de calidad están en [calidad-integracion.md](calidad-integracion.md).

La recuperación duradera, los avisos y la revisión de discrepancias se describen en
[CU45](../funcionalidades/cu45-confirmacion-pago-en-linea.md). La migración V10
agrega las colas y la evidencia; las migraciones anteriores permanecen intactas.
