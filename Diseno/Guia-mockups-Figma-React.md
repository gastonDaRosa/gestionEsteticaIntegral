# Estética & Salud — Especificación de mockups

Propuesta para revisión con Leniza. Fecha: 10/09/2026. No implica aprobación de reglas comerciales ni implementación React.

## 1. Base y alcance

Referencia visual: opciones diseño.jpeg suministrada por Gastón. La imagen contiene dos alternativas, sin elección explícita. Se propone combinar la composición elegante de la opción 1 con tarjetas y navegación de la opción 2. Los precios, fotografías, logo y textos de esa imagen son referencias; deben sustituirse o validarse antes de publicar.

Base funcional: versión consolidada recuperada del chat «Proyecto Integrador»: N1–N7, RF01–RF30 y RNF01–RNF06. El chat define estos requisitos como preliminares. Los documentos anteriores sirven de antecedentes, no de instrucciones para este trabajo. Contrastar esta propuesta con la última versión del anteproyecto antes de cerrar la trazabilidad.

Núcleo prioritario: acceso, servicios, disponibilidad, reservas, pagos, cuponeras personales/regalo, agenda, trazabilidad y notificaciones. Prioridad media: información frecuente, orientación, atención personalizada e informes. Baja: historial de tratamientos y seguimiento. No diseñar una historia clínica completa.

## 2. Organización en Figma

Archivo propuesto: «Estética & Salud | UX UI | v1». Dentro del archivo, usar páginas para grandes áreas, secciones para flujos y frames para pantallas. Las carpetas locales y las carpetas del equipo no sustituyen esta organización interna.

| Página | Secciones |
|---|---|
| 00 · Inicio y decisiones | Portada, índice, alcance, referencia, supuestos, decisiones con Leniza |
| 01 · Wireframes | Navegación pública, reserva, cuponeras, operación administrativa |
| 02 · Design System | Fundamentos, componentes, patrones, estados, responsive |
| 03 · Público | Inicio, tratamientos, detalle, packs, nosotros/contacto, ayuda |
| 04 · Cliente | Acceso, reserva, pago, mis turnos, cambios, mis cuponeras, regalos |
| 05 · Administración | Agenda, pagos, servicios, disponibilidad, cuponeras, clientes, configuración, informes |
| 06 · Prototipo | Índice de recorridos y entradas de presentación |
| 07 · Entrega React | Correspondencia de componentes, rutas propuestas, comportamiento, assets, checklist |
| 99 · Archivo | Alternativas descartadas, con fecha y motivo |

Las pantallas fuente permanecen en Público, Cliente y Administración. Prototipo contiene el índice y enlaces a los recorridos; evitar copias divergentes de las pantallas aprobadas. Conectar dentro de cada página los flujos que se presentan, y usar enlaces para abrir los otros recorridos. No suponer que conexiones de prototipo atraviesan páginas.

Si el plan limita páginas: usar tres — «01 Fundamentos», «02 Público y Cliente», «03 Administración» — y convertir las divisiones anteriores en secciones. No dividir un mismo flujo entre archivos.

Nombres: `CLI / Reserva / 02 Fecha y hora / Desktop / Disponible`; `CLI / Reserva / 02 Fecha y hora / Mobile / Sin cupos`; `ADM / Pagos / Detalle / En revisión`. Identificadores cortos estables: PUB-01, CLI-01, ADM-01. Al lado de cada frame agregar RF, objetivo, entrada, acción principal, salida, estados y dudas. Desktop y Mobile son variantes de una pantalla, no requisitos distintos.

## 3. Dirección visual y medidas

Aspecto: bienestar, calma, orden y trato profesional. Fondos claros, mucho espacio, fotografías cálidas y naturales, detalles botánicos discretos. Reservar fotografías para el sitio público; la administración prioriza información legible.

