# Pruebas del Sprint 1 — issue #8

Esta base permite preparar escenarios de usuarios, clientes, profesionales,
servicios y reservas. Incluye ejemplos de persistencia y autenticación HTTP.
La cobertura funcional se amplía en las issues correspondientes y la validación
conjunta del sprint se consolida en la #16.

## ejecución

Desde la raíz del repositorio:

```powershell
cd backend
mvn test
cd ../frontend
npm.cmd test
npm.cmd run lint
```

En Linux/macOS se puede usar `npm` en lugar de `npm.cmd`. En Windows,
`npm.cmd` evita depender de la política de ejecución de scripts de PowerShell.
Si Maven usa otro Java, ajustar `JAVA_HOME` al JDK 25 instalado y añadir su
directorio `bin` al comienzo de `PATH` en la terminal actual.

Las pruebas de integración del backend necesitan Docker en ejecución: en Windows,
Docker Desktop abierto (motor WSL2); en Linux, el servicio `docker` activo y el
usuario en el grupo `docker`. Testcontainers levanta un PostgreSQL 16 descartable
por cada corrida; la primera vez descarga la imagen `postgres:16-alpine`. Si
Docker no está disponible, fallan con `Could not find a valid Docker environment`.

## Convenciones

| Nivel                  | Ubicación y nombre                                                                                           | Ejecución desde su módulo                                             |
| ---------------------- | ------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------- |
| Unitarias backend      | `src/test/java/.../domain/*Test.java`; servicios futuros junto al paquete correspondiente, sin cargar Spring | `mvn "-Dtest=*Test,!*IntegrationTest,!EsteticaApplicationTests" test` |
| Integración backend    | `src/test/java/.../integration/*IntegrationTest.java`                                                        | `mvn "-Dtest=*IntegrationTest" test`                                  |
| Arranque backend       | `EsteticaApplicationTests`                                                                                   | `mvn -Dtest=EsteticaApplicationTests test`                            |
| Suite completa backend | Todas las anteriores, mediante Surefire                                                                      | `mvn test`                                                            |
| Frontend               | `*.test.js` o `*.test.jsx` junto al código probado                                                           | `npm.cmd test`                                                        |
| Frontend interactivo   | Misma suite, modo watch                                                                                      | `npm.cmd run test:watch`                                              |

Los nombres `*IntegrationTest` son reconocidos por Surefire: no se requiere
Failsafe ni ejecutar `mvn verify`. Cada prueba debe comprobar comportamiento
observable, crear sus propios objetos y funcionar sin depender de otra prueba.

## Datos reutilizables

`backend/src/test/java/com/gestionesteticaintegral/support/fixtures/DomainFixtures.java`
devuelve objetos nuevos y sin persistir en cada llamada:

| Método                                           | Datos                                                                              |
| ------------------------------------------------ | ---------------------------------------------------------------------------------- |
| `customer()`                                     | Usuario CUSTOMER activo con correo sintético `client@example.test`                 |
| `staff(Role.ADMIN)` / `staff(Role.COLLABORATOR)` | Usuarios administrativos de distintos roles                                        |
| `client(user)`                                   | Cliente relacionado con el usuario recibido                                        |
| `professional()`                                 | Profesional y usuario colaborador asociado                                         |
| `treatment()`                                    | Servicio de 60 minutos, precio 1000 y seña 200                                     |
| `offering()`                                     | Asociación habilitada entre profesional y servicio                                 |
| `booking(method)`                                | Reserva pendiente de pago o aprobación según el medio, con cliente y oferta nuevos |

Ejemplo de uso y variación, sin modificar otras pruebas:

```java
User user = DomainFixtures.customer();
user.changeStatus(UserStatus.DISABLED);
Client client = DomainFixtures.client(user);
User admin = DomainFixtures.staff(Role.ADMIN);
```

Si se necesitan varios clientes persistidos en el mismo escenario, cambiar el
correo con `updateContact` o construir el usuario con `User.registerCustomer`:
las fixtures no inventan identificadores aleatorios ni evitan restricciones
de unicidad. Persistir primero las dependencias de cada entidad; no asumir cascade.

Las reservas y pagos usan `DomainFixtures.START` (10/06/2035 a las 10:00).
La fábrica de reservas sustituye únicamente `LocalDateTime.now()` durante su
construcción mediante un mock estático de Mockito cerrado con try-with-resources.
Esto controla la validación temporal actual del dominio sin cambiar el reloj
de producción ni dejar el mock activo para otras pruebas. Nuevas reglas
temporales deben usar instantes explícitos o un reloj controlado.

En frontend, `src/test/fixtures/auth.js` ofrece `authResponse(overrides)` e
`invalidTokenResponse()`. Los tokens son cadenas sintéticas: no son credenciales.
El ejemplo `authApi.test.js` simula `fetch` y comprueba el request y la propagación
de errores; los tests de sesión simulan `authApi` y la interfaz de Google.

## Integración y aislamiento

- `ClientPersistenceIntegrationTest`: guarda usuario y cliente, fuerza `flush`,
  limpia el contexto de persistencia y vuelve a consultar las relaciones.
  También comprueba el rechazo de un correo duplicado en la base.
- `GoogleAuthIntegrationTest`: usa el contexto completo, MockMvc, seguridad,
  servicios, JWT propio y repositorios reales. Sustituye exclusivamente el bean
  `googleIdTokenDecoder`, evitando llamadas a Google. Comprueba registro HTTP 201,
  persistencia de usuario/cliente/identidad, firma y contenido del JWT emitido,
  token rechazado HTTP 401 sin crear cuentas y request inválido HTTP 400.
- `WebConfig` agrega `/api/v1` globalmente: la URL efectiva es
  `/api/v1/auth/google` aunque el controlador declare `/auth`.
- Todas las pruebas que persisten usan transacciones con rollback automático.
  No agregar `@Commit` ni seeds globales que condicionen otros escenarios.
- Las pruebas de integración activan el perfil `test` (configuración JWT
  sintética exclusiva de pruebas) e importan `TestcontainersConfiguration`, que
  provee un PostgreSQL 16 real mediante Testcontainers. Flyway aplica las
  migraciones y Hibernate valida el esquema, igual que en la aplicación; no usan
  la base PostgreSQL de desarrollo. Toda prueba nueva con `@SpringBootTest` o
  `@DataJpaTest` debe llevar `@Import(TestcontainersConfiguration.class)`.
- `src/test/setup.js`, registrado en Vitest, centraliza la limpieza de React,
  localStorage y sessionStorage, restaura spies, globals y temporizadores.


La prueba de registro no acredita persistencia del consentimiento: esa parte
sigue pendiente en `RegistrationService` y corresponde a la funcionalidad.

## Evidencia

Validación local del 28/10/2026:

- Backend: `mvn test` con JDK 25; 24 pruebas, sin fallos ni errores.
- Frontend: `npm.cmd test`; 30 pruebas aprobadas.
- ESLint: sin errores; advertencia existente de Fast Refresh en `AuthContext.jsx`.

Maven genera detalle XML y texto en `backend/target/surefire-reports/`.
Vitest informa resultados en terminal.
