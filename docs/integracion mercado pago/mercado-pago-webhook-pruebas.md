# Mercado Pago: preparación del webhook de pruebas

Esta guía técnica conserva el procedimiento para probar localmente la primera integración de reservas: Checkout Pro vía Orders API, React y Spring Boot, cobrando la seña o el total acordado (ver [CU21](../funcionalidades/cu21-condiciones-pago.md)). Las compras de cuponeras quedan fuera de alcance. El flujo fue validado con una compra de Prueba acreditada y una simulación oficial firmada. El ambiente compartido ya no depende de un túnel: se configura según [despliegue-azure-dev.md](despliegue-azure-dev.md). Para una ejecución exclusivamente local todavía se necesitan credenciales privadas, una URL HTTPS pública temporal y la configuración del webhook.

## Antes de entrar al panel

1. En la aplicación correspondiente al ambiente confirmar **Checkout Pro** y «API integrada: Orders».
2. Guardar el **Access Token de Prueba de esa aplicación** en `MP_ACCESS_TOKEN` del `.env` local. No usar el token de la aplicación anterior. No copiar tokens a `.env.example`, Git, issues, capturas ni documentación.
3. Iniciar el backend con la configuración **Backend: Spring Boot API** o **Full Stack** de `.vscode/launch.json`: esas configuraciones sí cargan `.env` mediante `envFile`. El comando Maven de `.vscode/tasks.json` no carga `.env` automáticamente; si se usa una terminal, exportar antes las variables en la sesión privada.
4. Obtener una URL HTTPS pública de prueba. La opción más simple es dirigir **un túnel temporal al frontend local en el puerto 5173**: Vite ya reenvía `/api` al backend en `localhost:8080`. Comprobar desde esa URL pública que se abre React y que `/api/v1/webhooks/mercado-pago/orders` llega a Spring Boot. Como alternativa, usar URL pública para el frontend y otra para el backend.
5. Configurar `MP_RETURN_BASE_URL=https://<host-publico-del-frontend>` y reiniciar Spring Boot antes de crear la order. Las URLs de retorno se construyen desde esa variable y se envían en `config.online`; deben llevar al frontend que usa el comprador, no al backend. El webhook se configura aparte en el panel y debe llevar al backend. No usar `localhost` en los retornos de la compra de prueba externa.

### Obtener la URL HTTPS en Windows