| Token propuesto | Valor | Uso |
|---|---|---|
| color.brand.primary | #6750A4 | Botón principal, selección, enlaces |
| color.brand.hover | #523D89 | Hover del botón principal |
| color.brand.soft | #F0EBF8 | Selecciones suaves y fondos de sección |
| color.brand.decorative | #A99ACB | Ilustraciones y decoración |
| color.surface | #FFFFFF | Tarjetas y formularios |
| color.background | #FAF9FC | Fondo general |
| color.text.primary | #25233A | Títulos y contenido |
| color.text.secondary | #625D70 | Ayuda y metadatos |
| color.border | #DCD6E7 | Separación de superficies |
| color.input.border | #82788F | Límites de campos interactivos |
| color.success | #24644C | Confirmado, con texto e icono |
| color.warning | #805710 | Pendiente, con texto e icono |
| color.danger | #AC3047 | Error, rechazo o cancelación |

Tokens propuestos, no extraídos exactamente de la imagen. Validar los pares reales de texto/fondo antes de aprobar. El lavanda decorativo no se usa como texto pequeño sobre blanco.

Tipografía propuesta: Playfair Display para titulares editoriales de Inicio y Nosotros; Inter para interfaz, formularios, tablas y administración. Alternativa: Poppins para todos los títulos si Leniza prefiere la segunda opción. Evitar mezclar las cuatro familias de la imagen.

Escala desktop: hero 48/56, H1 32/40, H2 24/32, H3 20/28, cuerpo 16/24, secundario 14/20, metadatos 12/16. Mobile: hero 32/40 y H1 28/36; conservar cuerpo 16/24. Tamaños expresados como fuente/interlineado en px. Texto alineado a izquierda excepto mensajes finales breves.

Espaciado: 4, 8, 12, 16, 24, 32, 48, 64 y 96 px. Radios: 8 campos, 12 botones, 16 tarjetas, 24 banners. Borde 1 px. Sombra discreta: 0 4 20 rgba(37,35,58,.06). No usar sombra en cada fila de tabla.

Frames de diseño: desktop 1440 px, tablet 768 px y mobile 390 px; verificar también 360 px. Altura según contenido, con viewport de presentación 900 desktop y 844 mobile. Desktop público: máximo 1200 px centrado, 12 columnas y gutters 24 px. Tablet: 8 columnas, margen 24. Mobile: 4 columnas, margen 16 y gutter 16. Administración: sidebar 240 px, barra superior 72 px, contenido con padding 32 px. En mobile, menú desplegable y agenda diaria.

Header público 80 px desktop y 64 px mobile. Campos y botones principales 48 px de alto; zonas táctiles al menos 44×44 px como objetivo del proyecto. Tarjetas de tratamiento: imagen 4:3, nombre, duración, precio con moneda y CTA. Formularios: ancho máximo 640 px; reserva desktop: contenido + resumen de 320 px. En mobile, resumen compacto expandible y botón inferior sin tapar contenido ni teclado.

## 4. Inventario de pantallas públicas

| ID / pantalla | Composición y contenido | Acción / estados | Trazabilidad |
|---|---|---|---|
| PUB-01 Inicio | Logo; Inicio, Tratamientos, Packs, Nosotros, Contacto; Mi cuenta; hero «Tu bienestar, nuestra prioridad»; foto; categorías; tratamientos; packs; presentación de Leniza; footer | Reservar turno y ver tratamientos. Mobile: menú y hero apilado | RF05; propuesta editorial |
| PUB-02 Tratamientos | Título, búsqueda, categorías, tarjetas con duración y precio | Ver detalle; reservar. Cargando, sin coincidencias, error de catálogo | RF05 |
| PUB-03 Detalle | Foto, descripción aprobada, duración, importe, condiciones de reserva/cambios, preparación si la facilita Leniza | Elegir horario. Servicio desactivado: conservar explicación y volver al catálogo | RF02, RF04, RF05 |
| PUB-04 Packs | Tarjetas con sesiones, servicios incluidos, precio, vigencia y condiciones | Ver pack; comprar para mí/regalar. Oferta vacía | RF06, RF08 |
| PUB-05 Detalle de pack | Contenido, sesiones, vigencia, precio y restricciones; comparación con sesión individual solo si verificada | Comprar; acceso previo a finalizar | RF06, RF08 |
| PUB-06 Nosotros y contacto | Trayectoria y datos aprobados, horarios y dirección, formulario de consulta | Enviar consulta; validación, enviada, error. Canal a acordar | RF26; editorial |
| PUB-07 Ayuda | Preguntas agrupadas por turnos, pagos, cuponeras y cambios | Abrir respuesta; pedir atención | RF24 |
| PUB-08 Orientación | Selección de intereses generales y alternativas aprobadas | Ver tratamiento o consultar a Leniza. Sin recomendación disponible | RF25, RF26; media |

