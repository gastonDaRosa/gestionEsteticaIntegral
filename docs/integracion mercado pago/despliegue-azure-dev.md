# Mercado Pago en Azure dev

Esta guía prepara el ambiente compartido de desarrollo para Checkout Pro vía Orders. Cloudflare Quick Tunnel queda reservado para pruebas locales aisladas.

## Direcciones del ambiente

| Componente | URL |
| --- | --- |
| Frontend | `https://esteticafront.z9.web.core.windows.net` |
| Backend | `https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io` |
| API | `https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io/api/v1` |
| Webhook de Prueba | `https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io/api/v1/webhooks/mercado-pago/orders` |

## 1. Construir y publicar el frontend

El modo `azure-dev` toma la URL pública de la API desde `frontend/.env.azure-dev`. La URL no es secreta.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run build:azure-dev
```

Publicar **todo** el contenido de `frontend/dist` en el contenedor `$web`, incluido `404.html`. Configurar el sitio estático con:

- documento de índice: `index.html`;
- documento de error: `404.html`.

Con Azure CLI, después de autenticar la cuenta correcta, el equivalente es:

```powershell
az storage blob service-properties update `
  --account-name esteticafront `
  --static-website `
  --index-document index.html `
  --404-document 404.html `
  --auth-mode login
```

`404.html` conserva la ruta solicitada, vuelve a la entrada del sitio y `src/spaFallback.js` restaura la ruta antes de iniciar React. Esto permite abrir directamente los retornos de Mercado Pago sin cambiar a `HashRouter`. Si el equipo migra a Azure Static Web Apps o Front Door, reemplazar este fallback por una reescritura del servidor a `index.html` con estado `200`.

### Alcance del fallback en Azure Storage

