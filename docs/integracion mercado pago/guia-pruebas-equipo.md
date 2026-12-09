# Mercado Pago: guía de pruebas para el equipo

Esta guía permite probar reservas con Checkout Pro vía Orders en el entorno **Prueba**. El flujo cobra la seña o el total elegido, crea una order, redirige a Mercado Pago y confirma la reserva únicamente después de validar una notificación y consultar la order en la API de Mercado Pago.

No pegar tokens, firmas, usuarios, contraseñas ni códigos de verificación en Git, issues, chats o capturas. Los valores reales van solo en el archivo `.env` local, que está excluido por `.gitignore`.

Para la validación compartida utilizar primero el ambiente Azure descrito en [despliegue-azure-dev.md](despliegue-azure-dev.md). Las secciones de túnel de esta guía quedan como alternativa cuando se necesita probar una rama exclusivamente local.

## 1. Elegir cómo se probará

### Opción A: usar la aplicación de prueba del equipo

El responsable de la aplicación comparte por un canal privado:

- el `MP_ACCESS_TOKEN` de Prueba;
- el acceso a una cuenta Comprador de prueba de Uruguay, o acceso al panel para obtenerla;
- la coordinación para configurar temporalmente la URL del webhook.

La firma `MP_WEBHOOK_SECRET` se obtiene al guardar el webhook de Prueba. No es la Public Key ni el Access Token.

Una aplicación tiene una URL de webhook de Prueba activa por configuración. Si dos integrantes cambian esa URL para apuntar a túneles locales distintos, se interrumpen mutuamente. Con la aplicación compartida debe probar **una persona por vez** y avisar antes de cambiar el webhook. Para pruebas simultáneas, usar una aplicación por integrante.

### Opción B: crear una aplicación propia

1. En Mercado Pago Developers, crear una integración de Uruguay con producto **Checkout Pro** y API integrada **Orders**.
2. Obtener el Access Token de **Prueba**.
3. Crear o identificar dos cuentas de prueba de Uruguay: Vendedor y Comprador. El comprador debe ser distinto del vendedor.
4. Más adelante, registrar el webhook de Prueba con el evento **Order (Mercado Pago)** y copiar su firma secreta.

No es necesario configurar una Public Key para este checkout redirigido.

## 2. Preparar el repositorio para una prueba local opcional