## 5. Inventario de cliente

| ID / pantalla | Contenido y distribución | Acciones y estados que deben dibujarse | RF |
|---|---|---|---|
| CLI-01 Acceso | Marca, explicación breve, mecanismo de identificación acordado, enlace de ayuda | Ingresar, error, acceso cancelado, sesión vencida; volver al paso de origen | 01 |
| CLI-02 Datos de contacto | Nombre y contacto estrictamente necesario; resumen de operación | Continuar, requeridos, formato incorrecto, guardando | 01,07,08 |
| CLI-03 Reserva: tratamiento | Indicador de pasos; servicios con duración y precio | Seleccionar; vacío; error | 05,07 |
| CLI-04 Reserva: fecha y hora | Calendario mensual + horarios, zona horaria local, duración; resumen fijo lateral | Elegir horario; seleccionado; día completo; horario tomado; cargando | 03,05,07,09 |
| CLI-05 Reserva: revisión y pago | Servicio/fecha/datos; total, seña si aplica, saldo; pasarela, transferencia o cuponera elegible | Confirmar e iniciar pago. Mostrar solo medios habilitados y condiciones concretas | 04,07,10,15 |
| CLI-06 Transferencia | Importe, referencia única, datos bancarios configurados, selector JPG/PNG/PDF, vista del adjunto | Enviar comprobante; archivo inválido, envío en curso, error, recibido/en revisión | 11 |
| CLI-07 Resultado | Icono + título + estado de reserva y de pago por separado; resumen y próximo paso | Confirmado, pago pendiente, rechazado, retención vencida, pago tardío a resolver | 09,10,12,16 |
| CLI-08 Mis turnos | Próximo turno destacado; pestañas próximos/anteriores; tarjetas con estado de reserva y pago | Ver detalle, completar pago. Vacío y fallo al cargar | 17 |
| CLI-09 Detalle de turno | Fecha, servicio, importe, pago, cuponera vinculada, condiciones y antecedentes | Reprogramar/cancelar cuando corresponda; acción bloqueada con motivo | 17,18 |
| CLI-10 Reprogramación | Horario actual, calendario nuevo, resumen antes/después | Confirmar cambio; conflicto conserva reserva original; éxito muestra nuevo horario | 18 |
| CLI-11 Cancelación | Resumen, consecuencias concretas para seña o sesión, confirmación explícita | Mantener turno / Cancelar turno; éxito, fuera de plazo, error | 18,20 |
| CLI-12 Mis cuponeras | Tarjetas con servicio, vencimiento y contadores total/reservadas/usadas/disponibles/vencidas | Ver movimientos; reservar sesión. Sin cuponeras, agotada, vencida | 14,15 |
| CLI-13 Detalle de cuponera | Titular, vigencia, saldo, movimientos con fecha/tipo/reserva asociada | Usar sesión; sin saldo; servicio incompatible; sesión ya reservada | 14,15,20 |
| CLI-14 Compra personal/regalo | Pack y precio; para mí / regalar; beneficiario y mensaje opcional solo si se valida | Revisar compra; datos incompletos; no habilitar cuponera sin pago | 08,10,11,13 |
| CLI-15 Resultado de compra | Compra y pago; titular; estado de emisión; instrucciones de entrega según mecanismo aprobado | Ver cuponera; pago pendiente; emisión pendiente; rechazo | 08,13,23 |
| CLI-16 Mis pagos y compras | Historial con fecha, referencia, concepto, importe y estado | Ver operación/comprobante. Vacío y error | 17 |
| CLI-17 Mi cuenta | Datos de contacto y preferencias acordadas | Guardar; cerrar sesión; validación | 01,23; patrón propuesto |

