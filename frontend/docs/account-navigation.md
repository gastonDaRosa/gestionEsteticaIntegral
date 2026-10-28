# Inicio de sesión y navegación de cuenta

Después de autenticar con Google, el usuario llega a `/mi-cuenta`. La portada
incluye bienvenida, accesos de cuenta y categorías de tratamientos.
El nombre de Google se utiliza únicamente para presentación después de que el
backend autentica la credencial. No se guarda la credencial de Google.

| Acceso | Destino |
| --- | --- |
| Inicio | `/mi-cuenta` |
| Nueva reserva | `/reservar` |
| Próximo turno / Mis turnos | `/mis-turnos` |
| Cuponeras | `/mis-cuponeras` |
| Mi perfil | `/mi-perfil` |
| Tratamientos / categorías | `/tratamientos` |
| Packs | `/packs` |

Las rutas de cuenta requieren sesión. El menú de usuario permite abrir el perfil
y salir; se puede cerrar con Escape. Las sesiones anteriores al cambio muestran
una bienvenida genérica hasta volver a iniciar sesión.

Turnos, cuponeras y edición del perfil muestran estados informativos hasta
integrar sus operaciones. La portada no presenta reservas, precios ni
recomendaciones personalizadas ficticias. Los espacios visuales conservan fondos
neutros hasta validar las imágenes con la clienta.

Validación: 28 pruebas correctas, build correcto y lint sin errores (advertencia
preexistente de Fast Refresh). Pendiente de validación visual en navegador móvil
y escritorio y prueba manual con una cuenta real de Google.