Se necesitan Java, Node.js, Docker Desktop y `cloudflared`. La instalación del túnel está detallada en [mercado-pago-webhook-pruebas.md](mercado-pago-webhook-pruebas.md#obtener-la-url-https-en-windows).

Desde la raíz del repositorio:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose -f docker/docker-compose.yml up -d --wait
```

Si `.env` ya existe, conservarlo y completar solamente estas variables:

```dotenv
MP_ACCESS_TOKEN=<access-token-de-prueba>
MP_WEBHOOK_SECRET=<firma-del-webhook-de-prueba>
MP_APPLICATION_ID=<id-de-la-aplicacion-de-prueba>
MP_SELLER_USER_ID=<id-del-vendedor-de-prueba>
MP_CURRENCY=UYU
MP_API_BASE_URL=https://api.mercadopago.com
MP_RETURN_BASE_URL=https://<host-temporal>.trycloudflare.com
```

El Access Token y la firma deben pertenecer a la **misma aplicación** y al entorno **Prueba**.

## 3. Levantar backend, frontend y túnel

1. Iniciar Spring Boot desde VS Code con **Backend: Spring Boot API (Port 8080)**. Esa configuración carga `.env`. Para confirmar que inició:

   `http://localhost:8080/api/v1/health`

2. En una terminal, iniciar primero el frontend para comprobar el entorno local:

```powershell
Set-Location frontend
npm.cmd install
npm.cmd run dev
```

3. En otra terminal, iniciar el túnel hacia Vite:

```powershell
cloudflared tunnel --url http://127.0.0.1:5173
```

4. Copiar el host que entrega Cloudflare. Detener Vite con `Ctrl+C` y volver a iniciarlo permitiendo ese host:

```powershell
$env:MP_TUNNEL_HOST='<host-temporal>.trycloudflare.com'
npm.cmd run dev -- --host 127.0.0.1
```

5. Actualizar `MP_RETURN_BASE_URL` en `.env` con la URL completa `https://<host-temporal>.trycloudflare.com` y reiniciar Spring Boot.

6. Si el túnel cambia durante una prueba:

   - actualizar `MP_RETURN_BASE_URL`;
   - actualizar `MP_TUNNEL_HOST` y reiniciar Vite;
   - reiniciar Spring Boot;
   - actualizar el webhook en Mercado Pago;
   - crear una reserva nueva, porque la order anterior conserva sus URLs de retorno.

7. Abrir `https://<host-temporal>.trycloudflare.com`. También se puede abrir la ruta del webhook en el navegador: una respuesta `405 Method Not Allowed` es esperable porque el navegador usa GET y el webhook admite POST. Eso confirma que el túnel llega al backend.

El túnel temporal expira al cerrar `cloudflared`. No sirve como URL estable ni para producción.

## 4. Configurar el webhook de Prueba

En la misma aplicación cuyo Access Token está en `.env`:

1. Abrir **Configuración de webhooks** y seleccionar **Prueba**.
2. Registrar:

   `https://<host-temporal>.trycloudflare.com/api/v1/webhooks/mercado-pago/orders`

3. Marcar solamente **Order (Mercado Pago)** y guardar.
4. Copiar la firma secreta a `MP_WEBHOOK_SECRET` del `.env` local.
5. Reiniciar Spring Boot.

## 5. Probar una reserva aprobada

1. Abrir la aplicación por la URL pública del túnel e ingresar como cliente.
2. Elegir tratamiento, profesional, fecha y horario.
3. Seleccionar **Mercado Pago** y solicitar la reserva.
4. Comprobar en el detalle que la reserva queda pendiente y que el importe corresponde a la seña o al total elegido del tratamiento.
5. Pulsar **Pagar con Mercado Pago**. Debe abrirse Checkout Pro en un host HTTPS de Mercado Pago.
6. Abrir el checkout en incógnito e iniciar sesión con la cuenta **Comprador de prueba** de Uruguay. No usar la cuenta Vendedor ni una cuenta personal.
7. Usar una tarjeta de prueba oficial. Para aprobación, Mercado Pago indica usar el nombre de titular `APRO`. No usar tarjetas reales.
8. Si el formulario de Uruguay rechaza una CI ficticia, seleccionar el tipo de documento **Otro** y usar el valor de prueba indicado por Mercado Pago o aceptado por el formulario.
9. Confirmar el pago. Mercado Pago debe mostrarlo acreditado y devolver al sitio.
10. El retorno muestra que el pago se está verificando; no debe confirmar por sí solo el turno.
    La pantalla consulta el backend cada 2,5 segundos durante aproximadamente 25 segundos. Si la sesión venció, debe llevar a **Ingresar** y, después del acceso, volver a esa misma reserva.
11. En **Mis turnos** o en el detalle, verificar finalmente:

   - reserva `CONFIRMED` / turno confirmado;
   - pago `APPROVED` / pago aprobado;
   - mismo servicio, profesional, horario e importe;
   - una sola order asociada.

## 6. Confirmar webhook e idempotencia

En Mercado Pago Developers, abrir **Inicio > Webhooks**, entorno **Prueba**:

- debe existir un evento `order.processed` de tipo `order`;
- la entrega correcta debe figurar como exitosa;
- el ID del recurso debe coincidir con la order del pago.

Si no existe un botón para reenviar, usar **Configuración de webhooks > Prueba > Simular notificación**:

1. Elegir la URL de Prueba y el evento **Order (Mercado Pago)**.
2. En `Data ID`, pegar el ID de la order pagada.
3. Pulsar **Enviar prueba**.
4. La prueba debe indicar éxito.
5. Volver a consultar la reserva: debe seguir habiendo un solo pago y una sola order; no debe confirmarse dos veces.

El body mostrado por el simulador contiene datos ilustrativos. El backend usa el ID firmado para consultar la order real mediante `GET /v1/orders/{id}` y toma de allí el estado, importe y referencia.

## 7. Otros resultados manuales

Repetir el recorrido con los valores que Mercado Pago indique para:

- pago rechazado (`OTHE`): la reserva no debe quedar confirmada;
- pago pendiente (`CONT`): la reserva y el pago deben reflejar el estado pendiente;
- notificación duplicada: no debe crear otro pago ni otra order;
- pago aprobado después del vencimiento: si el horario continúa libre, se confirma; si ya está ocupado, el pago queda `APPROVED_BUT_BLOCKED` y aparece una incidencia administrativa.

Usar una reserva nueva para cada resultado.

## 8. Pruebas automatizadas antes de compartir cambios

Desde la raíz:

```powershell
Set-Location backend
.\mvnw.cmd -q '-Dtest=MercadoPagoWebhookSignatureTest,HttpMercadoPagoOrdersClientTest,BookingRequestServiceIntegrationTest' test
Set-Location ..\frontend
npm.cmd test -- --run BookingPage.test.jsx MercadoPagoReturnPage.test.jsx BookingFollowUp.test.jsx
npm.cmd run lint
```

Para la validación integral ejecutar además `.\mvnw.cmd test` en `backend` y `npm.cmd test -- --run` en `frontend`.

## 9. Reconciliar una Order conocida

Si Mercado Pago acreditó una order pero su webhook no pudo procesarse, un usuario Admin puede invocar:

```text
POST /api/v1/admin/mercado-pago/orders/{orderId}/reconcile
Authorization: Bearer <token-admin>
```

El endpoint vuelve a consultar la Order real y aplica exactamente la misma operación idempotente que el webhook. Un cliente recibe `403`; una falla temporal devuelve `503`; una discrepancia de referencia, importe, moneda, aplicación o vendedor devuelve `422`. No usar este endpoint para forzar una confirmación: si el horario vencido está ocupado, conserva el pago como `APPROVED_BUT_BLOCKED`.

## 10. Diagnóstico rápido

| Resultado | Causa probable | Acción |
| --- | --- | --- |
| `401` en Webhooks | Firma equivocada, backend sin reiniciar o Access Token/firma de aplicaciones distintas | Volver a copiar la firma de Prueba, reiniciar Spring y confirmar que se usa la misma app. |
| `422` en Webhooks | La Order real no coincide con referencia, importe, moneda, aplicación o vendedor registrados | No reintentar a ciegas; revisar configuración y registrar la incidencia. |
| `503` en Webhooks | Falta configuración esperada, la Order local aún no existe o Mercado Pago no respondió temporalmente | Corregir variables o esperar el reintento automático. |
| `404` en el webhook Azure | Se desplegó una revisión que no contiene la integración | Publicar la rama correcta y comprobar el endpoint antes de configurar Mercado Pago. |
| `404`/`502` en una prueba local | Túnel cerrado, URL anterior o backend/frontend detenido | Crear otro túnel y actualizar los tres lugares indicados en el paso 3. |
| Una ruta profunda muestra el error de Azure Storage | Falta publicar `404.html` o configurarlo como documento de error | Volver a publicar `dist` y aplicar la configuración de [despliegue-azure-dev.md](despliegue-azure-dev.md). |
| `405` al abrir el webhook | Se abrió con GET desde el navegador | Es normal; la entrega real usa POST. |
| Mercado Pago indica que una parte es real y otra de prueba | Se usó cuenta personal o comprador incorrecto | Cerrar sesión y entrar con Comprador de prueba de Uruguay. |
| Vuelve al sitio pero sigue pendiente | El retorno no confirma; falta webhook o consulta de order | Revisar Inicio > Webhooks y los logs de Spring. |
| Vite rechaza el host | `MP_TUNNEL_HOST` no coincide con el túnel | Actualizar la variable y reiniciar Vite. |

## Evidencia de validación del equipo

El 9/11/2026 se pagó una order de Prueba por 100 UYU con una cuenta Comprador de prueba. Mercado Pago la acreditó y realizó el retorno. Después de corregir la interpretación del timestamp y la normalización del ID usados en la firma, el simulador oficial envió una notificación firmada con el ID de esa order y la aceptó exitosamente. El backend consultó la order real y dejó una reserva `CONFIRMED`, un pago `APPROVED`, una sola order y ninguna duplicación.

La primera entrega automática del webhook real se había realizado antes de la corrección y respondió `401`. Para dejar evidencia específica del envío automático con el código corregido, completar una compra nueva y comprobar una entrega exitosa en **Inicio > Webhooks**. La simulación firmada ya confirma la configuración, la firma, la consulta de la order y la transición de negocio.

## Referencias oficiales

- [Compra de prueba con tarjetas](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/integration-test/test-purchase-with-card)
- [Notificaciones de Checkout Pro vía Orders](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/notifications)
- [Cuentas de prueba](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/resources/your-integrations/test/accounts)
- [Credenciales de prueba](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/resources/credentials)