En reserva, usar cuatro etapas visibles: Tratamiento → Fecha y hora → Revisión y pago → Resultado. Los datos de contacto se solicitan dentro del flujo cuando falten, sin perder selección. Acceso antes de enviar la solicitud protegida. No fijar Google o contraseña hasta cerrar el mecanismo de autenticación.

## 6. Inventario de administración

| ID / pantalla | Contenido | Acciones / variantes | RF |
|---|---|---|---|
| ADM-01 Inicio operativo | Turnos de hoy, pagos por revisar, incidencias, accesos rápidos | Abrir agenda/revisión; sin actividad | 19,22,23 |
| ADM-02 Agenda | Día/semana; horario, duración, cliente, servicio y estado; filtros; leyenda textual | Nuevo turno, abrir detalle; bloqueos; superposición; mobile lista diaria | 03,19 |
| ADM-03 Detalle/alta de turno | Cliente, servicio, fecha, pago/cuponera, resultado, historial | Guardar, reprogramar, cancelar, realizado, no asistió; motivo y confirmación según acción | 07,18,19,20,22 |
| ADM-04 Pagos | Tabla con referencia, cliente, concepto, importe, medio, estado y antigüedad | Filtrar pendientes; abrir comprobante; vacío/error | 12,22 |
| ADM-05 Revisión de transferencia | Documento a izquierda; operación e importe a derecha; historial | Aprobar/rechazar con motivo; ya revisado; posible duplicado; horario vencido | 12,16 |
| ADM-06 Servicios | Tabla con nombre, precio, duración, publicación | Crear, editar, desactivar; reservas históricas se conservan | 02 |
| ADM-07 Editor de servicio | Datos, foto, precio, duración, condiciones, publicación | Guardar, previsualizar; errores por campo; cambios sin guardar | 02,04 |
| ADM-08 Disponibilidad | Horario semanal, fechas excepcionales, bloqueos | Añadir excepción; mostrar conflictos con turnos existentes | 03 |
| ADM-09 Tipos de packs | Listado y editor de servicios incluidos, sesiones, precio, vigencia | Publicar/desactivar; advertir que ventas anteriores mantienen condiciones | 06 |
| ADM-10 Cuponeras emitidas | Titular, origen, vigencia y saldos; filtros y búsqueda | Ver detalle; registrar venta presencial/migración | 13,14,22 |
| ADM-11 Alta/migración de cuponera | Cliente, tipo, origen, condiciones originales y saldo verificado | Revisar y registrar; detectar posible duplicado; verificación por Leniza | 13 |
| ADM-12 Detalle/ajuste de cuponera | Contadores, movimientos, reservas vinculadas | Ajustar con saldo anterior, nuevo y motivo obligatorio; no borrar movimientos | 14,20,21 |
| ADM-13 Clientes y detalle | Buscador, contacto, reservas, pagos, cuponeras y actividad | Consultar operaciones; estado sin historial | 22 |
| ADM-14 Condiciones comerciales | Medios, seña por servicio, plazos y políticas acordadas | Guardar con resumen del cambio; sin retroactividad | 04,09,18 |
| ADM-15 Notificaciones e incidencias | Evento, operación, canal, destinatario, entrega/fallo | Consultar detalle; reintento si se incluye en alcance | 23 |
| ADM-16 Indicadores e informes | Rango de fechas, filtros, reservas/ocupación/cancelaciones/cobros/packs; detalle tabular | Cambiar período, consultar detalle; sin datos. Exportación solo si se aprueba | 27,28; media |
| ADM-17 Ayuda y consultas | Editor FAQ y bandeja de consultas con estado | Publicar respuesta aprobada; registrar atención | 24,26; media |
| ADM-18 Historial y seguimiento | Tratamientos realizados y oportunidades de continuidad | Contacto autorizado; preferencias; sin crear turnos automáticamente | 29,30; baja |

## 7. Componentes y variantes

Usar Auto Layout para navegación, filas, columnas, tarjetas, formularios y paneles. Padding y gaps mediante variables; textos con altura automática. Iconos como SVG editables, fotografías como assets reemplazables. Componentes principales en Design System e instancias en pantallas.

