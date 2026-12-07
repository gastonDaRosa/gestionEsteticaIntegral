# Verificación del correo en el registro con contraseña (CU04)

Quien se registra con email y contraseña recibe un mail con un enlace para confirmar que el correo es suyo. **No bloquea el ingreso**: la cuenta se usa igual y el sitio muestra un aviso hasta que se confirme.

## Por qué

- **Errores de tipeo** (`gmial.com`): sin verificar, la clienta no puede recuperar la contraseña y los avisos le llegan a otra persona.
- **Registro con un correo ajeno**: no permite robar la cuenta (la dueña real puede usar la recuperación), pero deja datos de contacto que nadie confirmó.

Se eligió no bloquear para no frenar la primera reserva de una clienta nueva. Más adelante se puede exigir la verificación para acciones puntuales (por ejemplo, pagar online) mirando `User.isEmailVerified()`.

## Cuándo un correo queda verificado

| Situación | Cómo |
| --- | --- |
| Registro con contraseña | Al abrir el enlace del mail (`POST /auth/email-verification/confirm`) |
| Registro o ingreso con Google | Siempre: Google ya exige `email_verified` |
| Cuenta creada por la administradora | Al activarla con el enlace de invitación (`/auth/activate`) |
| Cambio de correo verificado | Al confirmar el enlace que llegó al correo nuevo |
| Recuperación de contraseña | Al elegir la contraseña nueva con el enlace del mail |
| Usuarios demo | Al crearlos (direcciones `example.test`) |

Si el correo cambia (`User.updateContact` con otro email), la verificación se borra.

## Datos

- `users.email_verified_at` (V18): fecha de la verificación, `NULL` = sin verificar.
- Los tokens reutilizan `account_invitations` con el propósito `EMAIL_VERIFICATION`: SHA-256 en la base, un solo uso, 24 horas.
- La migración marca como verificadas las cuentas existentes del personal, las de Google y las que ya usaron un enlace enviado a ese correo. Las clientas que se registraron con contraseña antes de este cambio quedan sin verificar y ven el aviso.

## API

| Método | Ruta | Respuesta |
| --- | --- | --- |
| `POST` | `/api/v1/auth/email-verification/confirm` `{ token }` | `204`, o `422 INVALID_VERIFICATION_TOKEN` si venció, ya se usó, no existe o el correo cambió |
| `POST` | `/api/v1/users/me/email-verification` (con sesión) | `202` siempre. Sin efecto si ya está verificado o se pidió hace menos de 1 minuto |
| `GET` | `/api/v1/users/me` | Suma `emailVerified` |

El reenvío está en el grupo `ACCOUNTS` del límite por IP (#136).

Un enlace de verificación no sirve para `/auth/activate` ni para la recuperación de contraseña, y viceversa: cada endpoint acepta solo su propósito.

## Frontend

- `EmailVerificationBanner` (en `PublicLayout`): aviso con el correo y el botón "Reenviar el enlace". Solo con `profile.emailVerified === false`, así un perfil guardado antes del cambio no lo muestra.
- `/verificar-correo#token=...` (`VerifyEmailPage`): confirma al abrir, saca el token de la barra y pide el perfil otra vez (`refreshProfile` de `AuthContext`) para que el aviso desaparezca enseguida.
- El aviso de Google One Tap no aparece en esa pantalla.

## Configuración

`EMAIL_VERIFICATION_BASE_URL` (por defecto `http://localhost:5173/verificar-correo`). En el perfil `prod` es obligatoria, igual que `RECOVERY_BASE_URL`: el Bicep la arma con la URL del front. **En Azure dev hay que cargarla antes de mergear**, o el backend no arranca.

## Pruebas

- `EmailVerificationIntegrationTest`: registro → mail → confirmación, enlace de un solo uso, registro aunque falle el SMTP, reenvío (invalida el anterior, freno de 1 minuto, nada si ya está verificado, requiere sesión), enlace a un correo viejo, enlaces cruzados con activación y recuperación, recuperación y Google marcan verificado, cambio de correo borra la verificación.
- `VerifyEmailPage.test.jsx` y `EmailVerificationBanner.test.jsx`.
