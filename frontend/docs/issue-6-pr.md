# Título propuesto

feat(frontend): crear la base React, navegación y estilos mobile-first (#6)

# Descripción propuesta

La aplicación necesita una estructura compartida para incorporar las funciones
del Sprint 1. Este cambio incorpora navegación pública y administrativa, portada,
componentes reutilizables y estilos mobile-first. Las rutas de acceso, catálogo,
reservas y administración muestran estados informativos hasta implementar sus
respectivas tarjetas, sin simular operaciones ni mostrar datos ficticios.

El menú público puede cerrarse al navegar o con Escape. Los cambios de ruta
actualizan el título, el desplazamiento y el foco. Las rutas inexistentes
permiten regresar al inicio.

Validación: ESLint y build correctos; 18 tests de rutas y navegación correctos.
Revisión visual en móvil y escritorio realizada en su navegador y aprobada por
la responsable. Ver `frontend/docs/issue-6-validation.md`.

La navegación administrativa es preliminar y aún no incorpora autenticación ni
autorización. Las operaciones reales dependen de las tarjetas funcionales.

Relacionado con #6. Destino de este PR: `dev`. `main` conserva las versiones estables.

Pendiente de revisión por al menos otro integrante del equipo y aceptación del
alcance antes de cerrar la issue. Antes del merge se debe verificar el
funcionamiento, las pruebas y la ausencia de conflictos. Los conflictos se
resuelven en `feature/6-frontend-base`; la rama se elimina después de integrarla.