1. Instalar `cloudflared` desde las [descargas oficiales de Cloudflare](https://developers.cloudflare.com/tunnel/downloads/) para Windows. No hace falta una cuenta ni un dominio para un túnel temporal.
2. Con PostgreSQL y Spring Boot en ejecución, abrir **otra terminal** y ejecutar `cloudflared tunnel --url http://127.0.0.1:5173`. Si se descargó el ejecutable sin instalarlo en `PATH`, usar su ruta completa, por ejemplo `& 'C:\ruta\cloudflared.exe' tunnel --url http://127.0.0.1:5173` en PowerShell.
3. Copiar la URL `https://<subdominio>.trycloudflare.com` que imprime Cloudflare. En la terminal de PowerShell que inicia Vite, ejecutar `$env:MP_TUNNEL_HOST='<subdominio>.trycloudflare.com'` y después `npm.cmd run dev -- --host 127.0.0.1`. Esta variable permite **solo ese host** en el servidor de desarrollo. Si Vite ya estaba abierto, reiniciarlo con la variable. Abrir la URL pública en el navegador y comprobar que carga la aplicación. Con la misma URL, probar una ruta `/api/v1/...` que ya funcione localmente; Vite debe reenviarla a Spring Boot.
4. Poner **esa URL sin barra final** en `MP_RETURN_BASE_URL` del `.env`, reiniciar Spring Boot y registrar en Mercado Pago el webhook `https://<subdominio>.trycloudflare.com/api/v1/webhooks/mercado-pago/orders`.
5. Mantener abiertas las tres aplicaciones y el proceso `cloudflared` durante la compra de prueba. Al cerrar `cloudflared`, la URL deja de funcionar. Si se inicia otro túnel, actualizar `MP_TUNNEL_HOST`, `MP_RETURN_BASE_URL` y la URL del webhook en el panel, reiniciar Vite y Spring Boot, y crear una orden nueva.

El túnel es público para quien conozca la URL, por lo que se usa solo durante la prueba. No activar `--allowed-mail`: Mercado Pago no puede completar un inicio de sesión interactivo al entregar el webhook. [Cloudflare documenta el comando y su carácter temporal](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/).

## Configurar en Mercado Pago Developers

1. Entrar a **Integraciones** y seleccionar la aplicación nueva.
2. Abrir **Configuración de webhooks**.
3. Seleccionar el entorno **Prueba**.
4. Registrar exactamente `https://<host-publico-con-ruta-al-backend>/api/v1/webhooks/mercado-pago/orders`. Si se usa el túnel único al puerto 5173, `<host-publico-con-ruta-al-backend>` es el mismo host de `MP_RETURN_BASE_URL` y Vite reenvía `/api`. Si hay dos URLs, usar la del backend.
5. Seleccionar el evento **Order (Mercado Pago)** y guardar.
6. Copiar la **firma secreta** generada al `.env` local como `MP_WEBHOOK_SECRET`. Reemplazar cualquier valor anterior; nunca incluirla en el frontend o en archivos versionados.
7. Reiniciar el backend después de cargar el secreto; el proceso solo lee la variable al arrancar.
8. En **Configuración de webhooks > Prueba**, pulsar **Simular notificación**. Seleccionar la URL guardada, el evento **Order (Mercado Pago)** e ingresar en **Data ID** el ID de una order de Prueba creada por esta aplicación. Pulsar **Enviar prueba** y consultar la respuesta HTTP. También se puede ver el envío en **Inicio > Webhooks > Prueba**. La respuesta esperada es `200`; `401` indica que debe revisarse la firma, `400` el evento y `503` la configuración o la vinculación. Una simulación `200` de una order todavía no pagada solo confirma la entrega: la reserva debe permanecer pendiente. La compra con tarjeta de prueba se verifica por separado.

## Recorrido de prueba de extremo a extremo

1. Levantar PostgreSQL, backend y frontend. Confirmar que Flyway aplicó `V3__mercado_pago_orders.sql`, `V4__booking_payment_rejected.sql` y `V5__mercado_pago_order_snapshot.sql`.
   Si la base local existente contiene tablas anteriores a Flyway pero no tiene `flyway_schema_history`, el backend no arrancará. Para esta prueba, crear **otra base vacía** en el mismo PostgreSQL y apuntar `POSTGRES_DB` a ella al iniciar Spring Boot; no aplicar `baseline` ni borrar la base habitual sin revisar su esquema y sus datos. En la verificación del 8/11/2026 se usó una base aislada y Flyway aplicó las tres migraciones correctamente.
2. Ingresar como cliente, elegir un servicio, profesional y horario libre, y seleccionar **Mercado Pago**. Debe crearse una sola reserva `PENDING_PAYMENT` y un pago `PENDING` por el importe elegido (seña o total).
3. Pulsar **Pagar con Mercado Pago**. La aplicación obtiene una order mediante `POST /v1/orders` y redirige a su `checkout_url`. Repetir el inicio de pago sobre la misma reserva debe reutilizar el ID de order.
4. Completar un pago de prueba con las [tarjetas de prueba oficiales](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/integration-test/test-purchase-with-card), en una ventana de incógnito y sin una sesión real de comprador. Si el checkout informa que una parte es de prueba y la otra real, iniciar sesión con la cuenta **Comprador de prueba** de Uruguay, distinta de la cuenta Vendedor de prueba. En el formulario de esta prueba, la opción de documento «Otro» aceptó `123456789`; el campo CI rechazó `12345678`. Verificar los casos aprobado (`APRO`), rechazado (`OTHE`) y pendiente (`CONT`) según la guía.
5. Al volver al sitio, revisar que el retorno por sí solo **no confirma** la reserva. Comprobar en el panel de webhooks que llegó el evento `order`, y en «Mis turnos» y el detalle que el estado cambió únicamente después de que el backend consultó la order mediante `GET /v1/orders/{id}`.
6. Si el panel permite reenviar la notificación, hacerlo y verificar que no se duplica el pago ni cambia dos veces el estado. Si no muestra esa opción, usar **Configuración de webhooks > Prueba > Simular notificación**, evento **Order (Mercado Pago)**, con el ID de la order pagada como `Data ID`. La simulación tiene un body de ejemplo: el backend debe validar la firma y consultar la order real por ID antes de aplicar cambios. Para un pago aprobado después de vencer el plazo, verificar los dos resultados: confirmar si el horario sigue libre; si está ocupado, mantener la reserva vencida, marcar el pago `APPROVED_BUT_BLOCKED` y mostrar una incidencia a Admin.

Las pruebas automatizadas locales usan un servidor HTTP sintético y no sustituyen la compra de Prueba ni la entrega real del webhook. El 8/11/2026 se creó una order real de Prueba por 100 UYU para una reserva en una base PostgreSQL aislada; dos solicitudes de checkout reutilizaron la misma order. Se comprobó que un túnel HTTPS temporal entrega una notificación sintética correctamente firmada (`200`) y que una order todavía no pagada mantiene la reserva y el pago pendientes.

El 9/11/2026 se completó una compra de Prueba por 100 UYU. Mercado Pago acreditó la order y devolvió al navegador a la página de resultado. El primer webhook `order.processed` llegó a la URL pública, pero recibió `401`: el validador interpretaba un timestamp de segundos como milisegundos. Un reintento posterior mostró que el HMAC coincidía al usar el ID de la order en minúsculas, aunque `data.id` llegó en mayúsculas. Se ajustó el validador para aceptar los formatos de timestamp observados y las dos variantes de ID **solo cuando el HMAC es correcto**. Una simulación firmada desde el panel, con el ID de la order pagada, fue aceptada exitosamente: el backend consultó `GET /v1/orders/{id}` y dejó una reserva `CONFIRMED`, un pago `APPROVED` y una sola order vinculada. La primera entrega automática ocurrió antes del arreglo; para registrar evidencia de una entrega automática exitosa con la corrección se debe completar otra compra de Prueba. La URL temporal deja de funcionar al cerrar el túnel.

## Qué verificaremos en la aplicación

- El backend valida `x-signature` y `x-request-id` con la firma secreta y consulta la orden en Mercado Pago antes de actualizar el pago y la reserva.
- La Order consultada debe coincidir con la referencia, importe, moneda, `application_id` y `user_id` esperados. Si faltan los identificadores esperados, el backend devuelve `503` para permitir reintento.
- Una notificación repetida no crea un segundo pago ni confirma dos veces la reserva.
- El navegador puede volver a las páginas de éxito, pendiente o error, pero ese retorno no confirma por sí solo la reserva.
- Si el pago se aprueba después del vencimiento de la retención, se confirma la reserva solo si el horario sigue libre; de otro modo se registra la incidencia y se avisa a administración.
- El webhook responde con un código de recepción adecuado y se comprueba su resultado en el panel de Mercado Pago.

## Datos que deberá tener a mano quien configure el panel

| Dato | Dónde se obtiene o configura |
| --- | --- |
| Aplicación Checkout Pro + Orders | Detalles de la aplicación nueva |
| Access Token de Prueba | Credenciales > Prueba; solo en el backend local |
| URL pública HTTPS | Se prepara al implementar el endpoint o el túnel |
| Evento Order (Mercado Pago) | Configuración de webhooks > Prueba |
| Firma secreta del webhook | Se genera al guardar el webhook; `MP_WEBHOOK_SECRET` local |
| ID de aplicación esperado | Detalles o respuesta de la aplicación de Prueba; `MP_APPLICATION_ID` local |
| ID del vendedor esperado | Cuenta Vendedor de Prueba; `MP_SELLER_USER_ID` local |
| URLs de retorno | Se envían al crear cada order en `config.online` |

La Public Key de la captura no se necesita para el flujo inicial de Checkout Pro redirigido. No hace falta proporcionar credenciales de producción para estas pruebas.

**Seguridad:** la captura compartida muestra la contraseña y el código de una cuenta de prueba. No usar esos datos en documentación o repositorio; regenerar la contraseña de esa cuenta si se va a utilizar. El Access Token de la aplicación anterior también quedó visible en una captura: usar únicamente el token nuevo y mantenerlo oculto.

## Conciliación administrativa

Con un token Admin puede reprocesarse una order ya registrada mediante `POST /api/v1/admin/mercado-pago/orders/{orderId}/reconcile`. El endpoint no acepta clientes ni colaboradores y reutiliza el servicio transaccional e idempotente del webhook. Es útil cuando una entrega falló definitivamente, pero no sustituye el monitoreo del webhook ni permite omitir las validaciones remotas.

## Referencias oficiales

- [Crear order y obtener checkout_url](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/create-order)
- [Configurar URLs de retorno para Orders](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/web-integration/configure-back-urls)
- [Configurar notificaciones de Checkout Pro vía Orders](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/notifications)
- [Credenciales de prueba](https://www.mercadopago.com.uy/developers/es/docs/checkout-pro-orders/resources/credentials)
