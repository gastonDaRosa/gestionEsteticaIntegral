# Issue #13 — CU06: Administrar usuarios y roles

## Decisiones

- Solo ADMIN administra cuentas, roles y permisos. No puede deshabilitarse ni cambiar su propio rol.
- Debe quedar al menos un ADMIN ACTIVE; las mutaciones de cuentas se serializan con bloqueo pesimista en orden de identificador.
- COLLABORATOR puede tener MANAGE_SERVICES y/o MANAGE_AGENDA, o ninguno. ADMIN tiene acceso administrativo general; CUSTOMER solo acceso propio.
- MANAGE_AGENDA permite consultar el catálogo administrativo para seleccionar servicios al configurar disponibilidad; no permite modificar servicios.
- El rol no crea un Profesional. Se conservan los perfiles existentes. Al pasar a CUSTOMER se crea Client si no existe.
- Las cuentas nuevas quedan DISABLED sin credenciales. Una invitación por correo permite crear la contraseña y habilitar la cuenta.
- Enlaces aleatorios de 256 bits, hash SHA-256 en base, vencimiento de 24 horas, un solo uso. Reenviar invalida los enlaces anteriores. Deshabilitar también los invalida.
- El administrador nunca recibe el enlace ni la contraseña. La contraseña se valida y almacena con BCrypt.
- Para vincular un cliente se selecciona explícitamente su ficha, se verifica su identidad presencialmente o por un canal previamente verificado y se describe el procedimiento (sin documentos ni datos clínicos). Se registra responsable y fecha. No se vincula por coincidencia de correo.
- El modelo existente representa al cliente sin acceso con un User sin AccessIdentity. La asociación reutiliza ese User y Client; rechaza clientes con acceso previo.
- El correo de acceso no se modifica en el formulario general. Para acceso LOCAL se envía verificación a la nueva dirección y se establece una nueva contraseña. Hasta confirmar sigue vigente el correo anterior. La identidad Google conserva su sub y nunca se edita ni vincula automáticamente. Las cuentas exclusivamente Google no admiten esta operación.
- Las operaciones y su auditoría se guardan en la misma transacción. Un fallo SMTP revierte la creación o la solicitud de cambio; un correo entregado antes de un eventual fallo de commit podría contener un enlace inválido, que deberá reenviarse.
- El JWT consulta rol, permisos y estado actuales en cada petición. La interfaz actualiza el perfil al recuperar foco y cada 30 segundos; el backend siempre decide el acceso.

## Uso local

El personal ingresa por `/admin`, que dirige a `/admin/ingresar` si no hay sesión y conserva el destino solicitado. El sitio de clientes no muestra enlaces administrativos. Las cuentas Cliente y los colaboradores sin permisos no pueden entrar al panel. Se comparte la autenticación existente; ingresar por `/ingresar` mantiene el flujo de clientes.

1. Levantar las dependencias locales necesarias: `docker compose -f docker/docker-compose.yml up -d postgres n8n`. El envío de correos se realiza mediante SMTP de Gmail; no requiere una bandeja de correo local.
2. Configurar las variables SMTP indicadas abajo en el `.env` local. La configuración de ejecución del backend en VS Code carga ese archivo mediante `envFile`; si se inicia desde una terminal, las variables deben estar disponibles en ese proceso. Spring no importa automáticamente el `.env` de Docker. Reiniciar el backend después de modificar la configuración.
3. Entrar con un ADMIN existente a `/admin/usuarios`. Crear la cuenta sin contraseña.
4. Abrir la bandeja real del destinatario, revisar también spam, seguir el enlace y establecer la contraseña.
5. Para cambiar un correo LOCAL, solicitar la verificación desde la cuenta seleccionada, abrir el mensaje en la nueva dirección y establecer la contraseña. El correo anterior sigue vigente hasta confirmar; la identidad de Google no se modifica.

### SMTP de Gmail en desarrollo

