# Estructura del frontend

```
src/
├── App.jsx, main.jsx      Rutas y arranque.
├── features/              Una carpeta por funcionalidad, con sus páginas, componentes, hooks y reglas.
│   ├── site/              Sitio público: layout, cabecera, barra inferior, inicio, preguntas frecuentes.
│   ├── catalog/           Tratamientos y paso 1 de la reserva (día y hora).
│   ├── booking/           Paso 2 de la reserva, «Tu turno», Mis turnos, pago y estados de reserva.
│   ├── account/           Inicio con sesión y perfil de la clienta.
│   ├── auth/              Ingresar, registrarse, activar cuenta y botón de Google.
│   └── admin/             Panel del personal (se descarga aparte, con React.lazy).
├── api/                   Pedidos al backend (httpClient) y contratos tipados con JSDoc (types.js).
├── auth/                  Sesión (AuthContext): la usan todas las funcionalidades.
├── components/ui/         Piezas visuales compartidas (Button, Icon, Dialog del sitio, chips…).
├── components/pwa/        Instalación y aviso de actualización de la app.
├── hooks/                 Hooks genéricos: useApi, useNow, usePageNavigation, useElementWidth.
├── utils/, config/        Fechas, dinero, textos y configuración.
├── styles/                CSS por zona: client.css (sitio), admin-*.css (panel). Ver zones.test.js.
└── test/                  Configuración y datos de prueba.
```

Reglas:

- **Lo nuevo va en la carpeta de su funcionalidad.** Una pantalla de cuponeras, por ejemplo, va en `features/vouchers/`.
- **Una funcionalidad puede importar de `api/`, `auth/`, `components/`, `hooks/` y `utils/`.** Importar de otra funcionalidad se permite cuando es una regla de negocio compartida, por ejemplo `features/booking/bookingStatus.js` desde el panel. Para piezas visuales, mejor moverlas a `components/ui/`.
- **Las reglas puras van en archivos `.js` con test propio**, como `paymentOptions.js` o `bookingStatus.js`. Las páginas solo arman la pantalla.
- **Los tests van al lado del archivo que prueban.**
