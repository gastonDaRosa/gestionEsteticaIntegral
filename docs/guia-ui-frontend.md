# Guía de interfaz del frontend (Estética & Salud)

Última actualización: noviembre de 2026
Dónde vive: `docs/guia-ui-frontend.md` en el repo.

Esta guía explica cómo agregar o cambiar una pantalla, botón, formulario, modal, texto o estilo en `frontend/`. La escribimos para cualquiera que toque la interfaz: desarrolladoras y desarrolladores del equipo (incluso si recién empiezan), tutores que revisan el trabajo y herramientas de IA. Leela ANTES de tocar código.

Todo lo que dice salió de leer el código del proyecto. Cuando el código no deja clara una decisión, el texto dice "(ver decisión pendiente N)" y la pregunta está en la sección 13. Mientras no se resuelva, seguí la propuesta que figura ahí.

Los comandos se corren desde la carpeta `frontend/`. Donde Windows (PowerShell) difiere de Linux/macOS, la guía muestra las dos versiones.

## Resumen en 1 minuto

- El proyecto tiene dos zonas de interfaz: el **sitio de clientas** (clases CSS con prefijo `client-`) y el **panel** del personal (prefijo `admin-`). No mezcles sus estilos ni sus componentes.
- Antes de crear algo, **buscá si ya existe**: hay un `Dialog` (modal), `TabList` (pestañas), `Toast` (aviso), `StatusBadge` (estado), `useApi` (cargar datos) y más (sección 1.4).
- Copiá la estructura de una **pantalla parecida** (lista en la sección 14). No inventes una nueva.
- Las **reglas de negocio** van en archivos `.js` puros con test, no dentro del JSX (sección 2.3).
- Colores, radios y tipografía salen de las **variables de `styles/index.css`**. No escribas colores sueltos.
- Diseñá primero para el **celular (390 px de ancho)** y después para la PC. Todo lo tocable mide al menos 44 px.
- Todo texto va en **español de Uruguay con voseo** ("Elegí", "Tenés"). Las fechas usan `utils/dates.js` (24 h, hora de Uruguay) y el dinero `utils/money.js`.
- Nunca muestres un código interno ni un UUID: usá la referencia corta de la reserva (`bookingReference`).
- Toda pantalla resuelve **cargando, vacío y error con "Reintentar"**. Los errores se muestran en el lugar donde pasaron.
- El frontend **solo decide qué se muestra**. La seguridad real está en el backend. No toques el backend sin que te lo pidan.
- Antes de dar algo por terminado: tests, lint, tipos y build en verde (sección 10) y el checklist de la sección 12.

## Glosario

Términos que aparecen en la guía. Si alguno no lo conocés, empezá por acá.

| Término | Qué quiere decir, en criollo |
| --- | --- |
| **Token de diseño** | Una variable CSS con nombre (por ejemplo `--color-primary`) que guarda un valor de diseño. Si cambia el valor en un solo lugar, cambia en toda la app. Están en `styles/index.css`. |
| **Baseline / "widely available"** | Etiqueta que indica desde cuándo una función web anda en todos los navegadores importantes. "Widely available" significa que ya es segura de usar en producción. |
| **Mejora progresiva** | Usar algo nuevo del navegador de modo que, si el navegador no lo conoce, la pantalla siga funcionando igual (solo se ve un poco más simple). |
| **PWA** | Una página web que se puede instalar como app en el celular. Nuestro frontend lo es (instalable, con aviso "sin conexión"). |
| **Service worker** | Un programa que el navegador deja corriendo en segundo plano para una PWA. Guarda en memoria los archivos de la app (HTML, JS, CSS), pero NUNCA las respuestas de `/api`, porque tienen datos personales. |
| **API / endpoint** | La API es el servicio del backend al que el frontend le pide datos. Un endpoint es una dirección concreta de esa API, por ejemplo `/api/v1/bookings/mine`. |
| **Backend / frontend** | El backend es el servidor (Java, Spring Boot) que guarda los datos y valida los permisos. El frontend es lo que se ve en el navegador (React). |
| **ProblemDetail** | El formato estándar en que el backend devuelve los errores: un JSON con `status`, `detail` (el mensaje en español) y a veces un `code` (un código de negocio) y `errors` (errores por campo). |
| **403 / 409 / 401** | Códigos HTTP de error. 401: no hay sesión o venció. 403: hay sesión pero no tenés permiso. 409: conflicto, el dato cambió mientras trabajabas (por ejemplo, otra persona ocupó el horario). |
| **Rol y permiso** | El rol dice quién sos (`CUSTOMER`, `COLLABORATOR`, `ADMIN`). Los permisos son extras de la colaboradora (`MANAGE_SERVICES`, `MANAGE_AGENDA`). |
| **`role` (atributo HTML)** | Una etiqueta que le dice a los lectores de pantalla qué es un elemento (`role="alert"`, `role="status"`, `role="tab"`). Si ya existe una etiqueta HTML para eso (`<button>`, `<nav>`), usá esa. |
| **`aria-label`** | Un texto invisible que le pone nombre a un control que no tiene texto visible (por ejemplo un botón con solo un ícono). |
| **`aria-live`** | Marca una zona de la pantalla para que el lector de pantalla anuncie en voz alta cuando su contenido cambia. `polite` espera a que termine de hablar; `role="alert"` interrumpe. |
| **Nombre accesible** | El nombre con el que un lector de pantalla (y los tests) identifican un control. Sale del texto visible, del `<label>` o de `aria-label`. |
| **Lector de pantalla** | Software que lee la pantalla en voz alta, usado por personas ciegas o con baja visión. |
| **`:user-invalid`** | Un estado de CSS que marca un campo como inválido solo después de que la persona lo tocó o intentó enviar el formulario (y no apenas se abre). |
| **Sheet / hoja inferior** | Un modal que sube desde abajo y ocupa el ancho del celular. En PC el mismo modal se muestra centrado. |
| **Modal** | Una ventana que se abre encima de la pantalla y bloquea lo de atrás hasta que la cerrás. Acá se hace con la etiqueta nativa `<dialog>`. |
| **Toast** | Un aviso corto que aparece unos segundos ("Turno aprobado") y se va solo. |
| **Badge / chip** | Una etiqueta chica con texto y color, que muestra un estado ("Pendiente") o un número (el contador de Pendientes). |
| **Dirty ("sucio")** | Que el formulario tiene cambios sin guardar. Sirve para avisar antes de descartar. |
| **Mock** | Una versión falsa de algo (por ejemplo, de la API) que se usa en los tests para no depender del servidor real. |
| **`AbortSignal` / `AbortController`** | Una forma de cancelar un pedido a la API que ya no hace falta (por ejemplo, porque la persona cambió de pantalla). |
| **`Promise.allSettled`** | Espera a que terminen varios pedidos y devuelve el resultado de cada uno, aunque alguno haya fallado. Con `Promise.all`, si uno falla, falla todo. |
| **Hook** | Una función de React cuyo nombre empieza con `use` (`useApi`, `useNow`). Reúne lógica reutilizable de un componente. |
| **Lazy / chunk** | `React.lazy` hace que una parte de la app se descargue recién cuando hace falta. Cada parte descargable es un "chunk" (trozo). El panel va en trozos aparte para que las clientas no lo descarguen. |
| **jsdom** | Un navegador simulado que usan los tests. No dibuja nada y no implementa todo (por eso `test/setup.js` simula el `<dialog>`). |
| **JSDoc / `@ts-check`** | Comentarios con tipos (`/** @param {string} id */`) que el editor y `tsc` usan para detectar errores sin pasar a TypeScript. `// @ts-check` al inicio de un archivo activa esa revisión. |
| **Safe area** | La zona del celular que no tapan el notch ni la barra de gestos. Se respeta con `env(safe-area-inset-bottom)`. |
| **Ley 18.331** | La ley uruguaya de protección de datos personales. Obliga a mostrar y guardar solo los datos necesarios. |
| **CU (caso de uso)** | Una funcionalidad descripta en el análisis del proyecto, con número (por ejemplo, `CU14` aparece en `CancelBookingDialog.jsx` y `CU15` en `RescheduleBookingDialog.jsx`). Aparece en comentarios del código. |
| **Turno / reserva** | En la guía se usan casi como sinónimos: la cita de una clienta. Cada reserva se identifica con un código corto (`bookingReference`). |
| **CI** | La verificación automática que corre en GitHub en cada cambio (lint, tipos, tests y build). Si falla, el cambio no se puede integrar. |
| **PR (pull request)** | El pedido para integrar una rama a `dev`. Lo abre la persona responsable del cambio. |
| **Backdrop** | El fondo oscuro que queda detrás de un modal. |

## Índice