Usar una cuenta remitente con verificación en dos pasos y una contraseña de aplicación, si la cuenta permite generarla. No usar la contraseña habitual de Gmail. Referencias: [contraseñas de aplicación](https://support.google.com/accounts/answer/185833?hl=es) y [SMTP de Gmail](https://developers.google.com/workspace/gmail/imap/imap-smtp).

```dotenv
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USERNAME=cuenta-remitente@gmail.com
SMTP_PASSWORD=REEMPLAZAR_POR_CONTRASENA_DE_APLICACION
SMTP_AUTH=true
SMTP_STARTTLS=true
ACTIVATION_FROM=cuenta-remitente@gmail.com
ACTIVATION_BASE_URL=http://localhost:5173/activar-cuenta
```

Los valores anteriores son ejemplos: no guardar credenciales reales en esta documentación, `.env.example`, commits ni PR. El remitente debe corresponder a la cuenta configurada. Esta configuración entrega mensajes reales; usar destinatarios de prueba propios.

El enlace con `localhost` funciona únicamente desde el equipo donde está levantado el frontend. Ajustar el puerto a la instancia en uso. Para otros equipos o producción, configurar una URL accesible; en producción debe ser HTTPS y el proveedor de correo debe estar configurado para ese entorno.

La URL recibida contiene `#token=...`. Abrir el enlace completo desde el correo: la pantalla retira el token de la barra de direcciones después de leerlo. Recargar esa dirección ya limpia no recupera el token. La lectura contempla React StrictMode en desarrollo.

El Compose y los valores por defecto de `application.yml`/`.env.example` todavía incluyen la alternativa de correo local. Para el entorno con Gmail, las variables anteriores reemplazan esos valores; no es necesario levantar el servicio Mailpit.

El alta inicial del primer administrador de producción sigue siendo responsabilidad de la configuración del entorno. Para pruebas locales existe un [inicializador opcional de cuentas demo](../desarrollo/demo-users.md), sin envío de correos ni modificación de cuentas existentes.

## API

Todas las rutas tienen prefijo `/api/v1`.

| Método | Ruta                                           | Operación                                                            |
| ------ | ---------------------------------------------- | -------------------------------------------------------------------- |
| GET    | /admin/users?role=ADMIN&page=0                 | Página de 20 usuarios; filtro opcional                               |
| GET    | /admin/users/{id}                              | Consultar una cuenta                                                 |
| GET    | /admin/users/client-candidates?name=Ana&page=0 | Búsqueda paginada de clientes para asociación explícita              |
| POST   | /admin/users                                   | Crear e invitar; clientId y verification opcionales para vinculación |
| PUT    | /admin/users/{id}                              | Actualizar nombre de cuenta, teléfono, rol y permisos                |
| PATCH  | /admin/users/{id}/status                       | Habilitar/deshabilitar con enabled                                   |
| POST   | /admin/users/{id}/invitation                   | Reenviar activación                                                  |
| POST   | /admin/users/{id}/email-change                 | Solicitar cambio verificado de correo LOCAL                          |
| POST   | /auth/activate                                 | Consumir token y establecer contraseña; ruta pública                 |

La auditoría registra CREATE, VERIFY_CLIENT, UPDATE, ENABLE, DISABLE, INVITE, REQUEST_EMAIL_CHANGE, VERIFY_EMAIL_CHANGE y ACTIVATE, sin tokens ni contraseñas.

## Fuera de alcance

Eliminación de cuentas, roles personalizados, módulos de negocio futuros, recuperación de acceso CU07, autenticación por WhatsApp, nuevos proveedores y pantalla de auditoría.

## Verificación

- Pruebas de integración: permisos efectivos con tokens anteriores, creación, vinculación, activación, expiración, replay, cambio de correo, conservación de Google, validación, último administrador, concurrencia y rollback por fallo SMTP.
- Pruebas frontend: protección de ruta, filtros, cancelación, alta con permisos, confirmación de deshabilitación, errores y activación.
- RNF06: objetivo de percentil 95 <= 3 segundos con 20 usuarios concurrentes en entorno equivalente a producción, excluyendo esperas externas. Las pruebas de integración con Testcontainers no certifican ese requisito ni sustituyen las pruebas de rendimiento sobre PostgreSQL.
- Se incluye `scripts/performance/cu06-users.js` para ejecutar esa medición con k6, BASE_URL y un ADMIN_TOKEN de prueba. No ejecuta altas, modificaciones ni envíos de correo.

### Validación funcional informada

Verificaciones confirmadas por la responsable de las pruebas el 03/11/2026:

- Listado, filtro, creación y edición de usuarios.
- Roles y permisos de colaboradores; rechazo de accesos sin autorización.
- Entrada del personal por `/admin`, sin enlaces administrativos en el sitio de clientes.
- Habilitación y deshabilitación; conservación de antecedentes y aplicación de cambios sobre sesiones existentes.
- Protección del último Administrador y restricciones sobre la propia cuenta.
- Invitación, activación y cambio verificado de correo mediante SMTP de Gmail.
- Asociación con clientes existentes y trazabilidad de las operaciones.
- Validación integral sobre PostgreSQL y verificación de rendimiento según RNF06 informadas como satisfactorias.

Este registro refleja la confirmación de la responsable; no adjunta mediciones ni salidas de herramientas de esas verificaciones manuales. La aprobación del PR, el resultado de CI y su integración en `dev` se registran por separado.
