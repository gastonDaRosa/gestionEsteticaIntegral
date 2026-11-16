# Checkout Pro vía Orders: paso a producción

Esta guía indica los cambios necesarios **cuando se decida habilitar cobros reales**. La rama actual permanece en Prueba y no debe procesar pagos reales. Contempla reservas por la seña o el total elegido; el saldo presencial queda fuera del flujo de reserva.

## 1. Preparar infraestructura y dominio

1. Publicar el frontend y el backend bajo HTTPS estable. La ruta pública del backend `POST /api/v1/webhooks/mercado-pago/orders` debe ser accesible desde Mercado Pago sin login del cliente; Spring valida la firma. La API autenticada debe permanecer protegida.
2. Hacer que el frontend llame al backend de producción por `/api/v1` mediante un reverse proxy del mismo origen, o definir `VITE_API_BASE_URL` en el build del frontend. Si son orígenes distintos, definir `CORS_ALLOWED_ORIGINS` con el origen HTTPS exacto del frontend. En desarrollo, `frontend/vite.config.js` reenvía `/api` a `localhost:8080`; esa configuración no es el proxy de producción.
3. Configurar PostgreSQL de producción y aplicar las migraciones Flyway en orden, en particular `V3__mercado_pago_orders.sql`, `V4__booking_payment_rejected.sql` y `V5__mercado_pago_order_snapshot.sql`, antes de aceptar una order. Hacer copia de seguridad y verificar que `spring.jpa.hibernate.ddl-auto=validate` inicia sin cambios manuales de esquema.

## 2. Cambiar los valores privados en el despliegue del backend

| Valor | Prueba | Producción: valor y lugar |
| --- | --- | --- |
| `MP_ACCESS_TOKEN` | Token de **Prueba** de la aplicación Checkout Pro / Orders | Access Token de **Producción** de la misma aplicación, obtenido en Mercado Pago Developers > Credenciales > Producción. Guardarlo en el gestor de secretos o variables privadas del servidor; nunca en React ni en Git. |
| `MP_WEBHOOK_SECRET` | Firma de webhook de Prueba | Firma secreta del webhook configurado en **Producción**, guardada como variable privada del backend. |
| `MP_APPLICATION_ID` | Aplicación de Prueba | ID de la aplicación productiva que debe aparecer en la Order consultada. |
| `MP_SELLER_USER_ID` | Vendedor de Prueba | ID de la cuenta productiva que recibe el cobro. |
| `MP_CURRENCY` | `UYU` | Moneda contractual del despliegue. Mantener `UYU` salvo una decisión explícita de negocio y migración de datos. |
| `MP_RETURN_BASE_URL` | `https://esteticafront.z9.web.core.windows.net` en Azure dev | Origen HTTPS estable del frontend de producción, sin barra final, por ejemplo `https://estetica.example`. El backend generará `success_url`, `failure_url` y `pending_url` debajo de ese origen. |
| `MP_API_BASE_URL` | `https://api.mercadopago.com` | **Mismo valor**; el Access Token determina el entorno. No cambiar a una URL ficticia de sandbox. |
| `CORS_ALLOWED_ORIGINS` | Origen de desarrollo | Origen HTTPS real del frontend, si se usa un origen separado para la API. |

La Public Key no participa en esta primera integración redirigida. La aplicación y la cuenta vendedora sí se configuran en backend para validar que la Order consultada pertenece al ambiente esperado. Actualizar asimismo las credenciales y secretos generales del despliegue (`POSTGRES_*`, `JWT_SECRET`, Google/SMTP si corresponde) según el entorno de producción; no reutilizar los valores de ejemplo de `.env.example`.

## 3. Configurar el panel de Mercado Pago

1. En la aplicación Checkout Pro / Orders, activar las credenciales de **Producción** en Mercado Pago Developers > Credenciales > Producción.
2. En **Configuración de webhooks > Producción**, registrar la URL HTTPS estable del backend: `https://<host-api>/api/v1/webhooks/mercado-pago/orders`. Si el mismo host sirve frontend y API, usar ese host con la misma ruta.
3. Seleccionar **Order (Mercado Pago)**. Guardar, obtener la firma secreta de producción y cargarla como `MP_WEBHOOK_SECRET` en el backend. Reiniciar el proceso y verificar que la ruta responde a notificaciones firmadas; no copiar la firma a documentación.
4. Comprobar que los retornos construidos con `MP_RETURN_BASE_URL` abren una ruta del frontend, pero que una reserva cambia a confirmada únicamente tras la notificación y el `GET /v1/orders/{id}` autenticado.

## 4. Validar antes de habilitar cobros reales

- Completar primero el [recorrido de Prueba](mercado-pago-webhook-pruebas.md) con orden aprobada, pendiente y rechazada; duplicados, vencimiento y pago tardío.
- Validar primero el despliegue compartido siguiendo [despliegue-azure-dev.md](despliegue-azure-dev.md); Quick Tunnel no representa la topología productiva.
- Ejecutar suites backend/frontend y comprobar las migraciones sobre PostgreSQL de preparación. Hacer un despliegue de preparación con la misma topología de proxy y webhook que producción.
- En producción, realizar una compra controlada de importe pequeño siguiendo la política acordada con la clienta; verificar order, pago, reserva, webhook y panel de Mercado Pago antes de abrir el medio al público. Revisar también las reglas de cancelación y reembolso.
- Supervisar notificaciones fallidas. Admin dispone de `POST /api/v1/admin/mercado-pago/orders/{orderId}/reconcile` para reprocesar una order conocida con las mismas validaciones del webhook. **La conciliación periódica automática aún no está implementada.** La incidencia por pago tardío aparece en el panel Admin, pero el envío de WhatsApp desde la notificación en base requiere el despachador n8n pendiente.

## 5. Incidencias y reversión operativa

Si la integración falla después de habilitar cobros reales, detener nuevas solicitudes de Mercado Pago en la interfaz o configuración operativa, conservar los registros de orders/pagos y revisar sus estados directamente en el panel de Mercado Pago. No borrar una order local ni revertir a ciegas las migraciones: podrían existir cobros reales pendientes de conciliación. Resolver cada pago aprobado antes de liberar definitivamente el horario o efectuar un reembolso.

Referencias oficiales: [paso a producción de Checkout Pro vía Orders](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/go-to-production), [webhooks](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/notifications) y [estado de la order](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/payment-management/status/order-status).