0. [Cómo usar esta guía y reglas de oro](#0-cómo-usar-esta-guía-y-reglas-de-oro)
1. [Antes de empezar](#1-antes-de-empezar)
2. [Estructura, ubicación y nombres](#2-estructura-ubicación-y-nombres)
3. [Diseño visual](#3-diseño-visual)
4. [Patrones de interacción](#4-patrones-de-interacción)
5. [Formularios](#5-formularios)
6. [Accesibilidad](#6-accesibilidad)
7. [Textos](#7-textos)
8. [Datos y API](#8-datos-y-api)
9. [Compatibilidad de navegadores y dependencias](#9-compatibilidad-de-navegadores-y-dependencias)
10. [Tests y verificación](#10-tests-y-verificación)
11. [Git](#11-git)
12. [Checklist final](#12-checklist-final)
13. [Decisiones pendientes del equipo](#13-decisiones-pendientes-del-equipo)
14. [Anexo: mapa rápido de archivos](#14-anexo-mapa-rápido-de-archivos)

---

## 0. Cómo usar esta guía y reglas de oro

Orden de trabajo recomendado: sección 1 (entender y buscar), 2 a 9 mientras escribís, 10 para verificar, 11 para guardar el trabajo y 12 como control final.

Reglas de oro (si te quedás con cinco cosas, que sean estas):

1. **Leé antes de escribir.** Abrí al menos una pantalla "hermana" (la más parecida a la que vas a hacer) y copiá su estructura, no la inventes. Las pantallas de referencia están en la sección 14.
2. **Reusá antes de crear.** Hay un `Dialog`, un `TabList`, un `FilterChips`, un `Toast`, un `StatusBadge`, un `DayStrip`, un `SlotPicker`, un `useApi`... Si necesitás algo parecido, usalo (sección 1.4).
3. **El sitio de clientas y el panel son dos zonas.** No comparten nombres de clase (`client-` y `admin-`), y un test lo vigila (sección 2.5).
4. **Las reglas de negocio no van en el JSX.** Van en módulos `.js` puros con test (sección 2.3).
5. **El frontend solo decide qué se muestra.** Quien manda es la API (sección 1.2 y 8.6). El backend no se toca si no te lo piden de forma explícita. Motivo: la seguridad real vive en el servidor.

### Si sos una IA

1. Leé esta guía completa antes de escribir código. Después abrí una pantalla parecida a la que te piden.
2. No toques el backend (`backend/`) si no te lo pidieron de forma explícita. Si falta un dato o endpoint, decilo y no lo inventes.
3. No hagas commits, no cambies de rama y no abras PR salvo que te lo pidan. Si te piden commitear, seguí la sección 11.
4. Si algo no está claro (un permiso, un texto, una decisión de diseño), preguntá. Si no podés preguntar, elegí la opción más prudente y avisá qué elegiste.

---

## 1. Antes de empezar

### 1.1 Para qué perfil es la pantalla

La app tiene cuatro situaciones de uso. Definí cuál(es) afecta tu cambio ANTES de escribir nada:

| Perfil | Cómo se detecta en el front | Qué ve | Layout |
| --- | --- | --- | --- |
| Visitante (sin sesión) | `isAuthenticated === false` en `useAuth()` | Inicio, Tratamientos, ingreso, registro, detalle de tratamiento, reservar (pide ingresar) | `features/site/PublicLayout.jsx`, estilos `client.css` |
| `CUSTOMER` (clienta) | `role === 'CUSTOMER'` | Sitio + "Mi cuenta": Inicio (`/mi-cuenta`), Mis turnos, detalle "Tu turno", reprogramar, Mi perfil. Barra inferior en el celular | `PublicLayout` + `ClientBottomNav` |
| `COLLABORATOR` (profesional) | `role === 'COLLABORATOR'` y `permissions` | Panel `/admin` reducido: Hoy, Mis turnos, Pendientes (solo efectivo), Mis horarios. Con permiso `MANAGE_SERVICES` ve Servicios; con `MANAGE_AGENDA` ve Horarios del centro | `features/admin/AdminLayout.jsx`, estilos `admin-*.css` |
| `ADMIN` (la administradora) | `role === 'ADMIN'` | Panel completo | igual que el anterior |

Datos reales para no equivocarte:

- `useAuth()` (en `auth/AuthContext.jsx`) devuelve `isAuthenticated`, `role`, `permissions` (arreglo, puede ser vacío), `profile`, `startSession`, `endSession`. El rol sale de `profile.role` y, si falta, del token (`auth/tokenRole.js`).
- El personal (ADMIN y COLLABORATOR) también entra al sitio de clientas. En el sitio, "Mis turnos" son las reservas propias aun para el personal (comentario en `siteLinks.js`). El `Header` agrega el enlace "Panel de administrador" o "Panel del colaborador" para el personal.
- Las pantallas del panel se piensan para usarse en el celular entre turno y turno. Lo cotidiano tiene que resolverse en pocos toques. Motivo: la administradora atiende a una clienta y consulta el panel de pie.
- Si tu cambio toca algo que ve más de un perfil, probalo con cada uno (sección 10).

### 1.2 Qué endpoint existe y con qué permisos

Antes de diseñar la pantalla confirmá que el dato o la acción existen en el backend:

1. Buscá el método en `frontend/src/api/*.js` (ya hay un archivo por área: `bookingsApi.js`, `bookingCancellationApi.js`, `catalogApi.js`, `servicesApi.js`, `professionalsApi.js`, `agendaApi.js`, `usersApi.js`, `paymentConditionsApi.js`, `paymentProcessingApi.js`, `authApi.js`, `profileApi.js`). Si ya existe, usalo.
2. Si no existe, buscá el controller en `backend/src/main/java/com/gestionesteticaintegral/**/**Controller.java` y leé el `@PreAuthorize` de la clase y del método. Además mirá `shared/config/SecurityConfig.java`, que tiene reglas por ruta (por ejemplo, `GET /api/v1/admin/services` admite `ROLE_ADMIN`, `MANAGE_SERVICES` o `MANAGE_AGENDA`).
3. Todas las rutas cuelgan de `/api/v1` (`API_BASE_URL` en `api/httpClient.js`). Los errores llegan como `ProblemDetail` con `detail` y, a veces, `code` y `errors` por campo.

Resumen de permisos que se puede verificar hoy en los controllers (releelo si tu cambio depende de él, puede haber cambiado):

| Área | Quién puede | Fuente |
| --- | --- | --- |
| Catálogo público (`/catalog/public/**`), `GET /bookings/preview`, `/auth/**` | Cualquiera | `SecurityConfig` |
| Reservas propias (`/bookings/**`: crear, `mine`, cancelar, reprogramar, subir comprobante, Mercado Pago) | Usuario autenticado | `BookingController`, `MercadoPagoCheckoutController` (sin `@PreAuthorize`, rige `anyRequest().authenticated()`) |
| Turnos del personal (`/staff/bookings/**`: listar, aprobar efectivo, rechazar, cancelar, reprogramar) | `ADMIN` y `COLLABORATOR`; algún método solo `ADMIN` (aprobar sin anticipo) | `StaffBookingController` |
| Transferencias y comprobantes (`/admin/transfers/**`), pagos (`/admin/payment-settings`, `/admin/mercado-pago/**`), incidentes (`/admin/payment-incidents`), devoluciones (`/admin/booking-refunds`), condiciones de pago por servicio | Solo `ADMIN` | controllers respectivos |
| Servicios (`/admin/services`) | `ADMIN` o `MANAGE_SERVICES` (el detalle también `MANAGE_AGENDA`) | `AdminServiceController` |
| Horarios del centro (`/admin/agenda`) | Leer: `ADMIN`/`COLLABORATOR`; guardar: `ADMIN` o `MANAGE_AGENDA` | `AdminAgendaController`, `SecurityConfig` |
| Profesionales (`/admin/professionals`) | Leer, horarios y modo de disponibilidad de un servicio: `ADMIN`/`COLLABORATOR`; crear la ficha, asignar y quitar servicios: solo `ADMIN` | `AdminProfessionalController` |
| Usuarios y roles (`/admin/users`) | Solo `ADMIN` | `AdminUsersController` |
| Perfil (`/users/me`) | Autenticado; hoy solo `GET` | `ProfileController` |

Reglas:

- **No toques el backend** (controllers, DTO, migraciones) si no te lo pidieron de forma explícita. El frontend y el backend los trabajan por separado, y un cambio de contrato afecta a todo el equipo. Si tu pantalla necesita un dato o endpoint que no existe, no lo inventes: construí lo que sí se puede, dejalo anotado y avisá. Ejemplos ya detectados: el teléfono de la clienta en el DTO de turnos del personal, las filas de "Hoy" clicables y la edición de perfil (`PUT /users/me`, que hoy no existe).
- Los tipos de los DTO están escritos como JSDoc en `api/types.js`. Si agregás un endpoint, agregá o ajustá el tipo ahí y empezá el archivo de `api/` con `// @ts-check`.
- **Los permisos del front solo deciden qué se muestra.** Un `if (role === 'ADMIN')` esconde un botón; no protege nada. Aun así, hay que esconderlo (no mostrar botones que van a fallar con 403) y manejar el 403 si llega (sección 8.5).

### 1.3 Dónde va en la navegación

**Panel (`/admin`).** El menú sale de `features/admin/adminNavigation.js`, función `adminNavigation(role, permissions)`, que devuelve dos grupos:

- `daily` ("Día a día"): lo que se usa todos los días. En el celular va COMPLETO en la barra inferior (`admin-bottom-nav`, que es una grilla de 4 columnas: los 3 de `daily` más "Más"). Hoy son Hoy, Agenda (o "Mis turnos" para la colaboradora) y Pendientes, este último con contador (`badge: true`).
- `settings` ("Ajustes"): lo que se configura de vez en cuando. En PC va en la barra lateral bajo "Ajustes"; en el celular se abre desde "Más", que es una hoja inferior (`MoreSheet` en `AdminLayout.jsx`, construida sobre `Dialog`).

Consecuencias para tu cambio:

- No agregues un cuarto ítem a `daily`: la barra inferior tiene 4 columnas fijas (`grid-template-columns: repeat(4, ...)` en `admin-panel.css`) y ya está llena con "Más". Lo nuevo, por defecto, va en `settings` (ver decisión pendiente 6).
- El menú es distinto por rol. La colaboradora ve "Mis turnos" y "Mis horarios"; los nombres de la pantalla y del menú tienen que coincidir (regla del equipo: títulos iguales al menú). Si cambiás un nombre en el menú, cambiá el `PageHeading` y los tests que lo buscan.
- Hay dos pantallas parecidas que ya se confundieron: "Agenda" (`/admin/turnos`, los turnos) y "Horarios" (`/admin/agenda`, la configuración; "Horarios del centro" para la colaboradora). No reuses esas palabras para otra cosa.
- Pendientes tiene pestañas y se enlaza con `?ver=PAYMENTS` o `?ver=REFUNDS` (ver `AdminHomePage.jsx` y `AdminPendingPage.jsx`). Si una pantalla nueva necesita abrir una pestaña, usá el mismo patrón de parámetro.
- Una ruta nueva del panel se registra en `App.jsx` dentro de `<Route path="admin" ...>` y su página se carga con `React.lazy` como las demás (`const AdminXPage = lazy(() => import(...))`). Así quien reserva no descarga el panel, y `vite.config.js` excluye de la precaché del PWA los archivos `Admin*` (`globIgnores: ['**/Admin*']`). Por eso las páginas del panel nuevas tienen que llamarse `Admin<Algo>Page.jsx` (ver decisión pendiente 15; los archivos auxiliares: los componentes del panel van en `features/admin/components/` y no tienen el prefijo; viven en el mismo chunk que la página que los importa).
- `AdminLayout` solo exige sesión y rol ADMIN o COLLABORATOR. La restricción fina (permisos) la hace cada página en su `export default`, con el patrón "contenedor que decide y contenido que consulta": `AdminServicesPage.jsx` y `AdminAgendaPage.jsx` devuelven un `PageHeading title="Acceso restringido"` si no corresponde, y recién después renderizan el componente que llama a la API (por eso el test comprueba que `listServices` NO se llamó). Copiá ese patrón.
- Si el menú cambia, actualizá `auth/AdminAccess.test.jsx`, que verifica qué enlaces ve cada rol.

**Sitio de clientas.** Los enlaces salen de `features/site/navigation/siteLinks.js`:

- `visitorLinks` (visitantes y pie de página): hoy Inicio y Tratamientos.
- `clientLinks` (barra inferior de la clienta y menú): Inicio, Tratamientos, Mis turnos, Perfil. La barra inferior del sitio (`ClientBottomNav`) es una grilla de 4 columnas y solo existe en el celular (`max-width: 759px`) y solo con sesión.
- Las secciones que todavía no tienen contenido (packs, cuponeras, preguntas frecuentes, orientación, nosotros) existen como rutas pero NO se muestran en la navegación hasta que estén listas ("se habilitan agregándolas acá", dice el comentario de `siteLinks.js`). No publiques menús a pantallas con "próximamente".
- Las rutas de la cuenta se protegen en `App.jsx` con `isAuthenticated ? <Page/> : <Navigate to="/ingresar" replace />`. Si agregás una ruta de cuenta, sumala también a la expresión regular de `PublicLayout.jsx` (`client-account-page`) para que el pie institucional se oculte en el celular como en las demás.
- Si la pantalla exige sesión y es parte de la reserva, mirá `auth/bookingReturnPath.js` (el `returnTo` que usa el ingreso para devolver a la clienta a donde estaba).

### 1.4 Buscar primero un componente existente

Tabla de "necesito X, uso Y". Si lo que necesitás no está acá, buscá con `Grep` en `src/` antes de crear:

| Necesito | Uso | Dónde | Notas |
| --- | --- | --- | --- |
| Botón o enlace con estilo de la app | `Button` (`variant`: `primary`, `secondary`, `danger`, `ghost`; `to` para navegar, `href` para externo) | `components/ui/Button.jsx` | `danger` y `ghost` solo tienen estilo bajo `.admin-shell`; en el sitio el rojo es `client-danger-button` (dentro de `.client-dialog`) o `text-button--danger` |
| Título de página | `PageHeading title description` | `components/ui/PageHeading.jsx` | Siempre; es el `h1` y su texto se usa de título de la pestaña |
| Ícono | `Icon name size` | `components/ui/Icon.jsx` | Nombres: `home calendar inbox menu close chevronLeft chevronRight plus clock sparkle person card shield file external logout copy check search share upload chat calendarPlus bookings alert`. Para uno nuevo, agregá el trazo a `PATHS` (24x24, trazo 2) |
| Estado vacío | `EmptyState title` + hijos | `components/ui/EmptyState.jsx` | En el panel hay también `.admin-empty` (párrafo simple) |
| Tarjeta informativa | `InfoCard` | `components/ui/InfoCard.jsx` | Sitio |
| Ayuda breve "i" | `InfoTip label` | `components/ui/InfoTip.jsx` | Se muestra al enfocar o pasar el mouse; flota sin mover el contenido |
| Chips excluyentes en el sitio | `ChoiceChips` | `components/ui/ChoiceChips.jsx` | `client-chips`, usa `aria-pressed` |
| Barra fija con acción principal (sitio) | `StickyActionBar` | `components/ui/StickyActionBar.jsx` | Con `aria-live="polite"` en el resumen |
| Límite de errores | `ErrorBoundary` | `components/ui/ErrorBoundary.jsx` | Ya envuelve `App` y cada layout; no hace falta repetirlo |
| Modal del panel | `Dialog` | `features/admin/components/Dialog.jsx` | Sección 4.2 |
| Confirmación (sí/no) del panel | `useConfirm` + `ConfirmDialog` | `features/admin/useConfirm.js` | Reemplaza `window.confirm()`; sección 4.4 |
| Modal del sitio | `BookingDialog` | `features/booking/components/BookingDialog.jsx` | Para confirmar cancelar o reprogramar; ver 4.3 |
| Pestañas | `TabList` | `features/admin/components/TabList.jsx` | Sección 4.5 |
| Filtros de selección única (panel) | `FilterChips` | `features/admin/components/FilterChips.jsx` | |
| Aviso de éxito (panel) | `Toast` | `features/admin/components/Toast.jsx` | Sección 4.7 |
| Estado como etiqueta (panel) | `StatusBadge tone` | `features/admin/components/StatusBadge.jsx` | `tone`: `success`, `warning`, `danger`, `neutral`, `info` |
| Estado de reserva (sitio) | `StatusChip booking` | `features/booking/components/StatusChip.jsx` | Texto y color salen de `booking/bookingStatus.js` |
| Aviso al salir sin guardar | `LeaveGuardDialog dirty` | `features/admin/components/LeaveGuardDialog.jsx` + `hooks/useLeaveGuard.js` | Sección 4.6 |
| Elegir día y hora | `DayStrip` + `SlotPicker` + `useDaysAvailability` | `features/catalog/components/`, `features/booking/hooks/` | Los usan reservar, reprogramar (clienta) y reprogramar (panel) |
| Ver un comprobante | `TransferProofDialog`, `TransferProofPreview`, `useTransferProofFile` | `features/admin/components/`, `components/proofs/` | |
| Dato con botón "Copiar" | `CopyField` | `features/booking/components/CopyField.jsx` | Maneja el caso sin permiso de portapapeles |
| Subir un archivo | `ProofUpload` | `features/booking/components/ProofUpload.jsx` | Zona grande para tocar desde el celular |
| Campo de formulario con error (sitio/auth) | `FormField` | `features/auth/components/FormField.jsx` | |
| Cargar datos de la API | `useApi` | `hooks/useApi.js` | Sección 8.1 |
| Foco y título al cambiar de ruta | `usePageNavigation` | `hooks/usePageNavigation.js` | Ya está en los dos layouts |
| Cuenta regresiva | `useNow` + `remainingTime` | `hooks/useNow.js`, `utils/remainingTime.js` | |
| Fechas y horas | `utils/dates.js` | | Sección 7.4 |
| Dinero | `formatMoney`, `formatMoneyShort` | `utils/money.js` | Sección 7.5 |
| Buscar sin tildes | `normalizeSearch` | `utils/text.js` | Hoy `AdminUsersPage.jsx` tiene una copia local (`normalize`) |
| Estado de una reserva (texto, color, pago) | `bookingStatus.js` | `features/booking/bookingStatus.js` | Única tabla de estados; no crees otra |
| Reglas de reserva de la clienta | `bookingState.js` | `features/booking/bookingState.js` | `availableActions`, `needsClientAction`, `paymentSummary`, `bookingReference`... |
| Reglas del panel sobre turnos | `bookingUtils.js` | `features/admin/bookingUtils.js` | `needsAction`, `deadlineLabel`, `paymentLabel`... |
| Reglas de profesionales | `professionalAvailability.js` | `features/admin/professionalAvailability.js` | Modos de disponibilidad con nombres de uso diario |
| Contador de Pendientes | `usePendingCount` | `features/admin/usePendingCount.js` | Lo usa `AdminLayout`; se actualiza vía `refreshPending` |
| Enlace a WhatsApp | `whatsappLink(message)` | `config/contact.js` | Devuelve `null` si falta `VITE_CONTACT_WHATSAPP`: manejá ese caso |
| Agregar al calendario | `utils/calendar.js` | | |

### 1.5 Mirar el contexto previo

- Leé la pantalla hermana y sus tests (`*.test.jsx` al lado).
- Leé el historial de Git de tu rama (`git log --oneline -30`): los commits recientes muestran qué decisiones de diseño se tomaron y por qué (por ejemplo, los que agregaron el aviso al salir sin guardar o pasaron los modales y las pestañas a patrones web actuales).
- Si el cambio altera una pantalla existente, respetá el criterio de diseño del proyecto: agrupar por tarea, una sola ficha del turno en todos lados, la acción principal primero y "cancelar" nunca primero, un solo botón primario por estado, plazos como fecha concreta y no como regla. Motivo: la persona que usa el panel tiene que reconocer la misma ficha y los mismos botones en cada pantalla.

---

## 2. Estructura, ubicación y nombres

### 2.1 Dónde va cada archivo

Del `src/README.md` y del árbol real:

```
src/
  App.jsx, main.jsx            Rutas y arranque.
  features/<zona>/             Una carpeta por funcionalidad.
    pages/                     Una página por ruta (<Nombre>Page.jsx).
    components/                Piezas de esa funcionalidad.
    hooks/                     Hooks de esa funcionalidad (useMyBookings, useDaysAvailability...).
    <reglas>.js                Reglas puras con test al lado (bookingState.js, paymentOptions.js...).
  api/                         Una función por llamada a la API + types.js (JSDoc).
  auth/                        Sesión (AuthContext) usada por todas las zonas.
  components/ui/               Piezas visuales compartidas por sitio y panel.
  components/pwa/, proofs/     PWA y vista previa de comprobantes.
  hooks/                       Hooks genéricos.
  utils/, config/              Fechas, dinero, textos, contacto.
  styles/                      CSS por zona.
  test/                        setup.js y datos de prueba.
```

Zonas existentes: `site`, `catalog`, `booking`, `account`, `auth`, `admin`.

Reglas del README (más lo que se ve en el código):

- **Lo nuevo va en la carpeta de su funcionalidad.** Una pantalla de cuponeras iría en `features/vouchers/`.
- Una funcionalidad puede importar de `api/`, `auth/`, `components/`, `hooks/` y `utils/`. Importar de OTRA funcionalidad se permite para reglas de negocio compartidas (el panel importa `features/booking/bookingStatus.js` y `bookingState.js`; el panel de reprogramación importa `DayStrip` y `SlotPicker` de `features/catalog`). Para piezas visuales nuevas que usen las dos zonas, lo correcto es moverlas a `components/ui/` (ya se hizo con `Icon`).
- Los tests van al lado del archivo que prueban (`Dialog.jsx` y `Dialog.test.jsx`).
- Los imports llevan la extensión (`.jsx`, `.js`) y son relativos.

### 2.2 Nombres

- Componentes y páginas: PascalCase, un componente por archivo (`BookingListItem.jsx`). Páginas: `<Nombre>Page.jsx` (`MyBookingsPage.jsx`, `AdminPendingPage.jsx`). ESLint exige `react/jsx-pascal-case`.
- Hooks: `useAlgo.js` en minúscula inicial (`useLeaveGuard.js`). Si un hook no tiene JSX, es `.js`.
- Funciones y variables en camelCase (ESLint `camelcase` avisa). Constantes de configuración o tablas en MAYÚSCULAS (`REJECT_REASONS`, `DAYS_PER_PAGE`).
- Nombres de código en inglés (`bookingReference`, `needsAction`) y textos para la persona en español. Los comentarios y JSDoc se escriben en español (así está todo el repo).
- Un `.js` que exporta funciones junto con componentes dispara la advertencia `react-refresh/only-export-components` (hoy la única está en `AuthContext.jsx`). No agregues más: separá las funciones en un `.js` aparte.
- No hay `prop-types` (`react/prop-types: off`). Documentá las props con JSDoc cuando no sean obvias, como hace `TransferProofDialog.jsx`.
- Formato: hay un `.prettierrc` (comillas simples, 2 espacios, `printWidth` 100) y un script `npm run format`, pero no corre en CI y el código existente no está uniforme (ver decisión pendiente 10). Respetá el estilo del archivo que editás y NO formatees archivos enteros: ensuciás el diff.

### 2.3 Módulos puros vs componentes

- Toda regla de negocio o de presentación que se pueda escribir sin React va en un `.js` puro, con su test: estados de reserva (`bookingStatus.js`), qué acciones corresponden (`bookingState.js#availableActions`), opciones de pago (`paymentOptions.js`), horarios (`availability.js`), nombres y resúmenes de disponibilidad (`professionalAvailability.js`), si una reserva necesita aprobación (`bookingUtils.js#needsAction`).
- Los componentes y páginas arman la pantalla: piden datos, guardan estado de interfaz y llaman a esas reglas.
- **Una sola fuente de verdad por concepto.** El contador del menú, la lista de Pendientes, "Hoy" y el Historial usan la misma `needsAction`. Si necesitás la misma condición en otro lugar, importala; no la copies. (Hoy hay copias sueltas de la condición en `StaffPendingBookings.jsx`; no las repliques.)
- Los archivos de `api/` y las reglas puras se chequean con TypeScript vía JSDoc: `jsconfig.json` incluye `src/api`, `src/features/booking`, `src/utils` y `src/hooks/useApi.js`, y solo revisa archivos que empiezan con `// @ts-check`. Si agregás un archivo de `api/` o una regla pura en esas carpetas, empezalo con `// @ts-check` y tipalo con JSDoc (varios archivos viejos de `api/`, como `servicesApi.js` y `agendaApi.js`, no lo tienen: no lo tomes como ejemplo).

### 2.4 Qué NO hacer en la estructura

- No crees una segunda tabla de estados de reserva ni otro formateador de fechas o dinero (sección 7).
- No importes componentes de `features/admin/` desde el sitio de clientas (el CSS que necesitan vive en `admin-panel.css`, que solo se carga al entrar al panel). Si necesitás la pieza en el sitio, movela a `components/ui/` con estilos propios.
- No agregues carpetas por tipo (`/modals`, `/forms`). Se organiza por funcionalidad.

### 2.5 Estilos: archivos, prefijos y qué se carga cuándo

| Archivo | Se importa desde | Alcance |
| --- | --- | --- |
| `styles/index.css` | `main.jsx` | Tokens (`:root`), reset, `.button`, cabecera y pie del sitio, `.container`, `.page-section`, PWA, `.info-tip`, `.mono` |
| `styles/account.css`, `auth.css` | `main.jsx` | Menú de cuenta, formularios de ingreso y registro |
| `styles/client.css` | `PublicLayout.jsx` (no es lazy: queda en el bundle principal) | Sitio de clientas: tokens `--status-*`, barra inferior, tarjetas, avisos `.notice`, modal `.client-dialog`, etc. Incluye `.visually-hidden` |
| `styles/admin-panel.css` | `AdminLayout.jsx` (lazy) | Panel: shell, barra inferior, tarjetas, formularios, `Dialog`, `.save-bar`, `Toast`, `StatusBadge`, `.sr-only` |
| `admin-services.css`, `admin-agenda.css`, `admin-professionals.css`, `admin-catalog.css` | La página correspondiente (lazy) | Cosas específicas de cada pantalla del panel |
| `styles/schedule-picker.css` | `DayStrip.jsx` y `SlotPicker.jsx` | Tira de días y horarios, compartidos |
| `styles/booking.css` | `AdminBookingsPage.jsx`, `AdminTransferProofsPage.jsx` | Estilos heredados de la lista de turnos |

Reglas:

1. **Prefijos.** Las clases NUEVAS del sitio llevan prefijo `client-`; las del panel, `admin-`. El CSS del panel queda cargado si el personal vuelve al sitio, así que una clase repetida en `client.css` y en un `admin-*.css` se pisaría. `styles/zones.test.js` lo vigila: compara las clases de primer nivel de `client.css` contra todos los `admin-*.css` y falla si coinciden.
2. Ojo con los límites de ese test: solo mira `client.css` contra `admin-*.css`. No mira `index.css`, `account.css`, `auth.css`, `booking.css` ni `schedule-picker.css`, y existen clases heredadas sin prefijo en cada zona (en el panel: `.status-badge`, `.filter-chip`, `.icon-button`, `.save-bar`, `.segmented`, `.stepper`, `.sr-only`; en el sitio: `.notice`, `.status-chip`, `.text-button`, `.chip-link`, `.section-label`). No las tomes como permiso: las clases nuevas siempre llevan prefijo.
3. Dos utilidades de texto para lectores de pantalla, una por zona: en el panel `sr-only` (`admin-panel.css`), en el sitio `visually-hidden` (`client.css`). No uses `visually-hidden` en una pantalla del panel ni `sr-only` en una del sitio sin comprobar que la clase esté cargada: `sr-only` no existe en el sitio hasta que se visita el panel.
4. Una regla del panel que modifica algo global se acota con `.admin-shell` (por ejemplo `.admin-shell .button--danger`), igual que las que ya existen. Así no cambia el sitio.
5. Las reglas de una pantalla nueva del panel van en un `admin-<pantalla>.css` importado por la página, o en `admin-panel.css` si es un componente compartido del panel. Las de una pantalla nueva del sitio, en `client.css` (con `client-`).
6. Los modales del panel y del sitio son distintos (`admin-dialog` y `client-dialog`) por esta misma separación.
7. Preferí CSS plano con las variables existentes. No hay CSS-in-JS, Tailwind ni librerías de UI, y no se agregan sin consultar (sección 9).

---

## 3. Diseño visual

### 3.1 Tokens

Todos los colores, radios y sombras comunes salen de `:root` en `styles/index.css`. Usá la variable; no escribas el valor.

| Token | Valor | Uso |
| --- | --- | --- |
| `--color-bg` | `#faf9fc` | Fondo de página |
| `--color-surface` | `#ffffff` | Tarjetas, listas, modales |
| `--color-primary`, `--color-primary-hover` | `#6750a4`, `#523d89` | Acción primaria, enlaces, selección |
| `--color-primary-light`, `--color-primary-container` | `#f0eaf8`, `#e8def8` | Fondos suaves, estado activo del menú, chips |
| `--color-panel`, `--color-panel-contrast`, `--color-panel-muted` | `#39265f`, `#f3ecff`, `#ede4ff` | Barra superior y lateral del panel, Toast |
| `--color-text`, `--color-muted` | `#29263e`, `#686278` | Texto principal y secundario |
| `--color-border`, `--color-divider` | `#e4ddef`, `#f0ebf6` | Bordes y separadores |
| `--color-error`, `-text`, `-bg` | `#b3261e`, `#8c1d18`, `#fdecea` | Errores y acciones destructivas |
| `--color-success`, `-text`, `-bg` | `#2e8b57`, `#1f6b3a`, `#e6f3ea` | Éxito, confirmado |
| `--color-warning`, `-text`, `-bg` | `#b07a1a`, `#7a4b00`, `#fff1d6` | Atención, falta algo |
| `--color-neutral-bg` | `#f1f0f3` | Cerrado, vencido, neutro |
| `--color-special`, `-strong`, `-bg` | malva | Jornada Especial (solo eso) |
| `--color-backdrop` | `rgba(28,20,48,.5)` | Fondo de modales |
| `--radius`, `--radius-control` | `1rem`, `0.65rem` | Tarjetas y controles (inputs, botones) |
| `--shadow-card`, `--shadow-overlay` | | Tarjeta; capa flotante |
| `--font-display` | Georgia, serif | Títulos |
| (sin variable) cuerpo | Arial, Helvetica, sans-serif | Todo lo demás |
| `--status-action-*`, `--status-waiting-*`, `--status-ok-*`, `--status-closed-*` | en `client.css` | Colores de los estados de reserva en el sitio |
| `--client-gap`, `--bottom-nav-height` | en `client.css` | Separación entre bloques del sitio; alto de la barra inferior (64 px solo con sesión en el celular) |

Reglas:

- **Texto sobre fondo de color: usá el par `-text` con su `-bg`** (`--color-warning-text` sobre `--color-warning-bg`). Son los pares pensados para contraste; no uses `--color-warning` o `--color-success` como color de texto de lectura.
- Hay valores hex sueltos en el CSS heredado (por ejemplo `#4a4658` en `.status-badge--neutral`, `#fffaf0` en `.client-row--urgent`). No los copies para cosas nuevas. Si falta un color, pedí agregar un token (ver decisión pendiente 7).
- No existe modo oscuro (no hay `prefers-color-scheme` ni `color-scheme` en el código). No lo agregues "de paso" en una pantalla.
- Un color nunca es la única señal (sección 6.5).

### 3.2 Tipografía

- Cuerpo: Arial, `line-height: 1.5`. Títulos de página (`h1`) y títulos de modal: `var(--font-display)` (Georgia). En el panel esto lo aplica `.admin-shell .page-heading h1`, en el sitio `.site-shell .page-heading h1`. Por eso **todo `h1` de página debe salir de `PageHeading`**, no de un `<h1>` suelto: con uno suelto pierde la letra de títulos. (Hay un `<h1>` suelto en `AdminAgendaPage.jsx` para "Acceso restringido" y en `BookingDetailsPage.jsx` dentro de `.detail-header`, que tiene su propio estilo; no lo imites sin leer su CSS.)
- Una página tiene un solo `h1`. `usePageNavigation` usa el texto del primer `h1` dentro de `<main>` como título de la pestaña (`<h1> | Leniza Acuña`) y mueve el foco a `<main>` al cambiar de ruta. Sin `h1`, la pestaña queda como "Estética & Salud | Leniza Acuña".
- Títulos de sección: `h2` (y `h3` dentro de listas de tarjetas). No saltees niveles.
- Tamaños usados (rem): texto de apoyo 0.8 a 0.9; cuerpo 0.9375 a 1; títulos de sección 1.05 a 1.25; `h1` con `clamp()`. Las etiquetas pequeñas en mayúscula (`.section-label`, `.today-next__label`, `.admin-nav__title`) usan 0.7 a 0.75rem, `font-weight: 700` y `letter-spacing: 0.08em` con `text-transform: uppercase`. Evitá tamaños menores a 0.7rem.
- Números que se comparan (horas, referencias, importes en listas): `.mono` o `font-variant-numeric: tabular-nums` (`.slot` ya lo hace).

### 3.3 Espaciado, radios, tarjetas y sombras

- No hay tokens de espaciado. Se usa una escala en `rem` repetida en todo el CSS: 0.25, 0.35, 0.5, 0.75, 1, 1.25, 1.5, 2 rem. Elegí de esa escala; no inventes valores raros.
- Separación entre bloques de una página: en el panel, `.admin-page { display: grid; gap: 1.25rem }`; en el sitio, `.client-page { display: grid; gap: var(--client-gap) }` (1rem en el celular, 1.25rem desde 760 px, con ancho máximo de 720 px; `client-page--wide` hasta 1120 px en pantallas de dos columnas).
- Radios: tarjetas y listas `var(--radius)`; controles (inputs, botones) `var(--radius-control)`; chips y etiquetas `999px`; modales `1.25rem` (hoja inferior en celular: `1.5rem 1.5rem 0 0`).
- Tarjeta del panel: `.admin-card` (borde `--color-border`, `--radius`, fondo `--color-surface`, `--shadow-card`). Lista con filas: `.admin-list` + `.admin-list__row` (alto mínimo 56 px). Tarjeta de turno pendiente: `.pending-card`. Resumen clave-valor: `.admin-summary` (`dl`). Aviso con ícono: `.admin-callout` (+ `--error`, `--warning`).
- Tarjeta del sitio: `.detail-card`, `.service-row`, `.booking-row`, `.client-payment-summary`, `.next-booking`. Avisos: `.notice` (+ `--error`, `--warning`, `--success`).
- Una tarjeta, un asunto: en Pendientes cada turno es una tarjeta con título (la clienta), una línea de contexto, el estado/plazo como `StatusBadge`, y los botones abajo. Copiá esa jerarquía.

### 3.4 Estados: StatusBadge y StatusChip

- **El texto siempre acompaña al color.** `StatusBadge` pinta un punto y el texto; el color solo refuerza (comentario en el componente). Nunca muestres un estado solo con un círculo de color.
- Panel: `<StatusBadge tone="warning">Vence en 2 h</StatusBadge>` con `tone` en `success | warning | danger | neutral | info`.
- Sitio: `<StatusChip booking={booking} />` usa `bookingTone(booking)` (`action | waiting | ok | closed`) y `statusLabel(booking)`.
- El texto y el color de un estado de RESERVA salen de la tabla `STATUSES` de `features/booking/bookingStatus.js` (`[título, descripción, color en el sitio, color en el panel]`). Si el backend agrega un estado, se suma una fila ahí y todas las pantallas lo muestran igual. No hagas `if (status === 'CONFIRMED') return 'Confirmado'` en un componente: llamá `statusLabel`, `statusTone`, `bookingTone` o `bookingStatusInfo`. Los casos que dependen del pago (aprobado pero turno pendiente, pago rechazado) ya están resueltos en `statusRow`.
- Para estados de otras cosas (servicio publicado/borrador, acceso de usuario, comprobante) el panel arma el mapa local, como `statusTones` en `AdminServicesPage.jsx`: `{ DRAFT: 'warning', PUBLISHED: 'success', INACTIVE: 'neutral' }`.
- Criterio de color (el que ya usa la app): ámbar = falta algo o vence pronto; violeta = esperando a la estética; verde = confirmado o realizado; gris = vencido, cancelado o cerrado; rojo = rechazado, cancelado por la estética o error.

### 3.5 Celular primero (390 px) y PC

- Diseñá y probá primero a **390 px de ancho** (iPhone) y después en PC (1280 px). Muchas clientas usan iPhone con Safari (sección 9).
- Breakpoints realmente usados (hay varios; no agregues uno nuevo si alguno sirve):
  - Panel: `1000px` separa celular/tableta (barra inferior, `Más`) de PC (barra lateral de 248 px). La Agenda pasa a vista semanal a `1100px`. Los modales pasan de hoja inferior a diálogo centrado a `640px` (`max-width: 639px` es "celular").
  - Sitio: `759px`/`760px` (barra inferior solo en celular), `960px` (pantallas de reserva en dos columnas), `720px` (acciones en fila).
  - Cabecera pública: menú hamburguesa hasta `999px`, enlaces en línea desde `1000px`.
- Estructura por defecto: una columna en celular, sin columnas laterales. En PC, solo las pantallas de reserva y detalle usan dos columnas (`split-layout`, `detail-grid`).
- **Sin scroll horizontal.** Todo contenedor de grilla o flex lleva `min-width: 0` donde haya texto largo; el texto largo usa `overflow-wrap: anywhere` (como `.pending-card__header h2`). Los botones de una fila pueden envolver (`flex-wrap`) en vez de desbordar. Probá nombres largos y montos grandes. Una fila que SÍ hace scroll horizontal a propósito (`.client-chips` con `overflow-x: auto`) es la excepción documentada.
- `viewport-fit=cover` está activo en `index.html`: el contenido puede quedar bajo la barra del iPhone. Todo elemento fijo abajo suma `env(safe-area-inset-bottom)` (`.admin-bottom-nav`, `.client-bottom-nav`, `.save-bar--floating`, `.admin-toast-region`, `.pwa-update`, los pies de modal). Hacé lo mismo con cualquier elemento fijo o pegajoso que agregues, y a los laterales con `env(safe-area-inset-left/right)` cuando corresponda (la barra del sitio ya lo hace).
- **Barra inferior.** Reserva espacio para que no tape contenido: `.admin-main` tiene `padding-bottom: 6.5rem`; en el sitio con sesión, `.has-bottom-nav` define `--bottom-nav-height: 64px` y el pie y las pantallas de cuenta le suman ese alto. Los elementos flotantes se ubican por encima: barra de guardado y Toast a `bottom: calc(5.5rem + env(safe-area-inset-bottom))` en el celular y `1rem`/`1.5rem` desde 1000 px; el aviso de actualización del PWA a `6rem`. Si agregás algo fijo abajo, usá esos mismos desplazamientos y fijate que no choque con el Toast ni con la barra de guardado.
- **Objetivos táctiles de 44 px.** Todo botón, enlace o control tocable mide al menos 44 x 44 px (`min-height: 44px`; `.icon-button` es 44x44). Los campos tienen `min-height: 44px` (en modales 48 px). Para un control visualmente más chico (un ícono), ampliá el área de toque con `padding`, no con el ícono. Hay excepciones heredadas (chips de filtro 40 px, `.segmented` 38 px, la X de los modales 36 px, paginador de la tira de días 40 px): no las uses de excusa; en lo nuevo, 44 px (ver decisión pendiente 4).
- Separación entre objetivos táctiles de al menos 0.5rem.
- Acciones: en el celular, la acción principal ocupa el ancho (los botones de pie de modal se apilan con la principal arriba, 48 px de alto; en el sitio `.client-primary-actions .button { width: 100% }` hasta 720 px). En PC los botones se alinean a la derecha y con ancho propio.
- Imágenes del sitio (logo, miniaturas): con `width` y `height` explícitos para no mover el diseño (`<img ... width="40" height="40">` en el panel).

### 3.6 Movimiento, alto contraste y otras preferencias

- **Movimiento reducido.** Toda animación nueva se desactiva con `@media (prefers-reduced-motion: reduce)`, como `.admin-toast`, `.admin-dialog[open]` e `.info-tip__bubble`. Animaciones cortas (150 a 220 ms).
- **Colores forzados / alto contraste.** No hay `@media (forced-colors)` en el código; se resuelve con criterio: lo seleccionado se marca con algo más que fondo (la pestaña elegida lleva una línea `::after` con `currentColor`; los campos inválidos usan `outline`, que se mantiene en alto contraste; el foco usa `outline`). Seguí esa idea: nunca marques un estado solo con `background` o `box-shadow`, porque desaparecen en modo de alto contraste.
- **Foco visible.** `:focus-visible { outline: 3px solid var(--color-primary); outline-offset: 4px }` es global. No hagas `outline: none` sin reemplazo. Sobre fondos oscuros (barra del panel, lateral) el foco es blanco (`.admin-sidebar :focus-visible`). Si tu elemento está sobre fondo violeta oscuro, ajustá el color de foco como ahí.

### 3.7 Estructura de una página nueva

Sitio de clientas (de `MyBookingsPage.jsx`):

```jsx
return <section className="container page-section client-page">
  <PageHeading title="Mis turnos" description="Tus reservas y lo que falta para confirmarlas." />
  {error && <div className="notice notice--error" role="alert"><p>{error}</p>
    <Button variant="secondary" onClick={reload}>Reintentar</Button></div>}
  {!error && bookings === null && <p role="status">Cargando tus turnos…</p>}
  {bookings?.length === 0 && <EmptyState title="Todavía no tenés reservas">...</EmptyState>}
  ...
</section>;
```

Panel (de `AdminPendingPage.jsx`):

```jsx
return (
  <section className="admin-page" aria-busy={items === null}>
    <PageHeading title="Pendientes" description="Todo lo que espera una decisión tuya. ..." />
    ...
    <Toast message={notice} onDismiss={() => setNotice('')} />
  </section>
);
```

Notas:

- La página NO renderiza `<main>`: lo pone el layout (`PublicLayout` y `StaffShell` ya tienen `<main id="main-content" tabIndex={-1}>`, envuelto en `ErrorBoundary`). No agregues otro `<main>` ni otro "Saltar al contenido".
- En el panel el contenido se limita a 1180 px (`.admin-main > * { max-width: 1180px }`).
- `aria-busy` en la sección mientras carga es un patrón usado (`AdminPendingPage`, `AdminHomePage`, `AdminAgendaPage`).

---

## 4. Patrones de interacción

### 4.1 Cuándo usar un modal y cuándo no

Criterio de diseño del panel y del código:

- **Sí modal:** acciones irreversibles o que notifican a la clienta (rechazar, cancelar, aprobar, reprogramar desde el panel); editar un objeto chico (una franja horaria, un día, un servicio, un usuario); ver un archivo (comprobante); elegir entre pocas opciones (el menú "Más" del celular); confirmar descartar o salir sin guardar.
- **No modal:** formularios largos de configuración que se editan "en el lugar" (Pagos, Horarios): usan secciones con tarjetas y barra de guardado; listas y su filtrado; información que la persona quiere leer mientras mira otra cosa; avisos de éxito (Toast).
- Un formulario largo en modal se hace `variant="fullscreen"` en el celular (Servicio, Usuario). Si el formulario tiene más de unos pocos campos y no es "crear/editar un objeto", pensá si no es una página.
- Nunca apiles modales. La única excepción existente es la confirmación "¿Descartar los cambios?", que vive DENTRO del `Dialog` (un `role="alertdialog"` interno).
- No uses `window.confirm()`, `alert()` ni `prompt()`: no hay ninguno en el código (hay un `ConfirmDialog` justamente para reemplazarlos).

### 4.2 El Dialog del panel (`features/admin/components/Dialog.jsx`)

Es un `<dialog>` nativo abierto con `showModal()`: deja el resto de la página inerte, mantiene el foco adentro, Escape dispara `cancel`, y al cerrarse el foco vuelve al control que lo abrió. Se monta cuando se abre y se desmonta al cerrar (renderizalo condicionalmente: `{dialog && <Dialog ...>}`).

Props:

| Prop | Qué hace |
| --- | --- |
| `title` | Obligatorio. Es el `h2` y el nombre accesible (`aria-labelledby`). Fuente de títulos: `var(--font-display)` |
| `description` | Texto breve bajo el título (`aria-describedby`). En `fullscreen` del celular se oculta |
| `onClose` | Obligatorio. Se llama al cerrar con la X, Escape, tocar el fondo o un elemento con `data-dialog-dismiss` |
| `children`, `footer` | Cuerpo y pie. `footer` puede ser un fragmento de botones |
| `busy` | Mientras `true` no se puede cerrar (ni X, ni Escape, ni fondo). Úsalo mientras se guarda |
| `size` | `md` (28 rem, por defecto) o `lg` (44 rem) |
| `variant` | `sheet` (por defecto): hoja inferior en el celular. `fullscreen`: pantalla completa en el celular, con la X a la izquierda y el pie fijo |
| `mobileClose` | `false` oculta la X en el celular cuando la hoja ya tiene su botón "Volver"/"Cancelar" |
| `footerLayout` | `stack` (por defecto): botones apilados con la principal arriba. `split`: lado a lado, el principal más ancho |
| `dirty` | Si es `true`, cerrar (X, Escape, fondo o `data-dialog-dismiss`) pide confirmar "¿Descartar los cambios?" con "Seguir editando" (foco inicial) y "Descartar" |
| `tone` | Agrega la clase `admin-dialog--<tone>`, pero no hay CSS para ningún tono: no lo uses (ver decisión pendiente 9) |

Atributos de marcado que el `Dialog` entiende:

- `data-autofocus`: el primer elemento con este atributo recibe el foco al abrir. Regla: poné el foco en la opción SEGURA (el botón "Volver" en las confirmaciones destructivas) o en el primer campo del formulario. Mirá cómo lo usan los modales existentes.
- `data-dialog-dismiss`: un botón con este atributo cierra el modal pasando por la misma lógica de `dirty`/`busy` (por ejemplo "Volver" o "Cancelar").

Ejemplos reales:

Confirmación simple (`ApproveBookingDialog.jsx`):

```jsx
<Dialog title={`¿Aprobar el turno de ${item.clientName}?`}
  description={`${item.serviceName} · ${formatLongDate(item.startsAt)} · ${formatTime(item.startsAt)}`}
  onClose={onClose} busy={busy} mobileClose={false}
  footer={<>
    <Button variant="secondary" onClick={onClose} disabled={busy}>Volver</Button>
    <Button onClick={onConfirm} disabled={busy}>{busy ? 'Aprobando…' : 'Aprobar turno'}</Button>
  </>}>
  ...
  {error && <p role="alert" className="admin-alert">{error}</p>}
</Dialog>
```

Formulario dentro del modal con el botón de enviar en el pie (`StaffBookingCancellationDialog.jsx`): el `<form>` lleva un `id` (de `useId()`) y el botón del `footer` usa `type="submit" form={formId}`. Alternativa usada en `RejectDialog` (`AdminPendingPage.jsx`): el `<form className="admin-dialog__body">` contiene sus propios botones en un `div.admin-dialog__footer.admin-dialog__footer--split`. Cualquiera de las dos sirve; elegí la que ya usa la pantalla hermana.

Reglas de uso:

- **El error de una acción hecha desde un modal se muestra DENTRO del modal abierto**, con `role="alert"`, no detrás en la página. Mirá `ApproveBookingDialog` (`error` como prop) y `RejectDialog` (`actionError` desde la página). El modal no se cierra si falló.
- Mientras guarda: `busy`, botones deshabilitados y texto del botón en gerundio ("Aprobando…", "Cancelando…", "Guardando…").
- Si el modal tiene campos que el usuario puede haber tocado, pasá `dirty`. El `dirty` de un formulario "se tocó algo" alcanza (como `onChange={() => setDirty(true)}` en el formulario del servicio).
- Un modal que muestra datos para leer (comprobante) usa `size="lg"` y solo un botón de acción en el pie.
- Dentro de un `Dialog`, los estilos de pantallas viejas (`agenda-page`, `service-form`) están neutralizados con reglas `.admin-dialog ...` en `admin-panel.css`. Si metés un formulario viejo en un modal y se ve raro, ahí está el motivo.
- Los pies de modal no usan `Button` con `type="submit"` por defecto: `Button` renderiza `type="button"` salvo que se lo pases (`<Button type="submit">`).
- El `backdrop` tiene `overflow: hidden` y `overscroll-behavior: contain` para que deslizar sobre el fondo no mueva la página; el cierre al tocar el fondo exige que el puntero se haya apretado y soltado sobre el fondo (`hooks/useBackdropDismiss.js`), para que seleccionar texto dentro de un campo y soltar afuera no cierre el modal. Si hacés un modal propio, usá ese hook (no `event.target === dialog` a secas).

### 4.3 Modal del sitio de clientas (`BookingDialog`)

El sitio tiene su propio modal chico (`features/booking/components/BookingDialog.jsx`, clase `client-dialog`), también sobre `<dialog>` nativo, con `useBackdropDismiss`, foco inicial en `[data-autofocus]` y foco de vuelta al abrir. Recibe `title`, `subject`, `busy`, `onClose` y una función hija `children(requestClose)`.

Patrón de los dos que existen (`CancelBookingDialog.jsx`, `RescheduleBookingDialog.jsx`):

- Título como pregunta: "¿Cancelar tu turno?", "¿Cambiar tu turno?".
- `subject`: qué turno ("Depilación, lunes 16 de noviembre · 10:00").
- Lista de consecuencias en lenguaje llano (`cancellationConsequences`, `rescheduleConsequences` de `bookingState.js`).
- Error en `role="alert"` dentro del modal.
- Botones: primero la salida segura "Volver" con `data-autofocus`, después la acción con texto concreto ("Sí, cancelar turno", "Sí, cambiar turno") y gerundio al ocupar ("Cancelando…").
- Cerrarlo de cualquier forma NO llama a la API.

Antes de crear un modal nuevo en el sitio, fijate si alcanza con `BookingDialog`. Si necesitás un tercer tipo, pensá en extraer un `Dialog` común a `components/ui/` (ver decisión pendiente 1). El `src/README.md` menciona un "Dialog del sitio" en `components/ui/` que hoy no existe.

### 4.4 Confirmaciones

Pedí confirmación explícita cuando la acción:

- No se puede deshacer (rechazar un comprobante, cancelar una reserva, deshabilitar un usuario, quitar un servicio de una profesional), o
- Notifica o afecta a la clienta (cancelar, reprogramar, rechazar), o
- Cobra, libera un horario o modifica dinero.

Cómo:

- En el panel, para un sí/no genérico: `useConfirm()` (`features/admin/useConfirm.js`).

```jsx
const [confirm, confirmDialog] = useConfirm();
// ...
if (!(await confirm({ title, message, confirmLabel, danger: true }))) return;
// ...
return <>{/* ... */}{confirmDialog}</>;
```

  `ConfirmDialog` pone el foco en "Cancelar" y usa `danger` para el botón rojo. Ejemplos: `ProfessionalOfferingCard.jsx` y `AdminProfessionalsPage.jsx`.
- Para confirmaciones con datos o motivo (rechazar, cancelar): un `Dialog` propio como `RejectDialog` o `StaffBookingCancellationDialog`: resumen de qué se afecta, motivos rápidos como `choice-chip`, campo opcional/obligatorio claramente rotulado, y una advertencia en `.admin-warning` con la frase "No se puede deshacer." en `<strong>` cuando sea el caso.
- El botón destructivo usa `variant="danger"`; el texto dice lo que hace ("Rechazar turno", "Confirmar cancelación"), nunca "Aceptar" ni "OK".
- En listas y fichas, lo destructivo va aparte de lo frecuente: `button--danger-quiet` a la izquierda del pie con `margin-right: auto` (`.booking-detail__cancel`), y nunca como primer botón. En el sitio, "Cancelar turno" es un enlace de texto rojo (`text-button text-button--danger`) debajo de "Reprogramar", para que no compita con la acción principal.
- Las acciones frecuentes y seguras (aprobar) NO piden doble confirmación innecesaria, pero hoy sí abren un modal liviano que muestra qué se aprueba. Mantené esa consistencia dentro de la bandeja de Pendientes. Deshacer en vez de confirmar ("aprobar con deshacer") es una idea abierta del equipo y todavía no está implementada.
- Si el servidor rechaza una acción porque el estado cambió (409 o 422), mostrá SU mensaje (`error.message`) y recargá los datos; el front puede haber mostrado un botón que ya no corresponde (`BookingDetailsPage.jsx#ManageBooking`, `AdminPendingPage.jsx#resolve`).

### 4.5 Pestañas, filtros y chips

Elegí por la pregunta que responde:

| Componente | Cuándo | Semántica |
| --- | --- | --- |
| `TabList` (`features/admin/components/TabList.jsx`) | Cambia el CONTENIDO de la página en vistas hermanas (Pendientes: Aprobar / Pagos / Devoluciones; Profesionales: Servicios / Horario habitual) | `role="tablist"`, `role="tab"`, `aria-selected`, `tabIndex` roving, flechas/Inicio/Fin |
| `FilterChips` | Filtra una lista, selección única, con contador opcional | `role="group"` + botones con `aria-pressed` |
| `ChoiceChips` (sitio) | Igual que el anterior en el sitio de clientas (Próximos / Anteriores) | `aria-pressed` |
| `.choice-chip` con radio/checkbox (panel) | Elegir uno o varios valores en un formulario (motivo de rechazo, días) | `<fieldset class="choice-chips"><legend>` + `<label class="choice-chip"><input type="radio">` |
| `.segmented` | Alternar una vista local (aparece dentro de `TabList`) | |

Reglas de `TabList` (patrón WAI-ARIA):

- Cada pestaña tiene id `${idPrefix}-tab-${value}`; su panel DEBE tener `role="tabpanel"` y `aria-labelledby` con ese id. Ejemplo (`AdminPendingPage.jsx`):

```jsx
<TabList label="Qué revisar" idPrefix="pending" value={tab} onChange={changeTab}
  tabs={TABS.map(([value, label]) => ({ value, label, count: tabCounts[value] }))} />
<div id="pending-panel-PAYMENTS" role="tabpanel" aria-labelledby="pending-tab-PAYMENTS"
  hidden={tab !== 'PAYMENTS'} className="admin-page">
```

- Tab entra solo a la pestaña elegida; las flechas mueven el foco; Enter, Espacio o clic la eligen (no se elige al enfocar, porque la elección puede cambiar la URL).
- La pestaña activa tiene fondo y una línea inferior (no solo color). Se estiliza con `.admin-tabs`.
- Si la pestaña activa debe poder enlazarse, guardala en la URL con `useSearchParams` y `?ver=` (`AdminPendingPage.jsx`), con `replace: true` al cambiar para no llenar el historial.
- Montá los paneles ocultos con `hidden` cuando necesites mostrar los contadores en las pestañas (Pendientes lo hace).
- Los filtros se muestran solo cuando ayudan: la bandeja de Pendientes ofrece `FilterChips` recién con más de 5 elementos (`items.length > 5`). Un filtro con dos opciones sobre una lista corta es ruido.
- Un filtro lleva `label` ("Filtrar pendientes") para el grupo.

### 4.6 Barra de guardado y aviso al salir sin guardar

Para pantallas de configuración que se editan en el lugar (Pagos, Horarios), el patrón es:

- Un `<form>` con todo el contenido y una `.save-bar` al final. La barra SOLO "flota" (`.save-bar--floating`, pegajosa sobre la barra inferior) cuando hay cambios sin guardar; sin cambios queda quieta y dice "Todo guardado". Es el código de `AdminPaymentsPage.jsx`:

```jsx
<div className={`save-bar${dirty ? ' save-bar--floating' : ''}`}>
  <span className="save-bar__status" aria-live="polite">{dirty ? 'Tenés cambios sin guardar' : 'Todo guardado'}</span>
  <Button variant="secondary" disabled={!dirty || saving} onClick={() => setDetails(saved)}>Descartar</Button>
  <Button type="submit" disabled={saving || missingAccount || !dirty}>
    {saving ? 'Guardando…' : 'Guardar configuración'}
  </Button>
</div>
```

- `dirty` se calcula comparando el borrador con la última versión guardada (`JSON.stringify(details) !== JSON.stringify(saved)`), no con un flag que se prende al tocar un campo (así volver al valor original apaga el aviso).
- Hay botón "Descartar" que vuelve a lo guardado.
- Con la barra flotante, `html:has(.save-bar--floating)` agrega `scroll-padding-bottom` para que un campo enfocado no quede tapado. No pongas otro elemento fijo en esa zona.
- Agrupá los campos en `<fieldset className="admin-card admin-section" disabled={saving}>` con `<legend className="admin-section__legend">`, para deshabilitarlos todos mientras guarda.
- **Aviso al salir sin guardar**: agregá `<LeaveGuardDialog dirty={dirty && !saving} />` en la pantalla. El hook `useLeaveGuard(active)`:
  - cierra/recarga la pestaña: muestra el aviso del navegador (`beforeunload`);
  - enlaces internos: frena el clic (fase de captura, porque `BrowserRouter` no tiene `useBlocker`), abre el modal "¿Salir sin guardar?" con "Seguir editando" (foco) y "Salir sin guardar";
  - **no puede frenar el botón Atrás del navegador** (limitación documentada). No prometas lo contrario en un texto.
  - Pasá `dirty && !saving` para que no avise justo mientras se guarda. Y después de guardar, `dirty` tiene que volver a `false` o el aviso saltará sin motivo.
- Los modales con formulario usan `dirty` del `Dialog` para lo mismo (4.2).
- Conflictos de versión: sección 5.5.

### 4.7 Feedback: éxito, error, carga, vacío

Elegí el canal según el tipo de mensaje; no mezcles:

| Situación | Cómo se muestra | Ejemplo |
| --- | --- | --- |
| Éxito de una acción en el panel | `Toast` (confirma en una frase corta, se va solo a los 5 s, se anuncia con `role="status"`) | `<Toast message={notice} onDismiss={() => setNotice('')} />` |
| Éxito en el sitio | Un `.notice.notice--success` con `role="status"` en la misma pantalla, idealmente con el siguiente paso (botón) | `BookingDetailsPage.jsx` ("Listo, cambiamos tu turno...") |
| Error de carga | Bloque con `role="alert"` + botón "Reintentar" | `AdminPendingPage.jsx`, `MyBookingsPage.jsx` |
| Error al guardar/ejecutar | `role="alert"` en el lugar (en el modal si la acción salió de un modal). Los errores NO se auto-cierran: "quedan fijos hasta que la persona actúa" (comentario de `Toast`) | `<p role="alert" className="admin-alert">` |
| Error de un campo | Junto al campo (sección 5) | `service-error`, `form-field-error` |
| Cargando | `<p role="status">Cargando …</p>` con la cosa nombrada ("Cargando pendientes…") y `aria-busy` en la sección | |
| Vacío | Una frase que dice qué falta y qué hacer, con la acción cuando existe | "No hay turnos esperando aprobación."; `EmptyState` con botón "Reservar un turno" en el sitio |
| Sin conexión | Lo resuelve `ConnectionStatus` globalmente | |

Reglas:

- Todo estado asincrónico tiene sus tres caras: **cargando, vacío y error con reintento**. Una pantalla que solo contempla el caso feliz está incompleta.
- Diferenciá "vacío" de "vacío por el filtro" (`'No hay turnos esperando aprobación.'` vs `'No hay pendientes con este filtro.'`).
- El Toast va una sola vez por acción y dice el resultado concreto con el nombre ("Turno de Lucía aprobado y confirmado."), no "Operación exitosa".
- Después de una acción exitosa, volvé a cargar los datos y, si cambia algo del contador de Pendientes, llamá `refreshPending` (4.8).
- Si una parte de la pantalla puede fallar sin invalidar el resto (por ejemplo, las "Otras pendientes" de Hoy), no tires toda la pantalla: mostrá lo que cargó (sección 8.2).
- Mensajes de error de la API: `error.message` ya viene en español (`httpClient.js` traduce códigos HTTP y red). Usalo, con un texto de respaldo propio: `cause.message || 'No pudimos completar la operación.'`.

### 4.8 Pendientes: contador y `refreshPending`

El contador del menú ("Pendientes") lo calcula `usePendingCount(enabled, canReviewTransfers)` en `AdminLayout` y se actualiza solo cada 60 s. Cuenta turnos por aprobar (según `needsAction`) y, para ADMIN, también pagos por revisar, incidentes de pago tardío y devoluciones; si falla la consulta de turnos, el contador no se muestra; si falla otra parte, simplemente no suma.

Para que el número cambie enseguida después de resolver algo, las páginas hijas reciben `refreshPending` por el contexto del `Outlet`:

```jsx
const { refreshPending } = useOutletContext() ?? {};
// después de aprobar, rechazar, pagar una devolución...
refreshPending?.();
```

Usá siempre `useOutletContext() ?? {}` y `refreshPending?.()`: en los tests las páginas se renderizan sin layout y el contexto es `undefined`. Si tu cambio agrega un nuevo tipo de "cosa por resolver", sumalo a `usePendingCount` Y a la pestaña correspondiente de `AdminPendingPage` Y al aviso de Hoy, para que los tres números coincidan (regla del equipo: el contador de pendientes tiene que estar completo).

El contador en el menú se anuncia a lectores de pantalla con `PendingBadge`: el número visible va `aria-hidden` y un `sr-only` dice ", N por resolver". Seguí ese esquema para cualquier otro contador.

### 4.9 Botones y acciones en listas y tarjetas

- Una acción primaria por tarjeta o pantalla (`variant` por defecto `primary`); las secundarias `secondary`; lo destructivo `danger` o `danger-quiet`; lo terciario `ghost` o enlace de texto.
- Orden: en una fila de botones la principal va a la derecha en PC (`.admin-actions--end`) y arriba en el celular (los pies de modal apilados invierten el orden con `column-reverse`). En Pendientes: "Ver comprobante", "Rechazar", "Aprobar".
- Cuando hay varias tarjetas con el mismo botón, el botón lleva `aria-label` con el nombre: `aria-label={`Aprobar turno de ${item.clientName}`}`. Sin esto, un lector de pantalla oye "Aprobar, Aprobar, Aprobar".
- Un botón que navega es un enlace (`<Button to=...>`, que renderiza `<Link>`); uno que ejecuta es un `<button>`. No uses `onClick` + `navigate` para algo que puede ser un enlace.
- Toda tarjeta clicable en el sitio usa `stretched-link` en el título (enlace dentro del `h3`) para ocupar toda la tarjeta sin anidar enlaces (`BookingListItem.jsx`); los controles dentro de esa tarjeta llevan `position: relative; z-index: 1` (`client-row-action`).
- Que un botón diga lo que hace y qué consecuencia tiene en el celular: "Subir comprobante", "Pagar con Mercado Pago", no "Continuar".

### 4.10 Tira de días y horarios

Para elegir fecha y hora, reusá `DayStrip` + `SlotPicker` con `useDaysAvailability(sourceId, dates, { fetchDay })`. El hook pide un día por pedido en paralelo (hoy el backend no tiene endpoint de rango), cancela con `AbortController` y devuelve `{ days, retry, refresh }` con estados `loading | ready | error` por día. Si cambia la fuente (reprogramar usa las opciones de la reserva), pasale `fetchDay`.

- Cada día de la tira tiene un `aria-label` completo ("lunes 16 de noviembre, 3 horarios" o "sin horarios", "consultando", "no se pudo consultar").
- Antes de confirmar, revalidá el horario elegido: el horario pudo ocuparse mientras se elegía (`BookingRescheduleDialog.jsx#review`, `TreatmentDetail.jsx`). Un 409 `SLOT_UNAVAILABLE` se explica y se refrescan los horarios del día.

---

## 5. Formularios

### 5.1 Reglas generales

1. **Label visible siempre**, asociado al campo: `<label htmlFor>` + `id`, o el campo dentro del `<label>` (como `admin-field`). El placeholder NO reemplaza al label (se usa solo como ejemplo: `placeholder="099123456"`). Los campos únicos sin texto visible (búsqueda) llevan un texto `sr-only`/`visually-hidden` o `aria-label`.
2. Los campos opcionales se rotulan "Opcional" (`<small>Opcional</small>`); lo obligatorio se declara con `required`. No uses asteriscos sueltos sin explicarlos.
3. Tipos y teclado correctos: `type="tel"` + `inputMode="tel"` + `autoComplete="tel"`; números `inputMode="numeric"` o `decimal`; `type="email"` y `autoComplete="email"`; contraseñas con `autoComplete="current-password"` o `"new-password"`; nombre `given-name`/`family-name`. Mirá `LocalRegisterForm.jsx`.
4. Los campos de un grupo (franjas, medios de pago) van en `<fieldset>` con `<legend>`.
5. Un formulario tiene nombre accesible (`aria-label` en el `<form>`; los tests lo buscan con `getByRole('form', { name })`).
6. Un formulario de varios campos en el celular: una columna, campos de 44 a 48 px de alto, y el teclado no puede tapar el botón (el pie de `fullscreen` es `sticky` y la barra de guardado suma `scroll-padding`).
7. Valores por defecto razonables y atajos para lo frecuente (seña 0/25/50 %, motivos rápidos de cancelación, "Cualquiera" como profesional por defecto).
8. Los campos de texto largo del panel crecen solos con `field-sizing: content` (entre 2 y 10 líneas) donde el navegador lo soporta; donde no, quedan con `rows` (mejora progresiva).
9. No pidas más datos personales de los necesarios (sección 8.7).

### 5.2 Validación y errores por campo

Hay DOS patrones vigentes; seguí el de la zona en la que trabajás:

**Panel (validación nativa del navegador + estilo `:user-invalid`).**

- Usá los atributos HTML (`required`, `min`, `max`, `maxLength`, `pattern`, `type`) y dejá que el navegador valide al enviar.
- `admin-panel.css` marca el campo con `:user-invalid` recién después de que la persona lo tocó y salió, o intentó enviar, no al abrir el formulario. La marca no es solo color: engrosa el borde con un `outline`, que sobrevive al modo de alto contraste.
- `useUserInvalidAria(shellRef)` (montado una vez en `AdminLayout`, sobre todo el shell) sincroniza `aria-invalid="true"/"false"` con `:user-invalid` para lectores de pantalla. Por eso en una pantalla del panel normalmente NO hace falta escribir `aria-invalid` a mano para la validación nativa.
- Un `aria-invalid` que pone el componente por un error que devolvió el servidor (`aria-invalid={Boolean(fieldErrors.name)}`) no lo pisa el hook.
- Los errores de servidor por campo vienen en `error.body.errors` (mapa campo a mensaje): mostralos junto al campo (`<span id="error-name" className="service-error">`) y conectalos con `aria-describedby` (ver `AdminServicesPage.jsx`, donde `NumberField` arma el `aria-describedby` con el error y la ayuda).
- Reglas cruzadas que el navegador no sabe (el fin debe ser posterior al inicio): validá en el `submit` y mostrá el mensaje en el lugar con `role="alert"` (`AdminAgendaPage.jsx`: "El inicio de cada franja debe ser anterior al fin."; `RejectDialog`: "Escribí el motivo del rechazo.").

**Sitio (formularios de ingreso y registro: `noValidate` + validación propia).**

- `<form noValidate onSubmit>` y un `validate(form)` que devuelve `{ campo: 'mensaje' }`, con las mismas reglas que el backend (`RegisterRequest`), y se muestran con `FormField`.
- `FormField` pone `aria-invalid` y `aria-describedby` apuntando al `<p id="{id}-error" class="form-field-error">`.
- Los errores del servidor se traducen a mensajes por campo (`CONFLICT_MESSAGES`, `BACKEND_FIELDS` en `LocalRegisterForm.jsx`) y los que no son de un campo van en `errors.form`.
- Hoy el estilo `:user-invalid` y `useUserInvalidAria` solo alcanzan al panel (el CSS está acotado a `.admin-shell`). Para un formulario NUEVO del sitio, usá `FormField` con mensajes propios, igual que el registro, hasta que se decida extender la validación nativa al sitio (ver decisión pendiente 5).

Mensajes de error: dicen qué pasó y cómo arreglarlo, en voseo y sin tecnicismos: "Ingresá un teléfono de 8 a 15 números, por ejemplo 099123456.", no "Formato inválido". Aparecen pegados al campo, no solo arriba del formulario.

### 5.3 Mientras se guarda

- Deshabilitá el botón de enviar Y los campos (`<fieldset disabled={saving}>`) para evitar doble envío.
- Cambiá el texto del botón ("Guardando…") y, si se puede, mostrá el progreso con `aria-busy` en la sección.
- Protegé el handler contra reentradas (`if (busy) return;` como en `StaffBookingCancellationDialog`).
- Las reservas usan una clave de idempotencia (`Idempotency-Key`) para que un reintento no duplique; si agregás una acción que cobra o crea algo con efectos, preguntá si el endpoint la acepta.
- El modal no se cierra mientras `busy`.

### 5.4 Después de guardar

- Éxito: Toast (panel) o aviso (sitio) con la frase concreta; recargar o actualizar la lista; actualizar `saved` en pantallas con barra de guardado; llamar `refreshPending` si corresponde.
- Error: se queda el formulario con lo escrito, el mensaje en el lugar y el foco donde ayude (el primer campo con error o el mensaje).
- No borres lo que la persona escribió si falló.

### 5.5 Conflictos de versión y 409

Algunos recursos son versionados (la agenda, la configuración de pagos, las condiciones de pago de un servicio). El front envía la versión que leyó y el backend responde 409 si cambió. Qué hacer:

- **Agenda** (`AdminAgendaPage.jsx`): se guarda `{ version: snapshot.version, definition: draft }`; ante `failure.code === 'AGENDA_CHANGED'` se marca `stale`, se bloquea el formulario (`fieldset disabled`) y se ofrece "Recargar agenda".
- **Pagos** (`AdminPaymentsPage.jsx`): ante `error.status === 409` se pone `conflict`, se oculta el formulario y se muestra "La configuración cambió mientras la editabas. Recargala y revisá los valores antes de guardar." con "Recargar". No se pisan datos ajenos.
- **Reserva** (`BookingPage.jsx`): `PAYMENT_CONDITIONS_CHANGED`, `PAYMENT_METHOD_UNAVAILABLE`, `BANK_TRANSFER_UNAVAILABLE` y `SLOT_UNAVAILABLE` tienen su mensaje y su salida; un `IDEMPOTENCY_KEY_REUSED` otro.
- Regla general: en un 409 NO reintentes en silencio. Explicá qué cambió ("Ese horario se acaba de ocupar. Elegí otro."), refrescá los datos y dejá que la persona decida. Para códigos de negocio, mirá el controller y `GlobalExceptionHandler` del backend para conocer los `code` posibles antes de escribir el texto.

---

## 6. Accesibilidad

La base ya está pensada; tu cambio no la puede romper. Chequeá cada punto.

### 6.1 Nombres y roles

- Todo control tiene nombre accesible: texto visible, `aria-label` (botones de ícono: `aria-label="Cerrar"`, `aria-label="Días anteriores"`) o `aria-labelledby`. Los íconos de `Icon` son decorativos (`aria-hidden`, `focusable="false"`): el texto o el `aria-label` da el nombre.
- Los botones de ícono de varias filas llevan el nombre de la fila en el `aria-label` (`Quitar cuenta 2`, `Editar Lunes: 09:00–18:00`).
- Usá el elemento semántico antes que `role`: `<button>`, `<a>`, `<nav aria-label>`, `<ul>`/`<li>` para listas, `<dl>` para pares etiqueta-valor (`admin-summary`, `copy-list`), `<fieldset>`/`<legend>`.
- Cada `<nav>` tiene `aria-label` distinto ("Navegación administrativa", "Accesos rápidos", "Ajustes del panel", "Enlaces del pie de página"). Fijate que no se repita un nombre en la misma página: la barra inferior y la lateral del panel tienen nombres distintos.
- Una tarjeta del listado: `<article aria-label="Turno de Lucía">` o heading propio.
- Interruptores: `<input type="checkbox" role="switch">` con `aria-label` y `aria-describedby` a su ayuda (`SwitchRow` de `AdminPaymentsPage.jsx`).
- Estado seleccionado: `aria-pressed` en chips y días, `aria-selected` en pestañas, `aria-current="page"` lo agrega `NavLink`, `aria-expanded` + `aria-haspopup="dialog"` en el botón "Más".
- Mantené la correspondencia entre el nombre visible y el accesible: los tests buscan por nombre (`getByRole('button', { name: 'Nuevo servicio' })`). Si cambiás un texto, el test lo va a detectar; eso es deseado.

### 6.2 Foco

- Al navegar a otra ruta, `usePageNavigation` mueve el foco a `<main>` (que tiene `tabIndex={-1}`) con `preventScroll`. No lo reemplaces.
- Hay un enlace "Saltar al contenido" al inicio de cada layout. No lo quites.
- Al abrir un modal el foco entra (`data-autofocus` o el primer foco del `dialog`); al cerrarlo vuelve al control que lo abrió (lo hace `Dialog`). Si abrís un modal desde un elemento que desaparece al abrir, el foco se pierde: pensá a dónde debería ir.
- Al abrir la confirmación de descartar, el foco va a "Seguir editando"; al volver, al campo marcado `data-autofocus`.
- Menús desplegables con `<details>` (cuenta): Escape los cierra y devuelve el foco al `summary` (`handleKeyDown` en `AdminLayout` y `Header`). Si agregás otro, hacé lo mismo.
- Cuando algo aparece por una acción (error, aviso), usá `role="alert"`/`role="status"`; no muevas el foco salvo que sea imprescindible.
- Nunca `tabIndex` positivo. `tabIndex={-1}` solo para foco programático.

### 6.3 Teclado

- Todo se hace con teclado: Tab/Shift+Tab en orden visual; Enter y Espacio activan botones; Escape cierra modales y menús; las pestañas con flechas, Inicio y Fin (`TabList`).
- No bloquees el teclado con `onClick` en `div`s. Si algo se ve como botón, es un `<button>`.
- Los elementos "tocables" que ocultan un `<input>` (zona de subir archivo, interruptores, círculos de días) dejan el input en el DOM (`visually-hidden` o `opacity: 0`) y marcan el foco con `:has(input:focus-visible)` (ver `.proof-upload__drop`, `.choice-chip`, `.day-circles label`). Hacelo igual.

### 6.4 Anuncios (`aria-live`) y regiones

- `role="status"` (`aria-live="polite"`) para cargando, éxito y cambios de estado; `role="alert"` para errores y cosas que bloquean. El Toast, el estado de la barra de guardado ("Tenés cambios sin guardar"/"Todo guardado"), el resumen de `StickyActionBar` y el título de la semana en Agenda están en regiones `aria-live="polite"`.
- Una región `aria-live` tiene que existir en el DOM ANTES de que cambie su contenido. Por eso `Toast` siempre renderiza su contenedor `admin-toast-region` y solo agrega el hijo cuando hay mensaje. Copiá ese enfoque.
- No anuncies lo mismo dos veces (si el Toast ya dice "guardado", no pongas además un `role="status"` con la misma frase).
- Contadores y números visuales que significan algo: visible `aria-hidden` + equivalente `sr-only` (`PendingBadge`, `today-alert__count`).

### 6.5 Color y contraste

- Texto normal: contraste mínimo 4,5:1; texto grande y componentes de interfaz: 3:1 (AA). Los pares `--color-*-text` sobre `--color-*-bg` están elegidos para eso; `--color-muted` (`#686278`) sobre `--color-bg` cumple y se usa para texto secundario, no para texto esencial pequeño sobre fondos de color.
- **No dependas solo del color:** estados con texto (`StatusBadge`, `StatusChip`); selección con borde/línea/ícono además del fondo; errores con mensaje + `outline`; el día sin horarios en la tira se atenúa Y su `aria-label` dice "sin horarios".
- Para `forced-colors` ver 3.6.
- Los íconos que transmiten significado llevan texto al lado o `aria-label`.

### 6.6 Estructura y lenguaje

- `<html lang="es">` está en `index.html`. Si mostrás un texto en otro idioma (marca "Estética & Salud" no cuenta), marcá `lang`.
- Títulos jerárquicos (sección 3.2). Listas reales (`<ul aria-label="Turnos por aprobar">`).
- Tablas solo para datos tabulares; en el panel se prefieren tarjetas y `dl`.
- Enlaces que abren fuera (`target="_blank"`) llevan `rel="noreferrer"` y dicen a dónde van ("Escribir por WhatsApp", "Agregar a Google Calendar").
- Respetá `prefers-reduced-motion` (3.6) y no uses parpadeos.
- Un `title`/tooltip no es accesible para táctiles: usá `InfoTip` o texto visible.

### 6.7 Cómo probar accesibilidad en este proyecto

No hay herramienta automática instalada. Se verifica de tres formas: (1) los tests por rol y nombre accesible (sección 10), que fallan si falta el nombre; (2) recorrer la pantalla solo con teclado; (3) mirar la captura a 390 px y el modo de contraste alto (ver decisión pendiente 17; las dependencias nuevas se consultan, sección 9).

---

## 7. Textos

### 7.1 Voz y tono

- **Español de Uruguay, con voseo**: "Elegí", "Tenés", "Podés", "Probá", "Revisá", "Ingresá", "Volvé", "Escribile a la estética". Nunca "tú" ("elige", "puedes").
- Tono cercano, cálido y directo, como una persona del equipo hablando. Frases cortas. Primero lo que importa.
- En el panel, hablale a la administradora o a la profesional en segunda persona del singular ("Todo lo que espera una decisión tuya", "Tu horario"), como ya está.
- Sin jerga técnica ni códigos: no muestres `PENDING_PAYMENT`, `409`, "idempotency", "payload", "token", "UUID" ni códigos del backend. Traducí siempre (estados con `bookingStatus.js`, errores con `error.message`).
- **Nunca muestres un UUID.** Para hablar de una reserva se usa la referencia corta `bookingReference(bookingId)` (primeros 8 caracteres hexadecimales en mayúsculas, sin guiones) con la clase `mono`: `Reserva <span className="mono">{bookingReference(item.bookingId)}</span>`. Es lo que la clienta le dice a la estética por WhatsApp (`BookingDetailsPage.jsx` ya prepara el mensaje con la referencia).
- Evitá la jerga de producto en inglés (booking, slot, hold). La palabra de uso es "turno" (la cita), "reserva" (el pedido), "horario", "seña" (anticipo) y "plazo".
- Explicá las consecuencias antes de una acción irreversible, en lenguaje llano (`cancellationConsequences` en `bookingState.js`).
- Los plazos y límites se dicen como fecha y hora concretas, no como regla: "Podés cancelarlo hasta el lunes 30 de noviembre a las 10:00" (`changeDeadlineLabel`) en lugar de "hasta 24 horas antes". Motivo: una fecha concreta no obliga a la clienta a hacer cuentas.

### 7.2 Vocabulario y consistencia

- Quien reserva es **"clienta"** (con "a"). Quien atiende es **"profesional"** (con artículo: "la profesional"). Lo de la estética como negocio: **"la estética"** ("Escribile a la estética"). Hay algunos restos que no siguen esto ("Cliente", "Colaborador", "salón"): están en la decisión pendiente 2; en pantallas nuevas usá clienta, profesional y estética.
- Los textos de una pantalla coinciden con los del **menú**: el título de la página es el nombre del ítem de menú ("Mis horarios", "Pendientes", "Historial de comprobantes" en `adminNavigation.js`). Si renombrás, cambiá los tres lugares: menú, `PageHeading` y tests.
- Una acción se llama igual en todas partes: "Aprobar", "Rechazar", "Reprogramar", "Cancelar turno" (acción sobre el turno) vs "Cancelar" (salir del modal, mejor "Volver" cuando sale de una confirmación destructiva). Evitá que "Cancelar" signifique dos cosas en la misma pantalla: en confirmaciones, el botón seguro es "Volver", y el destructivo dice "Cancelar turno" o "Sí, cancelar turno".
- Mayúsculas: oración ("Datos para transferir", "Cuenta principal"), no Title Case. Las etiquetas decorativas en mayúscula se hacen con CSS (`text-transform`), no escribiendo el texto en mayúsculas.
- Los días y meses se muestran en minúscula ("lunes 16 de noviembre"); las funciones de `dates.js` ya lo devuelven así. Si va al comienzo de una frase usá `capitalize` (de `bookingUtils.js`) o `::first-letter` en CSS (`.client-row-when::first-letter`).
- Botones: verbo en infinitivo/imperativo corto ("Guardar configuración", "Subir comprobante", "Reservar un turno"). Gerundio mientras trabaja ("Guardando…").
- Puntos suspensivos: el carácter `…` (un solo carácter), como en "Cargando…".
- Moneda: "$" con formato de `utils/money.js` (7.5). No escribas "UYU" en el texto de la gente salvo en etiquetas de formulario del panel ("Precio ($ UYU)").
- Plurales correctos: "1 turno" / "2 turnos" (hay ejemplos con ternarias: `payments === 1 ? 'Pago por revisar' : 'Pagos por revisar'`).
- Los textos del panel para la administradora usan "estética" y "clienta" igual que en el sitio.
- Marcas: "Estética & Salud" y "por Leniza Acuña". En HTML/JSX con `&` escribí `&amp;` en texto estático (`ESTÉTICA &amp; SALUD`) o usá `{'&'}`.

### 7.3 Escribir mensajes

- **Errores:** qué pasó + qué hacer. "No pudimos cargar tus turnos." + botón "Reintentar". "Ese horario se acaba de ocupar. Elegí otro." Sin culpar a la persona. Sin "Error:" ni códigos.
- **Éxitos:** concretos y con el nombre: "Servicio asignado: se reserva «cuando abre el centro»." Cuando sirve, agregá el siguiente paso ("Ya le avisamos a la estética.").
- **Vacíos:** qué falta y cómo se llena: "Todavía no tenés reservas. Elegí un tratamiento y un horario para pedir tu primer turno."
- **Cargando:** nombrá lo que carga ("Cargando pendientes…").
- **Confirmaciones:** pregunta en el título ("¿Cancelar tu turno?"), consecuencias en una lista corta, botón con verbo y objeto.
- **Ayudas:** una frase bajo el campo (`<small>`) o `InfoTip`. No repitas el label.
- Los textos que se arman con datos del backend (`clientName`, `serviceName`) pueden ser largos: dejá que envuelvan.
- Si un dato falta, di algo útil ("Medio de pago sin informar", `paymentLabel`) y no "undefined", "null" ni vacío.
- No prometas lo que el sistema no hace (por ejemplo, el aviso al salir sin guardar no frena el botón Atrás: no escribas "no vas a perder nada").
- No muestres funciones que no existen: "próximamente" y botones muertos fueron removidos del menú (por ejemplo, se sacó "próximamente" de Mi perfil).

### 7.4 Fechas y horas (`utils/dates.js`)

Regla de negocio: **todas las fechas del negocio son hora de Uruguay (`America/Montevideo`)**, sin cambio de hora. Los `LocalDateTime` del backend llegan SIN zona (`"2035-06-08T10:00:00"`); no los pases por `new Date()` para mostrarlos (se correrían según la zona del dispositivo).

| Necesito | Función | Resultado |
| --- | --- | --- |
| Hoy en Uruguay (ISO) | `businessDate(offset = 0)` | `"2026-11-28"` |
| Sumar días a una fecha ISO | `addDays(isoDate, n)` | `"2026-11-29"` |
| Partes para mostrar | `dateParts(iso)` | `{ weekday: 'lun', weekdayLong, day: 16, month: 'nov', monthLong }` |
| Día o rango corto | `dayRangeLabel(start, end?)` | `"jue 24 dic"`, `"24 al 26 dic"`, `"28 dic al 2 ene"` |
| Cita corta | `shortAppointment(local)` | `"lun 16 nov · 10:00"` |
| Cita larga | `longAppointment(local)` | `"lunes 16 de noviembre · 10:00"` |
| Hora 24 h | `formatTime(value)` | `"09:00"` |
| Fecha y hora | `formatDateTime(value, 'full' | 'long' | 'short')` | |
| Fecha larga / corta | `formatLongDate`, `formatShortDate` | `"lunes, 16 de noviembre"`, `"lun, 16/11"` |
| Cuenta regresiva | `remainingTime(target, now)` (`utils/remainingTime.js`) | `"11 h 20 min"` |
| Plazo de retención (panel) | `deadlineLabel(heldUntil)` (`bookingUtils.js`) | `"Vence en 2 h"` |

Reglas:

- **Horas en 24 h** ("14:30"), nunca "2:30 p. m.". Los formateadores ya fijan `hourCycle: 'h23'` y `es-UY`; no uses `toLocaleString()`/`toLocaleTimeString()` ni `new Intl.DateTimeFormat` sueltos.
- Para sacar la hora de un `LocalDateTime` es válido `value.slice(11, 16)` (lo hacen varias funciones del repo).
- "Hoy" se calcula con `businessDate()`, no con `new Date()`: si el dispositivo está en otra zona, el día cambia. (Hay código viejo en `bookingUtils.js` y `AdminBookingsPage.jsx` que usa `Date` local del dispositivo y formateadores propios; no lo repliques en código nuevo. Ver decisión pendiente 8.)
- Si necesitás un formato nuevo, agregalo a `utils/dates.js` con su test en `dates.test.js`, no en el componente.
- En los tests con fechas, usá fechas lejanas fijas (`2035-06-08T10:00:00`, como los tests existentes), o fijá el reloj (`vi.useFakeTimers` / `vi.setSystemTime`; `setup.js` restaura los timers reales).

### 7.5 Dinero (`utils/money.js`)

- `formatMoney(value)` da `"$ 1.800,00"` (resúmenes y comprobantes).
- `formatMoneyShort(value)` da `"$ 1.800"` si no tiene centésimos (listas, botones, el sitio).
- Moneda uruguaya (`UYU`), formato `es-UY`. No uses `toFixed`, ni `Intl.NumberFormat` local, ni concatenes `'$' + valor`. (Hoy hay copias locales de `Intl.NumberFormat` en `ApproveBookingDialog.jsx` y `AdminServicesPage.jsx`: son deuda, no ejemplo.)
- Los importes llegan como `BigDecimal` en número. Los cálculos de porcentajes sobre dinero van con aritmética decimal exacta (`utils/paymentAmounts.js#percentageAmount`, que replica `BigDecimal HALF_UP` con `BigInt`), no con `*` y flotantes, y siempre se vuelven a validar en el servidor.
- El texto de lo que paga la clienta lo arma `paymentSummary(booking, money)` en `bookingState.js`: usalo en vez de armar frases de pago a mano.

---

## 8. Datos y API

### 8.1 Llamar a la API

- Toda llamada pasa por `api/httpClient.js` (`apiRequest` para JSON, `apiFetch` cuando necesitás la `Response`, por ejemplo para descargar un comprobante). **No uses `fetch` directo** en componentes: el cliente agrega el token (`Authorization: Bearer`), el `Content-Type` JSON (menos con `FormData`), un tiempo máximo de 20 s, y traduce los errores.
- Cada endpoint es una función exportada en `api/<area>Api.js` con JSDoc:

```js
/**
 * @param {string} bookingId
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').OnlinePaymentHistory>}
 */
export function getOnlinePaymentAttempts(bookingId, signal) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/mercado-pago/attempts', { signal });
}
```

  Las funciones de lectura reciben `signal` como último parámetro. Los parámetros de URL van con `encodeURIComponent` o `URLSearchParams`.
- **Para cargar datos usá `useApi`** (`hooks/useApi.js`). Resuelve el ciclo completo: cancela el pedido anterior al cambiar parámetros o desmontar (`AbortController`), ignora respuestas viejas, expone `{ data, error, loading, reload, setData }`.

```jsx
const loadBooking = useCallback((signal) => getMyBooking(bookingId, signal), [bookingId]);
const { data: booking, error: loadError, setData: setBooking } = useApi(loadBooking);
```

  - La función `request` va envuelta en `useCallback` con sus parámetros: cuando cambian, vuelve a consultar. Si la definís a nivel de módulo (`const loadAllBookings = (signal) => getStaffBookings(null, signal)`), no hace falta.
  - `{ enabled: false }` no consulta (por ejemplo sin sesión o hasta que haga falta); `{ keepData: true }` conserva los datos anteriores mientras recarga (útil para `reload` sin parpadeo).
  - Para acciones del usuario (guardar, aprobar) no se usa `useApi`: llamá la función de `api/` desde el handler con `try/catch/finally` y `busy`.
  - Hay pantallas viejas (`AdminProfessionalsPage.jsx`, `AdminAgendaPage.jsx`, `AdminUsersPage.jsx`) que cargan con `useEffect` y una bandera `active`. Funcionan, pero el patrón para código nuevo es `useApi`.
- Si necesitás un hook de datos propio de la funcionalidad, ponelo en `features/<zona>/hooks/` y que use `useApi` por dentro (`useMyBookings.js`, `usePublicServices.js`).

### 8.2 Cancelación y partes que pueden fallar

- Si pasás `signal` a las funciones de `api/`, el cancelar es gratis: `useApi` lo hace. En efectos manuales: creá un `AbortController`, pasale `controller.signal` y abortá en la limpieza. Ignorá el error si `signal.aborted`.
- Cuando una pantalla junta varias consultas y una puede fallar sin invalidar el resto, usá **`Promise.allSettled`** y trabajá con cada resultado. Ejemplo: `usePendingCount.js` hace `Promise.allSettled([getStaffBookings(...), ...others])`, si falla la de turnos no muestra el contador, si falla otra solo no suma (`countOf`). `Promise.all` es correcto cuando TODO es necesario o nada sirve (`AdminAgendaPage` necesita agenda y servicios).
- Las llamadas en paralelo por día (`useDaysAvailability`) guardan un estado por día (`loading | ready | error`) para que un día roto no rompa la tira.
- Actualizá el estado con lo que devuelve el servidor cuando lo devuelve (`setData(result.booking)`) en lugar de volver a pedir todo, salvo que haga falta el estado real (después de un 409).
- Un 401 NO se maneja pantalla por pantalla: `httpClient` emite `SESSION_EXPIRED_EVENT` y `AuthContext` cierra la sesión en un solo lugar (los 401 de `/auth/*` son credenciales incorrectas y no la cierran). No dupliques esa lógica; en el panel, `AdminLayout` redirige a `/admin/ingresar?returnTo=...`.

### 8.3 Errores de la API (`ApiError`)

`apiRequest` lanza `ApiError { message, status, code, body }`:

| Situación | `status` | `code` | `message` |
| --- | --- | --- | --- |
| Sin internet | `0` | `NETWORK_ERROR` | "No pudimos conectarnos. Revisá tu conexión..." |
| Se agotó el tiempo (20 s) | `0` | `TIMEOUT` | "El servidor está tardando demasiado..." |
| Respuesta no JSON | status HTTP | `INVALID_RESPONSE` | "Recibimos una respuesta inesperada..." |
| Error HTTP | el de la respuesta | `code` de ProblemDetail | `detail` o `message` del backend; si no, un texto por defecto en español |

Mostrás `error.message`; ramificás por `status` y `code` (`error.status === 409 && error.code === 'SLOT_UNAVAILABLE'`). No ramifiques por el texto del mensaje.

### 8.4 Lo que NO se guarda ni se cachea

- **No cachees `/api` en el service worker** (datos personales y disponibilidad que debe estar al día). `vite.config.js` ya declara `NetworkOnly` para `/api/` y `navigateFallbackDenylist: [/^\/api\//]`. No cambies eso. El PWA solo cachea la "cáscara" (HTML, JS, CSS, íconos) y no los chunks `Admin*`.
- No guardes datos de reservas, clientas ni pagos en `localStorage`/`sessionStorage`. Hoy se guarda solo: el token y su vencimiento y el perfil mínimo (`authToken`, `authTokenExpiresAt`, `authProfile`) y el cierre del aviso de instalar (`installHintDismissed`). Para preferencias de una persona (una pestaña recordada) se puede usar `localStorage`, siempre dentro de `try/catch` y funcionando sin él (`InstallHint.jsx#wasDismissed`, `AuthContext.jsx`).
- No agregues cachés propios de respuestas (módulo con `Map`, `useSWR`, etc.) sin consultar.

### 8.5 Permisos y 403

- Mostrá solo lo que la persona puede hacer, según rol y permisos (`adminNavigation`, `isAdmin ? ... : ...`).
- Si igualmente llega un 403 (los permisos cambian entre que la pantalla cargó y la acción), mostrá "No tenés permisos para ..." y, en pantallas enteras, `denied` con "Acceso restringido" (`AdminAgendaPage.jsx`, `AdminProfessionalsPage.jsx`). El texto por defecto ya existe en `httpClient`.
- No uses el front como control de acceso: una clienta que escribe `/admin` ve "Acceso restringido" (lo hace `AdminLayout`), pero la protección real es del backend.

### 8.6 Los permisos del front solo deciden qué se muestra

Repetido a propósito porque es la regla que más se rompe: el front no es una barrera de seguridad. Por eso:

- No "validás" permisos para decidir si llamar a la API de forma que, si el front se equivoca, se filtre un dato. Si la API no debe devolverlo, no lo devuelve.
- No pongas datos sensibles "ocultos" en el DOM o en el estado (un `display: none` no oculta nada).
- Los permisos del COLLABORATOR (`MANAGE_SERVICES`, `MANAGE_AGENDA`) están en `permissions`; el rol, en `role`. Probá cada combinación.

### 8.7 Datos personales (Ley 18.331)

La app maneja nombres, correos y teléfonos de clientas.

- **Mostrá solo lo necesario** para la tarea. El panel muestra nombre de la clienta y servicio; el teléfono todavía no viene en el DTO de turnos del staff y se pidió a backend (#55). No pidas ni muestres datos que la pantalla no usa.
- **No loguees datos personales.** `console.error` solo con el error técnico y la pila de componentes (así lo hace `ErrorBoundary`); no registres objetos de reserva, perfil, correos ni teléfonos en la consola. Los únicos `console` del código son `ErrorBoundary` y el registro del service worker.
- No pongas datos personales en la URL (`?email=...`) ni en el título de la pestaña. Los parámetros de URL usados son ids y pestañas.
- No guardes datos de la clienta en el navegador más allá de la sesión (8.4).
- No mandes datos personales a servicios de terceros (analítica, fuentes, etc.) sin consultar. Las únicas integraciones externas actuales son Google (ingreso) y Mercado Pago (redirección de pago).
- Anonimización a pedido de la persona es un tema abierto del equipo; no hay "borrar usuario": solo se deshabilita (decisión del equipo). No agregues un botón de eliminar.
- Las capturas y datos de prueba usan datos ficticios (`datos-prueba`); nunca pegues datos reales en tests, fixtures ni capturas.

---

## 9. Compatibilidad de navegadores y dependencias

Reglas de compatibilidad, que se resumen en tres ideas: usar lo estándar, usar lo nuevo solo como mejora progresiva y cuidar Safari de iOS.

- **Si una característica es Baseline "widely available", se usa directo** (por ejemplo `<dialog>` con `showModal()`, `:has()`, `:focus-visible`, CSS Grid, `dvh`, `env(safe-area-inset-*)`, `overscroll-behavior`, `Intl`, `AbortController`, `Promise.allSettled`).
- **Lo más nuevo solo como mejora progresiva**: que un navegador que no lo soporte conserve el comportamiento anterior. Ejemplos ya en el código: `field-sizing: content` en textareas (sin soporte quedan con `rows`), `:user-invalid` (en jsdom y navegadores viejos `useUserInvalidAria` captura el error de `matches` y no hace nada), `closedby="any"` NO se usa porque Safari no lo soporta todavía (se resuelve con `useBackdropDismiss`).
- **Muchas clientas usan iPhone con Safari.** Todo lo que la clienta ve tiene que funcionar en Safari de iOS. Antes de usar una característica nueva, verificá su soporte (MDN o caniuse). Descartado explícitamente por ahora: View Transitions y container queries.
- Antes de escribir un patrón de interfaz (modal, formulario, pestañas), mirá cómo lo resuelve el código existente. Si algo cae en un caso no cubierto, tomá la opción conservadora y anotalo en el PR.
- Probá detrás de un guard cuando uses una API del navegador: `typeof element.showModal === 'function'` (`Dialog`), `typeof window.matchMedia !== 'function'` (`AdminLayout`), `typeof ResizeObserver === 'undefined'` (`useElementWidth`), `typeof URL.createObjectURL !== 'function'` (`calendar.js`), `navigator.clipboard` en `try/catch` (`CopyField`).
- iOS: no hay evento de instalación (se muestra `InstallHint` con pasos a mano), el modo standalone puede ser quisquilloso con el popup de Google, `viewport-fit=cover` exige `env(safe-area-inset-*)`, y los `input` con menos de 16 px de fuente hacen zoom al enfocar (los campos usan `font: inherit`; mantenelo en 1rem o más).
- **Sin librerías nuevas sin consultar.** Las dependencias son React 18, react-router-dom 6, `@react-oauth/google` y `vite-plugin-pwa`; el resto es de desarrollo (vitest, Testing Library, eslint, prettier, typescript). No hay librería de UI, de estado, de formularios, de íconos, de fechas ni de testing de usuario (no está `@testing-library/user-event`: los tests usan `fireEvent`). Si te parece que hace falta una, parate y preguntá; justificá el peso, el soporte y la alternativa sin dependencia.
- Fuentes: solo las del sistema (Arial, Georgia). No cargues fuentes web.
- Imágenes y videos pesados: no hay (el logo es una PNG local `assets/logo.png`). Si agregás imágenes, optimizalas y con tamaño explícito.
- Variables de entorno de Vite: solo las que empiezan con `VITE_` llegan al front (`VITE_API_BASE_URL`, `VITE_GOOGLE_CLIENT_ID`, `VITE_CONTACT_WHATSAPP`). Nada secreto va ahí.

---

## 10. Tests y verificación


### 10.0 Primer arranque

1. Instalá Node 22 (la versión que usa la verificación automática) y Git.
2. Desde la raíz del repo: `cd frontend` y `npm ci`. Es igual en Linux, macOS y PowerShell. `npm ci` instala exactamente lo que dice `package-lock.json`.
3. Para ver la app: `npm run dev`. Abre en `http://localhost:5173`. El servidor de desarrollo manda lo que empieza con `/api` al backend en `http://localhost:8080`; sin backend corriendo, las pantallas con datos muestran el error de conexión.
4. Para cortar `npm run dev`, apretá `Ctrl+C` en esa terminal (en todos los sistemas).
5. Para probar la versión compilada (la que se despliega y la que usa el PWA): `npm run build` y después `npx vite preview --port 4173`.
### 10.1 Qué testear

- **Comportamiento por rol**, como lo haría una persona: qué ve y qué puede hacer la clienta, la colaboradora (con y sin permisos), la administradora y la visita. Ejemplos: `auth/AdminAccess.test.jsx` (visita, clienta, colaboradora con `MANAGE_SERVICES`, con `MANAGE_AGENDA`, sin permisos, ADMIN), `AdminServicesPage.test.jsx` ("no consulta la API para visitantes ni usuarios sin rol administrador").
- Reglas puras con test unitario propio (`bookingState.test.js`, `dates.test.js`, `bookingStatus.test.js`...). Una regla nueva sin test no está terminada.
- Cada estado asincrónico: cargando, vacío, error con reintento, éxito.
- Acciones destructivas: que cerrar el modal NO llama a la API (criterio de `CancelBookingDialog`) y que confirmar sí llama con los argumentos correctos.
- Conflictos (409) y errores de campo.
- Accesibilidad básica: que el control exista por su rol y nombre (si el test lo encuentra por `getByRole`, un lector de pantalla también).

### 10.2 Cómo se escriben los tests (convenciones del repo)

- Vitest con `globals: true`, entorno `jsdom` y `src/test/setup.js` (limpia el DOM, `localStorage`, `sessionStorage`, mocks y timers después de cada test, y **simula `HTMLDialogElement.showModal/close`** porque jsdom no los implementa). No hace falta mockear el `<dialog>`.
- Testing Library: `render`, `screen`, `fireEvent`, `waitFor`, `within`. Se consulta **por rol y nombre accesible** primero (`getByRole('button', { name: 'Nuevo servicio' })`, `getByRole('form', { name: 'Nuevo servicio' })`, `getByRole('heading', { name: ... })`), luego por label (`getByLabelText('Duración (minutos)')`), y por texto solo cuando no hay rol. No se usan `data-testid`. Para varios iguales usá `within(region)`.
- **La API se mockea a nivel de módulo**, no con `fetch`:

```jsx
vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/servicesApi.js', () => ({
  listServices: vi.fn(), createService: vi.fn(), /* ... */
}));
// en el test
useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN' });
listServices.mockResolvedValue([]);
createService.mockRejectedValue({ status: 409, code: 'SLOT_UNAVAILABLE' });
```

  Mockeá TODAS las funciones del módulo que la pantalla importa (si falta una, queda `undefined` y falla con un error confuso). `useAuth` se mockea devolviendo el objeto que necesita la pantalla (`role`, `permissions`, `profile`, `endSession`).
- Rutas: `MemoryRouter` con `initialEntries` y `<Routes>` mínimas con las rutas de destino (`<Route path="/ingresar" element={<h1>Ingresar</h1>} />`) para verificar navegaciones. Para el layout del panel, `<Route path="/admin" element={<AdminLayout />}><Route index element={<h1>Panel</h1>} /></Route>`. En layouts con `usePageNavigation`, `vi.spyOn(window, 'scrollTo').mockImplementation(() => {})`.
- Hooks: `renderHook` + `act` + `waitFor` (`useApi.test.jsx`).
- Datos de prueba: fixtures al lado o en `src/test/fixtures/`. Fechas lejanas fijas (`2035-06-08T10:00:00`) para que el test no dependa del día en que se corre. Sin datos reales ni credenciales.
- Un test cuenta una historia con un nombre en español que dice el comportamiento ("pide confirmar antes de descartar cambios y permite seguir editando"). Evitá tests que solo repiten la implementación.
- Si cambiás un texto o un nombre accesible, actualizá los tests que lo buscan: son parte del cambio. Motivo: cientos de aserciones buscan botones y títulos por su texto.
- Los tests de CSS que existen (`zones.test.js`) corren con todo `vitest run`; no los saltees.
- Los archivos `*.test.js(x)` están excluidos del typecheck (`jsconfig.json`).

### 10.3 Qué correr y cuándo

Todo se corre desde la carpeta `frontend/`. Son los mismos pasos que corre la verificación automática (CI) en GitHub (`.github/workflows/ci.yml`, con Node 22). Si alguno falla en tu máquina, va a fallar en el PR.

| Paso | Comando | Cuándo |
| --- | --- | --- |
| Tests | `npm test` (corre `vitest run`) | Siempre antes de dar por terminado. Todos los tests deben pasar. Mientras trabajás: `npx vitest run src/features/admin/pages/AdminPendingPage` (un solo archivo) o `npm run test:watch` (se vuelve a correr al guardar) |
| Lint | `npm run lint` (corre `eslint .`) | Siempre. Tiene que quedar sin errores y sin advertencias nuevas |
| Tipos | `npm run typecheck` | Si tocaste `api/`, `features/booking`, `utils/` o `hooks/useApi.js`. Solo revisa archivos con `// @ts-check`. Equivale a `npx tsc -p jsconfig.json --noEmit` |
| Build | `npm run build` (corre `vite build`) | Siempre al final. Detecta imports rotos que los tests no ven, y es lo que se despliega |

Los comandos `npm` y `npx` son idénticos en Linux, macOS y Windows (PowerShell). Lo que cambia son los comandos del sistema:

| Tarea | Linux / macOS | Windows (PowerShell) |
| --- | --- | --- |
| Entrar a la carpeta | `cd frontend` | `cd frontend` |
| Instalar dependencias (primera vez) | `npm ci` | `npm ci` |
| Ver qué proceso usa el puerto 4173 | `ss -ltnp \| grep 4173` (en macOS: `lsof -i :4173`) | `netstat -ano \| findstr 4173` |
| Cortar un proceso por su número (PID) | `kill <PID>` | `Stop-Process -Id <PID>` |
| Cortar `vite preview` o `npm run dev` que corre en tu terminal | `Ctrl+C` | `Ctrl+C` |
| Buscar texto en el código | `grep -rn "texto" src` | `Select-String -Path src\* -Pattern "texto" -Recurse` |

Pautas:

- **Re-corré solo lo que falló.** Si un archivo de test falla, arreglalo y corré ESE archivo (`npx vitest run ruta/al/test`). Al final, corré la suite completa. Motivo: ahorra tiempo y te deja ver el error sin ruido.
- Si falla un test que no tocaste, mirá primero si lo causa tu cambio (un texto, un nombre accesible, un mock faltante). Recién después pensá en tocar el test.
- No saltees un test (`.skip`) ni cambies una aserción para "que pase" sin entender por qué falla.
- No subas `dist/` ni otros archivos generados. `vite build` los deja en `frontend/dist`, que Git ignora. Igual revisá `git status` antes de commitear.

### 10.4 Verificación visual con capturas (Playwright)

Los tests no ven el diseño. Para cambios visuales se saca una captura real y se mira, a 390 px y a 1280 px. Playwright no es una dependencia del proyecto: se instala aparte, en una carpeta fuera de `frontend/` (por ejemplo `npm init -y`, `npm i playwright` y `npx playwright install chromium`; los comandos son iguales en Windows y Linux). El script de captura vive fuera del repo (ver decisión pendiente 11).

Receta (los puntos verificables salen del código):

1. Compilá y servilo: `npm run build` y después `npx vite preview --port 4173` (4173 es el puerto por defecto de `vite preview`). No hay backend: **la API se mockea en el navegador** (paso 3). El service worker está activo en el build: si ves datos viejos, abrí un contexto nuevo (cada contexto de Playwright arranca limpio) o desregistralo desde las herramientas del navegador.
2. Abrí un contexto con el tamaño y la zona: `viewport` 390x844 (celular) o 1280x800 (PC), `deviceScaleFactor: 2`, `locale: 'es-UY'`, `timezoneId: 'America/Montevideo'`.
3. **Mockeá la API con `ctx.route('**/api/v1/**', ...)`** respondiendo JSON por método y ruta (`route.fulfill({ status, contentType: 'application/json', body })`). Respondé TODO lo que la pantalla pida; una ruta sin mock cuelga hasta el timeout de 20 s.
4. **Iniciá sesión sin pasar por el login**: con `ctx.addInitScript` poné en `localStorage` las tres claves que lee `AuthContext`: `authToken` (cualquier texto), `authTokenExpiresAt` (`Date.now() + 3600000` como texto) y `authProfile` (JSON con `firstName`, `role`, `permissions`...). Ojo: `AuthContext` pide `GET /users/me` al cargar, cada 30 s y al enfocar la ventana, y reemplaza el perfil con la respuesta (y un 401 cierra la sesión). Mockeá `GET /api/v1/users/me` con el MISMO perfil y rol, o la captura sale como otra persona.
5. Mockeá también lo que corre en segundo plano en el panel: `usePendingCount` pide `/staff/bookings` (y, para ADMIN, `/admin/mercado-pago/continuations`, `/admin/payment-incidents` y `/admin/booking-refunds`) cada 60 s.
6. Navegá, esperá a que aparezca el contenido (`getByRole`), abrí el modal o el estado que querés ver y `page.screenshot()`. Usá fechas lejanas fijas para que el resultado no cambie de un día a otro.
7. Mirá la imagen: sin scroll horizontal, nada tapado por la barra inferior, textos largos que envuelven, foco visible, modal como hoja en el celular y centrado en PC. Capturá cada perfil afectado (clienta, colaboradora, administradora) y los estados vacío y de error.
8. Datos de las capturas: siempre ficticios. Guardá las capturas fuera del repo (por ejemplo en una carpeta `capturas/` junto al script), no dentro de `frontend/`.
9. Cerrá el servidor `preview` al terminar con `Ctrl+C` en su terminal (es igual en Linux, macOS y Windows). Si quedó un proceso colgado en el puerto 4173, la próxima vez falla: buscalo con `ss -ltnp | grep 4173` y cortalo con `kill <PID>` (Linux/macOS), o con `netstat -ano | findstr 4173` y `Stop-Process -Id <PID>` (PowerShell).

### 10.5 Revisión manual mínima

- Recorré la pantalla con teclado (Tab, Enter, Espacio, Escape, flechas en pestañas).
- Probá con el texto más largo posible y con 0, 1 y muchos elementos.
- Probá con la ventana angosta (320 px es el mínimo: `body { min-width: 320px }`).
- Probá con la conexión caída: aparece "Sin conexión" y cada pantalla muestra error con "Reintentar".
- Con otro rol, entrá por URL a la pantalla y verificá "Acceso restringido".

---

## 11. Git

Reglas del equipo para guardar y compartir el trabajo.

- **Ramas:** `feature/<tema>` para algo nuevo y `fix/<tema>` para un arreglo (por ejemplo `fix/admin-bottom-nav-comprobantes`). El nombre describe el trabajo, no a la persona ni a la herramienta. Las ramas salen de `dev` (ver decisión pendiente 18).
- **Commits chicos y con un solo propósito.** No mezcles un cambio de estilo con uno de lógica. No formatees archivos que no tocás. Así el diff se puede revisar.
- **Mensajes de commit en español**, claros y cortos. El historial mezcla dos estilos: frase simple ("Menú de cuenta del sitio igual al del panel") y prefijo convencional ("feat(admin): ..."). Usá el de los commits de tu rama (ver decisión pendiente 13).
- **El PR lo abre la persona responsable del cambio, hacia `dev`.** La descripción dice qué cambió, por qué y cómo se probó.
- **Si una herramienta de IA hace el commit, va a nombre de la persona que lo pidió y sin líneas de coautoría de IA** (sin `Co-Authored-By` ni equivalentes). Motivo: la autoría del código es de quien lo entrega y lo defiende (ver decisión pendiente 12).
- **No commitees:** `dist/`, `node_modules/`, capturas de pantalla, scripts temporales, archivos `.env` ni credenciales. Revisá con `git status` y `git diff` antes de cada commit.
- **Antes de commitear,** corré los cuatro pasos de la sección 10.3 (tests, lint, tipos y build).
- **Fin de línea LF.** El repo fuerza LF con `.gitattributes` y `.editorconfig`. En Windows, dejá que el editor respete `.editorconfig` y no conviertas los archivos a CRLF.
- Actualizá tu rama con `dev` cuando haya cambios de otras personas. Si tocás archivos que usa todo el equipo (`App.jsx`, `AdminLayout.jsx`, `admin-panel.css`), avisá: son los que más conflictos generan.
- No toques `backend/` salvo pedido expreso (sección 1.2).

Comandos (iguales en Linux, macOS y PowerShell):

```
git switch dev
git pull
git switch -c feature/nombre-descriptivo
git status
git diff
git add ruta/del/archivo
git commit -m "Mensaje claro en español"
git push -u origin feature/nombre-descriptivo
```

---

## 12. Checklist final

Marcá cada casilla antes de dar el trabajo por terminado. Si algo no aplica, escribí "N/A" y por qué.

**Alcance y permisos**

- [ ] Definí para qué perfiles es el cambio (visita, clienta, colaboradora con/sin permisos, administradora) y los probé.
- [ ] Confirmé que el endpoint existe y quién lo puede usar (`@PreAuthorize` y `SecurityConfig`). No toqué backend (o me lo pidieron de forma explícita).
- [ ] La pantalla no muestra botones que esa persona no puede usar, y maneja el 403.
- [ ] Si falta algo del backend, quedó anotado (no inventé datos ni campos).

**Navegación y estructura**

- [ ] El lugar en el menú es el correcto (`daily` vs `settings`; no agregué un cuarto ítem a la barra inferior) y el nombre del menú coincide con el título de la página.
- [ ] Ruta nueva registrada en `App.jsx` (lazy en el panel) y protegida; actualicé `AdminAccess.test.jsx` si cambió el menú.
- [ ] Busqué un componente existente antes de crear uno; reutilicé `Dialog`, `TabList`, `FilterChips`, `Toast`, `StatusBadge`/`StatusChip`, `DayStrip`, `useApi`, etc.
- [ ] Los archivos están en `features/<zona>/...`; las reglas puras están en `.js` con test; el archivo nuevo de `api/` o regla pura empieza con `// @ts-check`.

**Diseño**

- [ ] Usé tokens (`var(--color-*)`, `--radius*`, `--font-display`), sin colores sueltos nuevos.
- [ ] El `h1` sale de `PageHeading` (un solo `h1` por página) y los títulos de sección siguen la jerarquía.
- [ ] Clases nuevas con prefijo `client-` (sitio) o `admin-` (panel); `zones.test.js` pasa; no usé `sr-only` en el sitio ni `visually-hidden` en el panel sin verificar.
- [ ] Se ve bien a 390 px y a 1280 px; no hay scroll horizontal; nombres y textos largos envuelven.
- [ ] Objetivos táctiles de 44 px; separación mínima entre ellos; elementos fijos suman `env(safe-area-inset-*)` y no se pisan con la barra inferior, el Toast ni la barra de guardado.
- [ ] Los estados se comunican con texto (no solo color); lo seleccionado tiene una marca visible en alto contraste.
- [ ] Animaciones con `prefers-reduced-motion`.

**Interacción**

- [ ] Modal solo si corresponde (4.1); usa `Dialog`/`BookingDialog`; foco inicial con `data-autofocus` en la opción segura; "Volver" con `data-dialog-dismiss`; `busy` mientras guarda; `dirty` si hay campos.
- [ ] Las acciones irreversibles o que notifican a la clienta piden confirmación con consecuencias en palabras llanas; el botón destructivo dice lo que hace y no es el primero.
- [ ] Éxito con `Toast` (panel) o aviso `role="status"` (sitio); error con `role="alert"`, dentro del modal si la acción salió de un modal.
- [ ] Cargando, vacío y error con "Reintentar" resueltos.
- [ ] Pantallas con edición larga: barra de guardado que solo flota con cambios, "Descartar", y `LeaveGuardDialog` con `dirty && !saving`.
- [ ] Si cambia algo que cuenta como pendiente, `refreshPending?.()` y el contador/pestaña/aviso de Hoy coinciden.
- [ ] Pestañas con `TabList` + `role="tabpanel"` y `aria-labelledby`.

**Formularios**

- [ ] Todo campo tiene label visible, tipo y `autoComplete`/`inputMode` correctos; opcionales rotulados.
- [ ] Validación nativa (panel) o `FormField` con mensajes en el lugar (sitio); mensajes dicen cómo arreglarlo.
- [ ] Mientras guarda: botón y campos deshabilitados y texto en gerundio; no se pierde lo escrito si falla.
- [ ] 409 y errores de campo tratados sin reintentos silenciosos.

**Accesibilidad**

- [ ] Nombres accesibles en todo control (botones de ícono, botones repetidos con el nombre de la fila).
- [ ] Probé con teclado: orden, Escape, flechas en pestañas, foco visible, foco que vuelve.
- [ ] Regiones `aria-live` presentes antes del cambio; no hay anuncios duplicados.
- [ ] Contraste AA con los pares `-text`/`-bg`.

**Textos**

- [ ] Español de Uruguay con voseo, tono cercano, "clienta", "profesional", "la estética"; sin jerga técnica, códigos ni UUID (uso `bookingReference`).
- [ ] Fechas y horas con `utils/dates.js` (24 h, hora de Uruguay); montos con `utils/money.js`; sin `Intl`/`toLocale*` sueltos.
- [ ] Estados de reserva desde `bookingStatus.js`; textos de pago desde `paymentSummary`.
- [ ] Oración (no Title Case), plurales correctos, `…` y consistencia con el menú y con otras pantallas.

**Datos y API**

- [ ] Datos con `useApi` (o handler con `try/catch/finally`), con `AbortSignal`; `Promise.allSettled` donde una parte puede fallar.
- [ ] Sin `fetch` directo; sin cachear `/api`; sin guardar datos de clientas en el navegador.
- [ ] Sin `console.log` ni PII en logs; muestro solo los datos necesarios.

**Compatibilidad**

- [ ] Nada que rompa en Safari/iPhone; lo nuevo del navegador, solo como mejora progresiva con guard.
- [ ] No agregué dependencias.

**Pruebas y verificación**

- [ ] Tests nuevos o actualizados por rol y nombre accesible, con la API mockeada a nivel de módulo; fechas fijas.
- [ ] `npm test` en verde (re-corrí lo que falló y luego todo).
- [ ] `npm run lint` sin errores ni advertencias nuevas.
- [ ] `npx tsc -p jsconfig.json --noEmit` sin errores (si toqué `api/`, `booking/`, `utils/` o `useApi`).
- [ ] `npm run build` correcto.
- [ ] Capturas a 390 y 1280 px revisadas para cada perfil afectado (si el cambio es visual), con datos ficticios y fuera del repo.

**Git**

- [ ] Rama `feature/...` o `fix/...` con nombre descriptivo; commits chicos en español, a nombre de quien los pidió y sin líneas de coautoría de IA; sin archivos generados ni capturas; el PR lo abre la persona responsable.

---

## 13. Decisiones pendientes del equipo

Son cosas que el código no deja claras. Cada una es una pregunta para el equipo, con la propuesta que usa esta guía mientras tanto. Cuando se resuelva una, actualizá la guía y borrá la marca "(ver decisión pendiente N)" del texto.

1. **¿Cómo unificamos los modales del sitio y del panel?** El `src/README.md` dice que `components/ui/` tiene un "Dialog del sitio", pero no existe. Hay `Dialog` (panel, `features/admin/components/`) y `BookingDialog` (sitio, `features/booking/components/`) con lógica casi duplicada (foco, `showModal`, backdrop). Propuesta actual: en el sitio usar `BookingDialog`; si hace falta un tercer modal, extraer un `Dialog` común a `components/ui/` en un cambio aparte y corregir el README.
2. **¿Qué vocabulario usamos para los roles?** Conviven "clienta/profesional/la estética" con "Cliente/Colaborador/Administrador" (mapa `roles` de `AdminUsersPage.jsx`, "Panel del colaborador" en `Header.jsx`, "Colaborador" en `AdminProfessionalsPage.jsx`) y "salón" (`LocalRegisterForm.jsx`). Propuesta actual: en pantallas nuevas, clienta, profesional y estética; en "Usuarios y roles", mantener los nombres de rol del backend hasta decidir.
3. **¿Usamos "Salir" e "Ingresar" en todos lados?** Menús y Mi perfil dicen "Salir" e "Ingresar"; la pantalla de activación todavía dice "Iniciar sesión". Propuesta actual: "Salir" e "Ingresar" en todo lo nuevo.
4. **¿Corregimos los controles táctiles menores a 44 px?** Existen chips de filtro de 40 px, `.segmented` de 38 px, la X de los modales de 36 px, el paginador de la tira de días de 40 px y `.user-card__actions .button` de 40 px. Propuesta actual: 44 px en lo nuevo y no tocar lo existente sin un pedido.
5. **¿Cómo validamos los formularios nuevos del sitio?** La validación nativa con `:user-invalid` y `useUserInvalidAria` solo vale en el panel (CSS acotado a `.admin-shell`, hook montado en `AdminLayout`). El sitio usa `noValidate` + `FormField`. Propuesta actual: formularios nuevos del sitio con `FormField` y mensajes propios; evaluar extender `:user-invalid` a `client.css` y montar el hook en `PublicLayout`.
6. **¿Dónde van las pantallas nuevas del panel en el menú?** La barra inferior está llena (3 accesos + "Más"). Propuesta actual: todo lo nuevo va en `settings`; mover algo a `daily` solo con decisión del equipo.
7. **¿Agregamos tokens para los colores sueltos?** Hay hex fuera de tokens en el CSS (`#4a4658`, `#fffaf0`, `#f0c46a`...) y no hay tokens de espaciado. Propuesta actual: no agregar hex nuevos; si falta un color, pedir autorización y sumar un token a `:root` de `index.css`.
8. **¿Migramos los formateadores duplicados y las fechas con `Date` local?** `ApproveBookingDialog.jsx`, `AdminServicesPage.jsx`, `AdminBookingsPage.jsx` y `AdminProfessionalsPage.jsx` tienen `Intl` propios. `bookingUtils.js` y `AdminBookingsPage.jsx` calculan "hoy" y la semana con la zona del dispositivo y no con la de Uruguay. `AdminUsersPage.jsx` copia `normalizeSearch`. Propuesta actual: código nuevo con `utils/`; migrar lo viejo en un cambio aparte, con tests.
9. **¿Qué hacemos con la prop `tone` de `Dialog`?** Agrega una clase que no tiene estilos. Propuesta actual: no usarla; después, definir los tonos (por ejemplo `danger`) o quitar la prop.
10. **¿Activamos Prettier en CI?** Existe `.prettierrc` y `npm run format`, pero no corre en CI y el código no está formateado de forma uniforme. Propuesta actual: no formatear archivos enteros y seguir el estilo del archivo.
11. **¿Versionamos un script de capturas con Playwright?** Hoy no hay uno en el repo ni Playwright como dependencia. Propuesta actual: seguir la receta de 10.4 con el script fuera del repo; evaluar un helper en `scripts/`.
12. **¿Cómo se atribuye un commit hecho con una herramienta de IA?** Propuesta actual: va a nombre de la persona que lo pidió y sin líneas de coautoría de IA (sección 11). Algunas herramientas agregan esas líneas por defecto; hay que desactivarlas. Confirmar que la regla sigue vigente.
13. **¿Qué estilo de mensaje de commit usamos?** El historial mezcla frase simple y `feat(admin): ...`. Propuesta actual: seguir el estilo de los commits de la rama en la que se trabaja.
14. **¿Necesitamos un guard central de permisos por ruta?** Hoy cada `Admin*Page` hace su propio chequeo en `export default`. Propuesta actual: seguir ese patrón; si se suman más permisos, evaluar un guard de ruta compartido.
15. **¿Cómo nombramos los archivos de apoyo del panel?** Las páginas se llaman `Admin<Algo>Page.jsx` (el PWA excluye `**/Admin*` de la precaché), pero los componentes de `features/admin/components/` no llevan ese prefijo y viajan en el mismo chunk que su página. Propuesta actual: mantener la convención; confirmar que ningún componente nuevo del panel debe quedar fuera de la precaché por otra vía.
16. **¿Soportamos modo oscuro y colores forzados?** No existen (no hay `prefers-color-scheme` ni `forced-colors`). Propuesta actual: no agregarlos pantalla por pantalla; si se quieren, hacerlo como trabajo propio sobre los tokens.
17. **¿Sumamos una herramienta de accesibilidad automática?** No hay axe ni Lighthouse en el proyecto. Propuesta actual: revisión manual (10.5) y tests por rol; consultar antes de sumar una dependencia.
18. **¿Las ramas siempre salen de `dev`?** Así se trabaja hoy, pero no hay una regla escrita. Propuesta actual: partir de `dev` y confirmar con el equipo.
19. **¿Qué datos personales ve cada rol en el panel?** La Ley 18.331 se cita en comentarios del código (`vite.config.js`), pero no hay una política escrita de qué datos puede ver cada rol (por ejemplo, el teléfono de la clienta para la colaboradora). Propuesta actual: mostrar lo mínimo y consultar antes de exponer teléfono o correo en una pantalla nueva.

---

## 14. Anexo: mapa rápido de archivos

**Pantallas de referencia (copiá su estructura):**

| Para hacer... | Mirá |
| --- | --- |
| Página de lista con acciones y modales (panel) | `features/admin/pages/AdminPendingPage.jsx` |
| Pantalla de configuración con barra de guardado y aviso al salir | `features/admin/pages/AdminPaymentsPage.jsx`, `AdminAgendaPage.jsx` |
| ABM con modal de formulario `fullscreen` | `features/admin/pages/AdminServicesPage.jsx`, `AdminUsersPage.jsx` |
| Pantalla con pestañas y confirmaciones | `features/admin/pages/AdminProfessionalsPage.jsx` |
| Pantalla "Hoy" con avisos y contadores | `features/admin/pages/AdminHomePage.jsx` |
| Ficha con acciones y estados | `features/admin/pages/AdminBookingsPage.jsx` (`BookingDetail`) |
| Modal de confirmación con motivo | `RejectDialog` en `AdminPendingPage.jsx`, `StaffBookingCancellationDialog.jsx` |
| Modal con tira de días y horarios | `features/admin/components/BookingRescheduleDialog.jsx` |
| Página de lista del sitio | `features/booking/pages/MyBookingsPage.jsx` |
| Página de detalle con estados y acciones (sitio) | `features/booking/pages/BookingDetailsPage.jsx` |
| Flujo de reserva con conflictos y pago | `features/booking/pages/BookingPage.jsx`, `features/catalog/pages/TreatmentDetail.jsx` |
| Formulario con validación propia (sitio) | `features/auth/components/LocalRegisterForm.jsx`, `FormField.jsx` |
| Subida de archivo | `features/booking/components/ProofUpload.jsx` |

**Layouts, rutas y navegación:** `App.jsx`, `main.jsx`, `features/admin/AdminLayout.jsx`, `features/admin/adminNavigation.js`, `features/site/PublicLayout.jsx`, `features/site/navigation/{Header,Footer,ClientBottomNav}.jsx`, `siteLinks.js`, `auth/AuthContext.jsx`, `auth/bookingReturnPath.js`.

**Hooks:** `hooks/{useApi,useBackdropDismiss,useUserInvalidAria,useLeaveGuard,usePageNavigation,useElementWidth,useNow}.js`, `features/admin/{usePendingCount,useConfirm}.js`, `features/booking/hooks/{useMyBookings,useDaysAvailability}.js`, `features/catalog/hooks/usePublicServices.js`.

**Reglas puras y utilidades:** `features/booking/{bookingStatus,bookingState,paymentOptions,availability}.js`, `features/catalog/serviceDisplay.js`, `features/admin/{bookingUtils,professionalAvailability}.js`, `utils/{dates,money,paymentAmounts,remainingTime,text,calendar}.js`, `config/contact.js`.

**API:** `api/httpClient.js`, `api/types.js` y `api/*Api.js`.

**Estilos:** `styles/index.css` (tokens), `client.css`, `admin-panel.css`, `schedule-picker.css`, `admin-{agenda,catalog,professionals,services}.css`, `account.css`, `auth.css`, `booking.css`, `zones.test.js`.

**Tests y herramientas:** `test/setup.js`, `test/fixtures/auth.js`, `vite.config.js` (Vitest, PWA, proxy `/api`), `eslint.config.js`, `jsconfig.json`, `.github/workflows/ci.yml`.

**Reglas del proyecto sin archivo propio:** las secciones 3 a 9 resumen los criterios de diseño del equipo; la sección 11 resume el flujo de trabajo con Git.
