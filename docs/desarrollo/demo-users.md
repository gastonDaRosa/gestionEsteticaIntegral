# Usuarios de prueba para desarrollo

El inicializador crea cinco cuentas con acceso LOCAL habilitado, sin enviar invitaciones ni crear profesionales. Solo se ejecuta con el perfil `dev` y `SEED_DEMO_USERS=true`. La contraseña común a las cinco cuentas se obtiene de `DEMO_USERS_PASSWORD`; se guarda exclusivamente su hash BCrypt.

| Correo | Rol | Permisos |
|---|---|---|
| admin@demo.example.test | Administrador | Administración general |
| cliente@demo.example.test | Cliente | Operaciones propias, con ficha Client |
| servicios@demo.example.test | Colaborador | Administrar servicios |
| agenda@demo.example.test | Colaborador | Configurar disponibilidad |
| sinpermisos@demo.example.test | Colaborador | Ninguno; panel restringido |

## Activación en PowerShell

Desde `backend`, configurar las variables en la misma terminal donde se inicia el backend:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SEED_DEMO_USERS = 'true'
# Pedir la contraseña sin mostrarla ni dejarla como literal en el historial.
$demoCredential = Get-Credential -UserName 'demo' -Message 'Elegí la contraseña de las cuentas demo'
$env:DEMO_USERS_PASSWORD = $demoCredential.GetNetworkCredential().Password
mvn.cmd spring-boot:run
```

La contraseña debe tener al menos 8 caracteres, un máximo de 72 bytes UTF-8, no ser común ni contener los identificadores admin, cliente, servicios, agenda o sinpermisos. No se imprime ni se registra en logs. El backend necesita además la configuración habitual de PostgreSQL y Google.

También se pueden proporcionar estas variables mediante el entorno de ejecución del IDE. Editar `.env` por sí solo no hace que Spring lo cargue automáticamente.

Después de la primera ejecución, desactivar la opción para los siguientes arranques:

```powershell
$env:SEED_DEMO_USERS = 'false'
Remove-Item Env:DEMO_USERS_PASSWORD -ErrorAction SilentlyContinue
```

Desactivar el inicializador no elimina las cuentas. La contraseña elegida sigue siendo la de ingreso. Entrar como Cliente por `/ingresar`; el personal entra por `/admin`.

## Conservación de datos existentes

- Si el correo ya corresponde a un User o una identidad LOCAL, se omite la cuenta completa.
- No se cambian contraseñas, roles, permisos, estados ni perfiles existentes. Cambiar DEMO_USERS_PASSWORD en otro arranque no restablece las contraseñas anteriores.
- Si ocurre un error de persistencia, se revierte el lote completo.
- No crea un Professional ni datos de agenda, reservas, pagos o tratamientos.
- El perfil de producción no registra este inicializador. Si se combina dev con cualquier otro perfil y se habilita el inicializador, el arranque falla antes de crear usuarios.

Estas cuentas son fixtures para una base local, no el mecanismo de alta inicial del administrador de producción. Para comprobar el CU06 completo, ingresar con el administrador demo y crear otras cuentas mediante invitación y activación por correo.

## Profesional Leniza en dev

El despliegue de `dev` habilita `SEED_LENIZA_DEMO` junto con la precarga del cat?logo. El inicializador busca la cuenta ADMIN existente `leniza@demo.example` y conserva su correo, contrase?a y rol. Si falta, escribe un aviso en el log y vuelve a buscarla en el pr?ximo arranque.

Crea la ficha profesional **Leniza** si hace falta, publica los borradores de V16 y agrega las asignaciones faltantes para todos los servicios publicados con los horarios del centro. Las asignaciones existentes conservan su configuraci?n. Para probar reservas, verific? el horario del centro.

## Pruebas con correo real

Las cuentas demo usan direcciones reservadas `example.test`: sirven para iniciar sesión, pero no son buzones reales ni recibirán mensajes enviados por Gmail. Para probar invitaciones o un cambio de correo, usar una dirección real propia como destinatario.

El entorno de desarrollo utiliza [SMTP de Gmail configurado para el CU06](../funcionalidades/issue-13-users.md#smtp-de-gmail-en-desarrollo). El inicializador sigue sin enviar correos: crea directamente las credenciales locales. Para verificar el flujo normal, usar el administrador demo para invitar otra cuenta a una dirección real o solicitar un cambio de correo LOCAL hacia una dirección propia.

Si se confirma el cambio de correo de una cuenta demo, el inicializador no sigue esa cuenta por su nuevo correo. Dejar `SEED_DEMO_USERS=false` después de la carga inicial para evitar volver a crear una cuenta con la dirección demo anterior.
