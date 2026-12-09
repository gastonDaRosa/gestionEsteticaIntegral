# Issue #136 — CU03: Limitar la cantidad de requests por IP

Forma parte del RNF de seguridad, como segunda capa junto al bloqueo por email (#98). El bloqueo por email frena el ataque a una cuenta. Este límite frena el ataque de volumen: muchas requests desde una IP, cambiando de email o pegándole a cualquier endpoint, que llenarían la CPU con BCrypt y el pool de conexiones de la base.

## Regla

Cada IP tiene un balde de fichas por grupo de endpoints. Cada request gasta una ficha y las fichas se reponen de a poco a lo largo del período. Sin fichas, la respuesta es `429 Too Many Requests` con el header `Retry-After` (segundos hasta la próxima ficha) y un ProblemDetail con `code: TOO_MANY_REQUESTS`. La request no llega a la autenticación, a BCrypt ni a la base.

| Grupo | Endpoints | Límite por IP |
| --- | --- | --- |
| `LOGIN` | `POST /api/v1/auth/login`, `POST /api/v1/auth/google` | 10 por minuto |
| `ACCOUNTS` | `POST /api/v1/auth/register`, `POST /api/v1/auth/activate`, `POST /api/v1/users/me/email-verification` | 5 por hora |
| `PASSWORD_RECOVERY` | `POST /api/v1/auth/password-recovery` y `/confirm` | 5 por hora |
| `API` | Resto de `/api/**` | 300 por minuto |

No se limitan los webhooks (`/api/v1/webhooks/**`: Mercado Pago llama desde pocas IPs y cada aviso se valida con su firma), el preflight de CORS (`OPTIONS`) ni lo que está fuera de `/api` (el actuator corre en otro puerto).

Los límites son generosos a propósito: varias clientas pueden compartir una IP (el wifi del salón, datos móviles con CGNAT). El frontend ya muestra un mensaje para el 429.

Se configuran en `application.yml`:

```yaml
app:
  security:
    rate-limit:
      enabled: ${RATE_LIMIT_ENABLED:true}
      login:
        capacity: 10
        period: 1m
      # accounts, password-recovery, api: igual
```

## Diseño

| Pieza | Responsabilidad |
| --- | --- |
| `shared/security/RateLimitGroup` | Decide a qué grupo pertenece una request (método + ruta), o si no se limita. |
| `shared/security/RateLimiter` | Un balde Bucket4j por grupo e IP, guardados en Caffeine. Cuenta los rechazos en la métrica `security.rate_limit.rejected` (tag `group`). |
| `shared/security/RateLimitFilter` | Filtro de Spring Security, después de CORS y antes de la autenticación. Responde el 429 y lo registra en el log con grupo e IP. |
| `shared/config/RateLimitConfiguration` | Crea el `RateLimiter` solo si `enabled` es true. `SecurityConfig` agrega el filtro solo si el bean existe. |

Decisiones:

- **Va después de CORS.** Si el 429 saliera sin los headers de CORS, el navegador lo mostraría como un error de red y el frontend no podría leer el mensaje.
- **En memoria y no en Postgres.** Consultar la base en cada request para protegerla de exceso de requests sería contradictorio. Caffeine descarta los baldes de IPs que dejan de usarse (después del período más largo, un balde sin uso ya estaría lleno) y guarda como máximo 100.000. Alcanza porque el backend corre en una sola instancia (`maxReplicas: 1` en `infra/main.bicep`). Con varias instancias, cada una contaría por separado: habría que pasar a Bucket4j con Redis o Postgres.
- **Reposición gradual (`refillGreedy`).** Con 10 por minuto se repone una ficha cada 6 segundos, en lugar de las 10 juntas al final del minuto. Un uso normal nunca nota el límite.
- **Desactivado en los tests.** Todos los tests llaman desde 127.0.0.1 y compartirían los baldes. Los tests del límite lo activan explícitamente.

## La IP real detrás del ingress de Azure

En Azure Container Apps la conexión llega desde el proxy del ingress, que agrega la IP del cliente al final de `X-Forwarded-For`. Antes, `application-prod.yml` usaba `server.forward-headers-strategy: framework`, que confía en ese header venga de donde venga y toma el primer valor. Un atacante podía mandar `X-Forwarded-For: 1.2.3.4` inventado y estrenar un balde en cada request.

Ahora se usa `native`: la `RemoteIpValve` de Tomcat lee el header de derecha a izquierda, salta las IPs de proxies internos (rangos privados: 10/8, 172.16/12, 192.168/16, 100.64/10, 127/8, entre otros, configurables con `server.tomcat.remoteip.internal-proxies`) y toma la primera que no lo es. Si la conexión no viene de un proxy interno, ignora el header. Lo que el cliente inventa queda a la izquierda y nunca se usa. La valve también toma `X-Forwarded-Proto`, como antes.

Para verificar en dev después del deploy: el log `Límite de requests superado: grupo=... ip=...` tiene que mostrar la IP pública del cliente, no una IP privada del ingress. Si mostrara una IP privada, todas las clientas compartirían un mismo balde.

## Pruebas

- `RateLimitGroupTest`: clasificación de rutas.
- `RateLimitFilterTest` (reloj simulado): la request 11 de login en un minuto devuelve 429 con `Retry-After: 6`; no sigue la cadena; otra IP no se ve afectada; a los 6 segundos se repone una ficha y al minuto todas; los grupos son independientes; webhooks y preflight no se limitan.
- `RateLimitIntegrationTest` (Tomcat real, estrategia `native`): la IP sale de `X-Forwarded-For` cuando la conexión viene de un proxy de confianza; la IP que agrega el proxy gana sobre una inventada a la izquierda; el 429 lleva los headers de CORS.
- `RateLimitUntrustedProxyIntegrationTest`: si la conexión no viene de un proxy de confianza, cambiar `X-Forwarded-For` no da un balde nuevo.

## Límites aceptados

- **El bloqueo por email sigue pudiendo usarse contra una cuenta.** Con 5 intentos fallidos desde una sola IP (y dentro del límite de 10 por minuto), alguien que conoce el email de una cuenta la bloquea 15 minutos. Este issue no lo cambia. Una mejora posible es bloquear por email + IP, o pedir un CAPTCHA después de algunos fallos en lugar de bloquear.
- **Un atacante con muchas IPs** (botnet) no choca con el límite. Para eso hace falta un WAF o un servicio delante del backend (por ejemplo Azure Front Door), fuera del alcance del proyecto.
