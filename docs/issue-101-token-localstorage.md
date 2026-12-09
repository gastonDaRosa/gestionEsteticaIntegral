# Issue #101 — CU03: Riesgo de guardar el token en `localStorage`

## Situación

Al ingresar, el frontend guarda tres valores en `localStorage` (`frontend/src/auth/AuthContext.jsx`):

| Clave | Contenido |
|---|---|
| `authToken` | El JWT firmado (HS256) que se manda en `Authorization: Bearer` en cada pedido (`api/httpClient.js`). |
| `authTokenExpiresAt` | Cuándo vence, para descartarlo al abrir la app sin consultar al backend. |
| `authProfile` | Nombre, email y rol, para dibujar la cabecera sin esperar a `/users/me`. |

`localStorage` lo puede leer **cualquier código JavaScript que corra en el sitio**. Si un atacante lograra ejecutar código en la página (XSS), podría copiar el token y usarlo desde otro lugar hasta que venza.

## Qué tan expuesto está hoy

- **React escapa todo lo que muestra.** El frontend no usa `dangerouslySetInnerHTML` ni `innerHTML`, así que un nombre o una descripción con `<script>` se muestra como texto y no se ejecuta.
- **Pocos scripts de terceros.** Solo se carga el script de acceso con Google (`accounts.google.com`). El resto se compila con Vite y se sirve desde el mismo sitio.
- **El token dura 4 horas** (issue #100). Un token copiado no sirve más allá de ese plazo.
- **Una cuenta deshabilitada pierde el acceso enseguida.** `JwtAuthenticationFilter` vuelve a leer el usuario en cada pedido, así que deshabilitar la cuenta corta el token robado aunque no haya vencido.
- **Ante un 401, la app cierra la sesión** (`SESSION_EXPIRED_EVENT`) y borra las tres claves. «Salir» también las borra.
- **No se guardan contraseñas.** Tampoco se guardan datos de pago ni comprobantes en el navegador.

## Alternativas evaluadas

| Alternativa | Qué resuelve | Costo | Decisión |
|---|---|---|---|
| Token en `localStorage` (actual) | Simple. Funciona con el frontend en Azure Storage y el backend en otro dominio. | Expuesto a XSS. | **Se mantiene**, con las medidas de arriba. |
| `sessionStorage` | El token se borra al cerrar la pestaña. | Sigue expuesto a XSS. La clienta tiene que volver a ingresar en cada pestaña nueva, por ejemplo al abrir el link de WhatsApp. | No: empeora el uso y no cambia el riesgo principal. |
| Cookie `HttpOnly` + `Secure` + `SameSite` | El JavaScript no puede leer el token. | Requiere protección CSRF, que frontend y backend compartan dominio (o configurar CORS con credenciales) y cambiar el login, el logout y los tests. | Para más adelante: conviene cuando la app tenga dominio propio (`reservas.<dominio>` y `api.<dominio>`). |
| Token en memoria + refresh token en cookie | Es lo más seguro. | Requiere un endpoint de refresh, la rotación de tokens y una tabla de tokens revocados en el backend. | Excede el alcance del proyecto. |

## Próximos pasos recomendados

1. **Política de seguridad de contenido (CSP).** Permitir scripts solo del propio sitio y de `accounts.google.com`. Con eso, aunque se cuele un `<script>`, el navegador no lo ejecuta. Azure Storage no deja configurar encabezados, así que hay dos caminos:
   - Una etiqueta `<meta http-equiv="Content-Security-Policy">` en `index.html`.
   - Poner Azure Front Door delante del sitio y configurar el encabezado ahí.

   En los dos casos hay que probarlo con el botón de Google y con Mercado Pago antes de publicarlo.
2. **Cookie `HttpOnly`** cuando haya dominio propio (ver la tabla).
3. **No agregar** `dangerouslySetInnerHTML` ni scripts de terceros sin revisarlo en equipo.

## Relación con la Ley 18.331

El token no contiene datos sensibles. Lleva el identificador del usuario, el rol y la expiración. `authProfile` guarda nombre y email, que son datos personales. Se borran al salir o al vencer la sesión, y solo quedan en el navegador de la propia persona.