| Componente Figma / React | Propiedades y variantes |
|---|---|
| Button | primary, secondary, ghost, danger; default, hover, pressed, focus, disabled, loading; icono opcional; 40/48 px |
| TextField / TextArea | label visible, ayuda, requerido; empty, filled, focus, error, disabled, readOnly |
| Select / Checkbox / Radio | selected, unselected, focus, error, disabled |
| StatusBadge | dominio reserva/pago/cuponera; texto+icono+color |
| ServiceCard / PackCard | imagen, nombre, duración/sesiones, precio, CTA; unavailable |
| Calendar / TimeSlot | disponible, seleccionado, ocupado, pasado, bloqueado; estado de carga |
| Stepper | completo, actual, pendiente; versión compacta mobile |
| BookingSummary | desktop lateral/mobile expandible; seña, total, saldo; cuponera aplicada |
| PaymentMethodCard | disponible, seleccionado, no habilitado |
| FileUpload | vacío, arrastrando, cargando, adjunto, inválido, error |
| CouponBalance | totales, reservadas, utilizadas, disponibles y vencidas |
| DataTable / DataCard | encabezado, orden, filtros, paginación; loading, empty, error |
| Modal / Drawer | información, confirmación, formulario; desktop/mobile |
| Alert / Toast / EmptyState / Skeleton | success, info, warning, error; siguiente acción clara |
| PublicHeader / AdminSidebar / AccountNav | activo, menú abierto, mobile; rol |

Componentes de dominio reciben datos y emiten acciones; no mezclar en Button reglas de pago o cuponeras. El diseño no exige Code Connect para poder implementar React.

## 8. Estados y reglas visibles

Reserva y pago son dominios separados: una reserva puede estar pendiente y su pago en revisión. Recibir un comprobante no confirma ninguno. Cuponera pendiente de emisión no habilita sesiones. Reservar sesión no implica consumirla definitivamente.

Todos los listados: carga, éxito, vacío inicial, sin resultados de filtros y error con reintento. Formularios: edición, error por campo, guardando, error del servidor, éxito y cambios sin guardar. Páginas protegidas: sesión vencida y acceso denegado. Incluir página no encontrada.

Casos críticos para dibujar: horario tomado durante el pago; retención vencida; pago aprobado tarde; doble clic; proveedor sin respuesta; comprobante rechazado; intento sobre operación ya resuelta; saldo insuficiente; cuponera vencida; cambio de horario fallido; cancelación fuera de condiciones. En fallos de red de un pago mostrar «Estamos verificando el estado» y consulta de operación antes de invitar a pagar de nuevo.

Microcopy: «Comprobante recibido. Tu pago está en revisión»; «Este horario ya no está disponible. Elegí otro»; «Tu turno está confirmado» solo con confirmación válida; «Cancelar el turno no implica un reintegro automático». Mostrar importe y consecuencias reales antes de confirmar cancelación, sin inventar penalizaciones.

## 9. Prototipo para Leniza

1. Reserva por pasarela: Inicio → tratamiento → acceso/datos → fecha/hora → revisión → pago simulado → confirmado → mis turnos.
2. Transferencia: revisión → instrucciones → adjunto → en revisión; recorrido administrativo aparte para aprobar → resultado cliente confirmado.
3. Cambios: mis turnos → detalle → reprogramar → revisión antes/después → éxito; alternativa de cancelación con consecuencias.
4. Pack/regalo: catálogo → detalle → titular/beneficiario → pago → resultado → cuponera emitida. El comprador no ve actividad del beneficiario.
5. Uso de cuponera: mis cuponeras → detalle → servicio/horario → aplicar sesión → turno; administración registra atención y movimiento.
6. Operación administrativa: agenda → detalle → realizado/no asistió; pagos → revisión; cuponeras → migración/ajuste con motivo.
7. Casos alternativos: sin horarios, rechazo de comprobante, retención vencida, cuponera sin saldo y error de conexión.

Usar datos ficticios explícitos. Las pantallas del proveedor de pagos se representan como transición externa; no pedir datos de tarjeta en una pantalla inventada del negocio. Conectar botones, volver, cierre de modal, menús y caminos de error. Transiciones cortas de 150–200 ms; no depender de animación para comprender el estado.

