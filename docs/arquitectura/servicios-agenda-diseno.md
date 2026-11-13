# Ajuste visual de CU19 y CU20 — 02/11/2026

Referencia: exportaciones adjuntas de Figma, especialmente `Móvil (3).png`,
Flujo 03 · Servicios (Servicios, Editar servicio y Disponibilidad).

Se ajustaron las pantallas administrativas `/admin/servicios` y `/admin/agenda`:

- Encabezados compactos y tipografía sans serif como las pantallas operativas.
- Paneles lavanda con tarjetas blancas, bordes suaves y esquinas redondeadas.
- Datos de servicios en celdas y formularios sobre paneles diferenciados.
- Botones principales anchos y acciones apiladas en móvil.
- Listado de servicios y horario semanal en dos columnas en escritorio y una en móvil.
- Campos, foco, estados y confirmaciones con un estilo compartido para ambas pantallas.

El cambio conserva campos, etiquetas, operaciones, permisos, validaciones,
confirmaciones y contratos API. El único cambio de estructura JSX es un contenedor
visual alrededor de los días de atención. No se modificaron backend ni persistencia.
No se agregaron categoría, fotografía, descripción, selección de profesional o
vigencia: requieren una definición funcional independiente del ajuste visual.

Este ajuste adapta el lenguaje visual de los mockups al alcance funcional vigente;
no representa una reproducción exacta de todas sus pantallas o campos.

Validación: 67 pruebas frontend aprobadas, build correcto, ESLint sin errores con
la advertencia preexistente de Fast Refresh en `AuthContext.jsx`.
La revisión visual en navegador sigue pendiente: Browser falla al conectar.