Azure Storage Static Website permite [configurar un documento de error](https://learn.microsoft.com/azure/storage/blobs/storage-blob-static-website-how-to), pero no una regla de reescritura SPA. Por eso la primera respuesta de una ruta profunda inexistente continúa siendo `404`; el navegador ejecuta `404.html`, vuelve a `/` con la ruta original codificada y obtiene entonces `index.html` con `200`. Es una solución compatible con el ambiente dev y con el retorno del navegador desde Mercado Pago, pero no equivale a servir directamente la ruta profunda con `200`.

Si el equipo requiere `200` desde la primera respuesta —por SEO, monitoreo HTTP estricto o una política de infraestructura— la opción recomendada es migrar el frontend a **Azure Static Web Apps** y configurar [`navigationFallback` hacia `/index.html`](https://learn.microsoft.com/azure/static-web-apps/configuration#fallback-routes). **Azure Front Door** también puede resolverlo con una regla de reescritura, pero agrega una capa de infraestructura. Mantener Azure Storage con `404.html` es la decisión de menor cambio para dev; migrar de hosting debe acordarse como una tarea separada y no requiere cambiar `BrowserRouter` por `HashRouter`.

Verificar después de publicar:

```text
https://esteticafront.z9.web.core.windows.net/ingresar
https://esteticafront.z9.web.core.windows.net/reservas/223e4567-e89b-42d3-a456-426614174000/pago/retorno/aprobado
```

La segunda dirección puede terminar mostrando “reserva no encontrada”, pero debe cargar React y no la página XML/404 de Azure.

## 2. Configurar Azure Container Apps

Guardar como **secretos** del Container App y referenciarlos desde las variables homónimas:

- `MP_ACCESS_TOKEN`;
- `MP_WEBHOOK_SECRET`.

El Access Token de prueba que apareció anteriormente en una captura debe rotarse antes de usar Azure. Nunca copiar secretos a Git, variables `VITE_*`, documentación o logs.

Configurar estas variables no secretas en la revisión del backend:

```dotenv
MP_API_BASE_URL=https://api.mercadopago.com
MP_RETURN_BASE_URL=https://esteticafront.z9.web.core.windows.net
MP_APPLICATION_ID=4884953829031547
MP_SELLER_USER_ID=3823648265
MP_CURRENCY=UYU
CORS_ALLOWED_ORIGINS=https://esteticafront.z9.web.core.windows.net
```

Estos identificadores corresponden al ambiente **Prueba** observado en la Order validada. No son secretos, pero deben reemplazarse por los identificadores productivos al publicar el sistema.

Mantener las variables actuales de PostgreSQL, JWT, Google, SMTP y almacenamiento. La revisión debe conservar `V2__intentos_de_login.sql` y aplicar las migraciones de Mercado Pago `V3`, `V4` y `V5`; `spring.jpa.hibernate.ddl-auto=validate` no crea el esquema.

### Rotar credenciales y firmas sin exponerlas

1. En Mercado Pago Developers, ambiente **Prueba**, regenerar el Access Token de la aplicación Checkout Pro / Orders. El token visible anteriormente no debe volver a utilizarse.
2. En Azure Container Apps, crear una nueva versión del secreto usado por `MP_ACCESS_TOKEN` y comprobar que la variable de entorno continúe referenciándolo como secreto. No copiar el valor a una variable pública.
3. Guardar la URL y el evento del webhook de Prueba en Mercado Pago. Si el panel entrega una firma nueva, actualizar de la misma forma el secreto referenciado por `MP_WEBHOOK_SECRET`.
4. Crear una nueva revisión del Container App o reiniciarla para que Spring lea ambos valores. Mantener temporalmente la revisión anterior disponible únicamente hasta comprobar el arranque de la nueva.
5. Verificar `/api/v1/health`, crear una Order controlada y comprobar una entrega `2xx` en **Inicio > Webhooks > Prueba**. Solo entonces retirar la revisión o los secretos anteriores.

La rotación no requiere cambiar código, `VITE_*`, base de datos ni archivos versionados. Si la nueva revisión no inicia, volver a la revisión anterior y revisar únicamente referencias y nombres de secretos; nunca registrar sus valores en logs.

Verificaciones públicas mínimas:

```text
GET  https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io/api/v1/health
POST https://estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io/api/v1/webhooks/mercado-pago/orders
```

Health debe responder `200`. Un POST sin firma al webhook debe responder `401` cuando la firma está configurada; `404` significa que se publicó una versión sin la integración y `503` que falta configuración o hay una dependencia temporalmente indisponible.

## 3. Configurar Mercado Pago Prueba

En la misma aplicación Checkout Pro / Orders de las credenciales cargadas en Azure:

1. Abrir **Configuración de webhooks > Prueba**.
2. Reemplazar cualquier URL temporal `trycloudflare.com` por la URL de webhook de Azure indicada en la tabla inicial.
3. Seleccionar únicamente **Order (Mercado Pago)**.
4. Guardar y cargar la nueva firma como secreto `MP_WEBHOOK_SECRET` del Container App.
5. Crear una nueva revisión para que Spring lea el secreto actualizado.

No seleccionar **Pagos (legacy)** ni configurar en este panel las rutas de retorno del navegador. Después de desplegar el backend, una simulación o entrega real debe aparecer en **Inicio > Webhooks > Prueba** con respuesta `200` o `201`. Un `404` indica que Azure todavía ejecuta una imagen sin esta integración; un `401`, que la firma configurada en Mercado Pago y `MP_WEBHOOK_SECRET` no coinciden.

Las URLs de retorno no se escriben en el panel. El backend las envía al crear la Order usando `MP_RETURN_BASE_URL`:

```text
https://esteticafront.z9.web.core.windows.net/reservas/{bookingId}/pago/retorno/aprobado
https://esteticafront.z9.web.core.windows.net/reservas/{bookingId}/pago/retorno/pendiente
https://esteticafront.z9.web.core.windows.net/reservas/{bookingId}/pago/retorno/rechazado
```

## 4. Validar el despliegue

1. Abrir el frontend de Azure e ingresar como cliente.
2. Crear una reserva nueva con Mercado Pago y comprobar que cobra el precio completo.
3. Pagar con una cuenta Comprador de prueba de Uruguay distinta del Vendedor.
4. Confirmar que Mercado Pago vuelve al frontend y aparece “Estamos verificando tu pago”.
5. En **Inicio > Webhooks > Prueba**, comprobar una entrega `order.processed` exitosa.
6. Confirmar `Payment = APPROVED`, `Booking = CONFIRMED` y la reserva en “Mis turnos”.
7. Simular nuevamente la notificación con el mismo Order ID y comprobar que no se duplica ningún efecto.
8. Probar además pendiente, rechazado y el regreso sin sesión válida.

Si una notificación válida no se aplicó, Admin puede ejecutar `POST /api/v1/admin/mercado-pago/orders/{orderId}/reconcile`. La operación consulta la Order real y conserva las mismas validaciones e idempotencia del webhook.

## 5. Qué cambia para producción

No cambia el código. Se reemplazan por configuración las credenciales, la firma, los identificadores de aplicación/vendedor, los dominios, el origen CORS y `VITE_API_BASE_URL`. Antes de habilitar cobros reales seguir [paso-a-produccion.md](paso-a-produccion.md).

## 6. Limitaciones conocidas

- Esta primera integración cobra el precio completo de una reserva; no procesa compras de cuponeras ni pagos parciales.
- La conciliación administrativa es manual. Todavía no existe una tarea periódica que consulte orders sin notificación.
- Las notificaciones por pago tardío se guardan en la base, pero su despacho por WhatsApp depende de la automatización n8n pendiente.
- No se implementaron reembolsos automáticos desde Mercado Pago.
- Quick Tunnel se conserva solo para pruebas locales aisladas y nunca sustituye las URLs estables de Azure.
