# Issue #6 — evidencia y revisión

Fecha: 24 de octubre de 2026.

## Entregable

Base React con layout público, portada, componentes reutilizables, rutas públicas,
estructura administrativa preliminar y estilos mobile-first. El alcance y las
dependencias se detallan en el README del frontend.

## Criterios propuestos para aceptación

- La aplicación inicia sin backend y puede compilarse.
- Las rutas públicas y administrativas muestran su página o un estado informativo.
- La navegación permite cambiar de sección y recuperarse de una ruta desconocida.
- El menú público se adapta al ancho disponible y puede usarse con teclado.
- El contenido conserva legibilidad y no desborda horizontalmente desde 320 px.
- Las funciones pendientes se identifican sin simular operaciones de negocio.
- El equipo revisa el resultado y acepta el alcance de esta base.

## Verificación automática

Resultados ejecutados sobre los cambios locales:

| Comando desde `frontend` | Resultado |
| --- | --- |
| `npm.cmd run lint` | Correcto, sin errores |
| `npm.cmd run build` | Correcto, bundle de producción generado |
| `npm.cmd test` | 18 pruebas correctas |

Build y tests se ejecutaron fuera de la restricción de lectura del sandbox,
porque esbuild no podía leer los directorios superiores de su configuración.
React Router emite dos avisos sobre comportamiento futuro en v7; no hay fallos.
Los tests de DOM no verifican distribución visual ni CSS.

## Revisión visual aprobada

La responsable confirmó que realizó la revisión visual en móvil y escritorio
en su navegador y que el resultado es correcto. Esta validación fue informada
por la usuaria; no se realizó mediante el navegador integrado de Codex.
No se adjuntaron capturas ni se especificaron los anchos exactos utilizados.

| Ancho | Comprobación | Estado |
| --- | --- | --- |
| Móvil | Revisión visual en navegador | Aprobada por la usuaria |
| Escritorio | Revisión visual en navegador | Aprobada por la usuaria |

Recorrido de referencia para repetir la revisión (anchos sugeridos: 320, 390,
768 y 1440 px):

1. Ejecutar `npm run dev` y abrir `/`.
2. Probar los anchos sugeridos, también con el menú abierto.
3. Usar Tab para ver el enlace «Saltar al contenido» y el foco visible.
4. Abrir el menú, pulsar Escape y comprobar que el foco vuelve al botón.
5. Navegar a tratamientos, packs, preguntas frecuentes, orientación y reservas.
6. Abrir `/tratamientos/sin-datos` y `/packs/sin-datos` y regresar al catálogo.
7. Abrir `/admin` y recorrer servicios, disponibilidad y usuarios y roles.
8. Probar una ruta desconocida pública y otra bajo `/admin`; volver al inicio.
9. Recargar `/tratamientos` y `/admin/agenda` y comprobar que conservan su ruta.
10. Registrar capturas de móvil y escritorio y aceptación del equipo en el PR.

## Cierre

La revisión visual está aprobada por la usuaria. Queda la revisión y aceptación
del alcance por el equipo mediante el PR. La issue no se marca como cerrada
automáticamente. El PR de esta funcionalidad debe apuntar a `dev` y vincular la #6.
Según el plan SCM (2.10.4), al menos otro integrante del equipo debe revisar el
PR. Antes de integrar se verifica el funcionamiento, las pruebas y la ausencia
de conflictos; cualquier conflicto se resuelve en la rama de trabajo.
