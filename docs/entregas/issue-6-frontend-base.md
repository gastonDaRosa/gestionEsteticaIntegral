# Frontend — estructura base (issue #6)

> Documento histórico de la entrega inicial de la issue #6. Describe el estado de ese incremento, no el estado actual. Para ejecutar el proyecto, consultar el [README principal](../../README.md).

React 18, JavaScript, Vite y React Router. Rama: `feature/6-frontend-base`.
Destino del PR de esta funcionalidad: `dev`. `main` conserva las versiones estables.

Los cambios se integran mediante PR revisado por al menos otro integrante del
equipo, con funcionamiento y pruebas verificados y sin conflictos pendientes.
Los conflictos se resuelven en la rama de trabajo antes del merge. No se realizan
cambios directos sobre `main`. Los commits deben agrupar cambios relacionados y
tener mensajes descriptivos. La rama se elimina después de integrar sus cambios.
Las entregas, demostraciones e hitos estables se identifican mediante tags; la
promoción a despliegue requiere las funcionalidades previstas completas, pruebas
superadas y defectos críticos resueltos.

## Ejecutar

Desde `frontend`, con Node.js 20 o 22:

```sh
npm ci
npm run dev
```

Abrir http://localhost:5173. En PowerShell se puede usar `npm.cmd`.
La base funciona sin backend. Vite redirige `/api` a `http://localhost:8080`.
El cliente HTTP usa `/api/v1` y permite configurar `VITE_API_BASE_URL`.

## Alcance implementado para revisión

La #6 entrega estructura, navegación y estilos mobile-first: portada pública,
rutas para las futuras funcionalidades del Sprint 1, pantallas informativas sin
datos y estructura administrativa preliminar. El equipo debe aceptar este alcance.

Autenticación (#11), registro (#12), administración de servicios (#9),
disponibilidad (#10), usuarios y roles (#13), consulta del catálogo (#14) y
reservas (#15) se implementan en sus tarjetas. La base no simula esas operaciones.

## Organización

- `layouts/`: estructura pública y administrativa.
- `components/navigation/`: menú público con versión móvil y enlaces activos.
- `components/ui/`: botones, encabezados, tarjetas y estados vacíos.
- `pages/`: portada, catálogos y detalles sin datos, secciones y 404.
- `hooks/usePageNavigation.js`: título, desplazamiento y foco al cambiar de ruta.
- `api/`: cliente HTTP para futuras integraciones.
- `styles/index.css`: tokens visuales y estilos mobile-first.

## Rutas

| Área | Rutas | Estado |
| --- | --- | --- |
| Inicio | `/` | Portada con accesos públicos |
| Catálogos | `/tratamientos`, `/packs` | Estado vacío |
| Detalles | `/tratamientos/:id`, `/packs/:id` | Información no disponible y regreso al catálogo |
| Información | `/nosotros`, `/contacto`, `/preguntas-frecuentes`, `/orientacion` | Estructura provisional |
| Acceso | `/ingresar`, `/registrarse` | Estructura provisional sin formularios |
| Reservas | `/reservar` | Estructura provisional accesible desde el pie |
| Administración | `/admin`, `/admin/servicios`, `/admin/agenda`, `/admin/usuarios` | Navegación preliminar sin operaciones ni datos |
| Ruta desconocida | Cualquier otra ruta pública o administrativa | 404 con regreso al inicio |

La administración se revisa entrando directamente a `/admin`. Todavía no tiene
autenticación ni autorización: la seguridad debe incorporarse antes de conectar
operaciones o datos administrativos reales.

## Diseño y accesibilidad

Lavanda y violeta, títulos serif en la portada y logo en `src/assets/logo.png`.
Los colores son aproximados y las fuentes son del sistema. La base comienza en
320 px, amplía columnas a 768 px y muestra la navegación pública en línea desde
1100 px. Los controles tienen una altura mínima de 44 px.

Incluye enlaces activos, foco visible, salto al contenido, cierre del menú al
navegar y con Escape, restauración del foco y título por ruta.
Fotografías, ilustraciones, contenido comercial definitivo y fidelidad completa
a Figma quedan para los incrementos visuales correspondientes. No se inventan
recursos ni datos de contacto.

## Verificación

```sh
npm run lint
npm run build
npm test
```

Pruebas de rutas directas, navegación pública y administrativa, títulos, foco,
menú móvil, estados sin datos y recuperación desde 404.

En producción, configurar el alojamiento para servir `index.html` en las rutas
de la SPA, sin interceptar `/api` ni recursos estáticos. Comprobar la recarga de
rutas internas en el alojamiento elegido; Vite lo soporta localmente.

Evidencia y revisión manual: [Validación de la issue #6](../pruebas/issue-6-validation.md).