## 10. Accesibilidad y responsive como criterios de diseño

Objetivos propuestos: contraste de texto normal 4.5:1 y texto grande 3:1; estados no comunicados solo por color; foco visible; etiquetas persistentes; errores junto al campo con explicación; orden de teclado lógico; foco contenido/restaurado en diálogos durante implementación. No afirmar conformidad solo por el mockup.

Mobile: 1 columna en formularios, 1–2 tarjetas según legibilidad, filtros en panel, agenda diaria, tabla convertida a tarjetas cuando no requiera comparación tabular. Desktop: tablas completas y resumen lateral. No reducir toda la interfaz proporcionalmente. Probar nombres largos, montos grandes y texto ampliado. Las fechas y precios deben tener formato consistente, moneda UYU explícita cuando corresponda y horarios de Uruguay.

## 11. Entrega para React

Estructura propuesta; no crea todavía una aplicación ni fija librerías/versiones:

```text
src/
  app/                 # rutas, providers, layouts y acceso
  assets/              # logo, iconos, fotografías aprobadas
  styles/              # tokens.css, tipografía y estilos globales
  components/
    ui/                # Button, Input, Modal, Badge, Table
    layout/            # PublicLayout, AccountLayout, AdminLayout
  features/
    auth/
    catalog/
    bookings/
    payments/
    coupons/
    customers/
    availability/
    notifications/
    reports/
    content/
  lib/                 # cliente API y utilidades compartidas
```

Dentro de cada feature: pages/, components/, api/, types/ y hooks/ cuando se necesiten. La vista administrativa y cliente reutilizan lógica de dominio; el servidor valida acceso, importes, disponibilidad y transiciones. Ocultar un botón en React no constituye seguridad.

Rutas orientativas: `/`, `/tratamientos`, `/tratamientos/:id`, `/packs`, `/packs/:id`, `/reservar`, `/mis-turnos`, `/mis-turnos/:id`, `/mis-cuponeras`, `/mis-cuponeras/:id`, `/mis-pagos`, `/cuenta`; `/admin/agenda`, `/admin/pagos`, `/admin/servicios`, `/admin/disponibilidad`, `/admin/packs`, `/admin/cuponeras`, `/admin/clientes`, `/admin/configuracion`, `/admin/reportes`. Pasos del flujo y filtros deben conservarse cuando sea seguro volver o actualizar.

Por pantalla entregar: ID y RF, frame desktop/mobile, componentes/variantes, medidas, reglas responsive, contenido definitivo, estados, acción y destino, datos requeridos, validación, condiciones de permisos y criterios de aceptación. Exportar logo/iconos como SVG y fotos optimizadas; no exportar botones como imágenes. Conservar una sola definición de tokens y trasladarla a CSS.

## 12. Decisiones pendientes con Leniza

Elegir variante visual y validar logo/fotos/copy; confirmar catálogo, duración y precios; definir seña, medios y plazos por servicio; decidir si efectivo habilita reserva; anticipación y límite de cambios; efecto de cancelación/inasistencia sobre señas y sesiones; composición/vigencia de packs; mecanismo de identificación del beneficiario; reglas de cambio/transferencia; migración del cuaderno; canales de notificación; definiciones de informes; autenticación.

No usar «24 horas», importes de la imagen o una política de reintegros como valores definitivos. Si se necesitan en una demostración, rotularlos en anotaciones como datos de ejemplo.

## 13. Criterio de terminado del diseño

Cada RF alto tiene pantalla o comportamiento trazado; flujos principales y fallos críticos conectados; componentes reutilizables; ninguna pantalla se aprueba con textos cortados; desktop y mobile revisados; estados de reserva/pago/cuponera separados; reglas pendientes visibles; revisión de Leniza registrada con fecha, comentario y estado. Los RNF de integridad, respaldo y rendimiento requieren validación técnica adicional y no se resuelven dibujando pantallas.

## Referencias de organización

- https://help.figma.com/hc/en-us/articles/360038511293-Create-and-manage-pages
- https://help.figma.com/hc/en-us/articles/9771500257687-Organize-your-canvas-with-sections
- https://www.figma.com/best-practices/components-styles-and-shared-libraries/
