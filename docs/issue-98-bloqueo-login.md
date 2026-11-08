# Issue #98 — CU03: Limitar intentos de login fallidos

Forma parte del RNF de seguridad de autenticación: `POST /api/v1/auth/login` ya no permite probar contraseñas sin límite.

## Regla

- Se cuentan los fallos consecutivos por email normalizado (minúsculas, sin espacios).
- Al quinto fallo seguido el email queda bloqueado 15 minutos y el contador vuelve a cero.
- Durante el bloqueo se responde el mismo 401 `Email o contraseña incorrectos`, incluso con la contraseña correcta. No se revela que el email está bloqueado.
- Los intentos durante el bloqueo no lo extienden. Al vencer, hay otros 5 intentos.
- Un login correcto borra el registro y reinicia el contador.
- Una cuenta deshabilitada (`DisabledException`) no suma fallos: no es una contraseña probada.

Los dos valores se configuran en `application.yml`:

```yaml
app:
  security:
    login-attempts:
      max-failures: ${LOGIN_MAX_FAILURES:5}
      lock-duration: ${LOGIN_LOCK_DURATION:15m}
```

## Diseño

| Pieza | Responsabilidad |
| --- | --- |
| `V2__intentos_de_login.sql` | Tabla `login_attempts`: una fila por email con `failed_count`, `last_failure_at` y `locked_until`. |
| `domain/LoginAttempt` | Regla pura: sumar un fallo, bloquear al llegar al máximo, saber si está bloqueado en un instante. |
| `repository/LoginAttemptRepository` | Lectura con `SELECT ... FOR UPDATE` y borrado directo por email. |
| `identity/service/LoginAttemptService` | `isBlocked`, `recordFailure` y `reset`. Usa un `Clock` inyectado y los valores configurables. |
| `identity/service/LocalAuthService.login` | Consulta el bloqueo antes de autenticar, registra el fallo o reinicia el contador. |

Decisiones:

- **Persistencia en Postgres y no en memoria.** Un contador en memoria se pierde al reiniciar y no se comparte si hay más de una instancia del backend. Redis sería la opción para mucho tráfico, pero agrega infraestructura que el proyecto no necesita hoy.
- **El fallo se guarda en su propia transacción** (`REQUIRES_NEW` con `TransactionTemplate`). El login es `@Transactional` y hace rollback al fallar; si el fallo se guardara en esa transacción, se perdería.
- **Concurrencia.** Varios intentos simultáneos con el mismo email se ordenan con el bloqueo de fila (`FOR UPDATE`), así ningún fallo se pierde. Si dos intentos crean la fila a la vez, el segundo recibe una violación de clave primaria y se reintenta una vez, ya con la fila existente.
- **Se cuentan también emails que no existen.** Si solo se bloquearan cuentas reales, el bloqueo revelaría qué emails están registrados.

## Limitaciones aceptadas

- **Bloqueo intencional de cuentas ajenas.** Quien conozca el email de una clienta puede bloquearle el login 15 minutos. La duración corta limita el daño; el login con Google no se ve afectado.
- **Sin límite por IP.** Un atacante puede probar pocas contraseñas sobre muchos emails. Se resuelve mejor con un limitador por IP (por ejemplo Bucket4j o el proxy inverso), en un issue aparte.
- **Diferencia de tiempo de respuesta.** Durante el bloqueo no se calcula BCrypt, así que la respuesta es algo más rápida. Igualarla requiere verificar contra un hash ficticio; no se consideró necesario para el alcance actual.
- **Crecimiento de la tabla.** Los emails inexistentes dejan filas. Si crece, se puede agregar una tarea programada que borre filas con `last_failure_at` antigua y sin bloqueo vigente.

## Pruebas

- `LoginAttemptTest` (unitaria): bloqueo al quinto fallo, reinicio del contador y vencimiento exacto a los 15 minutos.
- `LocalAuthServiceTest` (unitaria): un email bloqueado no llega al `AuthenticationManager`, un fallo se registra, un éxito reinicia y una cuenta deshabilitada no suma.
- `LoginAttemptIntegrationTest` (contexto completo y MockMvc): el sexto intento con contraseña correcta devuelve 401 con el mensaje genérico; al vencer el bloqueo se ingresa; un éxito reinicia los fallos; se cuentan emails inexistentes; el email se normaliza antes de contar.
