# Issue #100 — CU03: Logout con JWT

## Situación

La sesión es un JWT firmado (HS256) que el frontend guarda en `localStorage`. El backend no guarda sesiones: valida la firma y la expiración en cada request.

- **Logout:** el frontend borra el token. No existe un endpoint de logout, porque el backend no tiene nada que cerrar.
- **Consecuencia:** si alguien copió el token antes del logout (por ejemplo, con XSS o desde una computadora compartida), puede seguir usándolo hasta que venza.
- **Lo que sí se corta en el momento:** `JwtAuthenticationFilter` vuelve a leer el usuario en cada request. Una cuenta deshabilitada, o con el rol o los permisos cambiados, pierde el acceso en el siguiente request, aunque su token no haya vencido.

## Decisión

La expiración del token pasa de **24 horas a 4 horas**:

```yaml
app:
  security:
    jwt-expiration-ms: ${JWT_EXPIRATION_MS:14400000}
```

Justificación:

- **El riesgo que queda es acotado.** Un token robado sirve como máximo 4 horas, y no sirve nunca contra una cuenta deshabilitada.
- **4 horas cubren el uso real.** Una clienta reserva en minutos. El personal del salón trabaja por turnos de mañana o de tarde, y vuelve a ingresar una vez por turno. Con Google One Tap, volver a ingresar es un clic.
- **El frontend ya maneja el vencimiento.** Al cargar descarta un token vencido (`expiresAt`), y consulta el perfil cada 30 segundos y al recuperar el foco. Ante un 401 cierra la sesión, así que no queda una pantalla rota con un token vencido.
- **Se cambia sin tocar código.** Con la variable `JWT_EXPIRATION_MS` cada ambiente puede ajustar el valor.

## Alternativas evaluadas

| Alternativa | Qué resuelve | Costo | Decisión |
| --- | --- | --- | --- |
| Expiración corta (elegida) | Limita la ventana de un token robado | Re-login cada 4 h | Adoptada |
| Lista de tokens revocados (`jti` en base o Redis) | Logout inmediato en el servidor | Una consulta extra por request y una tabla con limpieza periódica. Contradice la idea de un token sin estado | Descartada por ahora |
| Access token corto (15 min) + refresh token | Logout real y sesiones largas sin re-login | Endpoint `/auth/refresh`, rotación y almacenamiento de refresh tokens, cookie `HttpOnly`, cambios en el frontend | Evolución futura si la sesión de 4 h resulta incómoda |
| Sesión de servidor (cookie de sesión) | Logout inmediato y simple | Cambia todo el modelo de autenticación ya implementado | Descartada |

**Riesgo aceptado:** después del logout, un token copiado sigue siendo válido hasta 4 horas, salvo que la cuenta se deshabilite. Se acepta porque la aplicación no maneja pagos con tarjeta dentro del sitio (Mercado Pago es externo) y porque deshabilitar la cuenta corta el acceso en el momento.

## Si se adopta refresh token

Si en el futuro se adopta refresh token, el orden sería este:

1. Bajar el access token a 15 minutos.
2. Emitir un refresh token opaco en una cookie `HttpOnly`, `Secure` y `SameSite=Strict`, y guardar su hash en la base.
3. Rotarlo en cada uso.
4. Agregar `POST /api/v1/auth/logout` para revocarlo.
