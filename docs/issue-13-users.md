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

1. Levantar `docker compose -f docker/docker-compose.yml up -d` (incluye Mailpit).
2. Configurar SMTP_HOST, SMTP_PORT, SMTP_AUTH, SMTP_STARTTLS, ACTIVATION_BASE_URL y ACTIVATION_FROM según `.env.example`. El backend debe recibir esas variables por su mecanismo habitual; Spring no importa automáticamente el `.env` de Docker.
3. Entrar con un ADMIN existente a `/admin/usuarios`. Crear la cuenta sin contraseña.
4. Abrir la bandeja local `http://localhost:8025`, seguir el enlace y establecer la contraseña. No usar Mailpit en producción.
5. Para producción, usar un servidor SMTP con autenticación/TLS y dominio verificado, y una URL de activación HTTPS.

No se crea un administrador ni se cambian usuarios reales automáticamente. El alta inicial del primer administrador sigue siendo responsabilidad de la configuración del entorno.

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
- RNF06: validar en entorno equivalente a producción con 20 usuarios concurrentes y percentil 95 <= 3 segundos, excluyendo esperas externas. Las pruebas H2 no certifican ese requisito ni sustituyen las pruebas PostgreSQL.
- Se incluye `scripts/performance/cu06-users.js` para ejecutar esa medición con k6, BASE_URL y un ADMIN_TOKEN de prueba. No ejecuta altas, modificaciones ni envíos de correo.
