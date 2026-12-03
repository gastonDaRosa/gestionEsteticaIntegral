# Issue #25 — Carga de comprobantes de transferencia

Validación del recorrido web en que la clienta presenta el comprobante de una
transferencia y la reserva pasa a revisión.

**Estado: implementado y probado en local; aceptación pendiente de la prueba
manual.** Las pruebas automatizadas de esta página se ejecutaron el 27/11/2026 en
la rama `feature/validarComprobante`. La prueba manual de la sección 6 no se
ejecutó. No cerrar la issue hasta registrarla en la sección 7.

Marcas: **[V]** verificado con pruebas automatizadas, **[P]** pendiente.

## 1. Alcance

- La clienta sube un PDF, JPG, PNG o WebP de hasta 10 MiB para una reserva propia
  por transferencia que espera el comprobante y está dentro de su plazo.
- La subida no aprueba el pago: la reserva pasa a `PENDING_TRANSFER_VALIDATION` y
  el pago queda `PENDING_VALIDATION` hasta la revisión administrativa.
- Se valida la **integridad** del archivo (que sea del formato declarado por su
  contenido y se pueda interpretar completo). No se valida la **autenticidad**
  bancaria: eso lo decide la persona que revisa el comprobante.
- Fuera de alcance: Mercado Pago, revisión administrativa y almacenamiento en
  Azure (ver [issue #24](issue-24-comprobantes-azure.md)).

## 2. Criterios de aceptación y estado

| Criterio | Estado | Prueba |
| --- | --- | --- |
| Una clienta carga un comprobante válido para su reserva elegible y pasa a revisión | [V] | `TransferProofUploadIntegrationTest.rejectedProofsLeaveNoTraceAndTheClientCanRetry`, `httpUploadAcceptsTenMebibytesAndExplainsRejectionsInSpanish` |
| El archivo queda asociado a la operación | [V] | Las mismas: el `PaymentProof` apunta al archivo guardado y su contenido es idéntico |
| Se rechazan archivos vacíos, corruptos, truncados, cifrados o de otro formato | [V] | `TransferProofValidatorTest` (27 casos) y `TransferProofUploadIntegrationTest` |
| Se rechazan reservas ajenas, vencidas, incompatibles y cargas repetidas | [V] | `rejectedProofsLeaveNoTraceAndTheClientCanRetry` (ajena), `notAllowedUploadsAreRejectedWithoutSideEffects` |
| Un rechazo no crea `Payment`/`PaymentProof`, no cambia la reserva ni deja archivos | [V] | Las anteriores comparan reserva, plazo, pagos, comprobantes y carpeta antes y después |
| Fallo del almacenamiento o de la persistencia: rollback y limpieza | [V] | `storageFailureLeavesTheBookingAsItWas`, `persistenceFailureRollsBackAndRemovesTheStoredFile` |
| Ante un error la clienta recibe una respuesta clara y puede reintentar cuando corresponde | [V] | `BookingFollowUp.test.jsx` ("resultado al enviar el comprobante") y `proofUploadErrors.test.js` |
| Carga confirmada y recarga fallida: no se invita a enviarlo otra vez | [V] | `BookingFollowUp.test.jsx` (dos casos) |
| Recorrido completo en el navegador | [P] | Sección 6 |

## 3. Validación del contenido

`TransferProofValidator` deduce el formato del contenido, nunca del nombre ni del
`Content-Type`, y lo interpreta con un lector de ese formato antes de guardar nada.

| Formato | Lector | Comprobaciones adicionales |
| --- | --- | --- |
| PDF | PDFBox | `%%EOF` al final, al menos una página; con contraseña de apertura pide una copia sin contraseña |
| PNG | ImageIO | Cierre `IEND`; decodificación completa sin advertencias |
| JPEG | TwelveMonkeys | Decodificación completa sin advertencias |
| WebP | TwelveMonkeys | Tamaño RIFF coherente con el archivo |

Límites de recursos durante la validación:

- Archivo: 10 MiB (`spring.servlet.multipart.max-file-size`); pedido completo:
  11 MiB, para dejar margen a los encabezados del formulario.
- PDF: 20 páginas y 32 MiB de contenido descomprimido en total; la memoria
  auxiliar de PDFBox queda en RAM y acotada.
- Imágenes: 12 000 px por lado y 50 millones de píxeles (25 millones para WebP).
  Se miden antes de decodificar y se decodifican submuestreadas.

## 4. Respuestas de la API

`POST /api/v1/bookings/{bookingId}/transfer-proof` (multipart, campo `file`).

| Situación | HTTP | `code` |
| --- | --- | --- |
| Comprobante aceptado | 200 | — (devuelve `proofId` y `bookingStatus`) |
| Archivo vacío o formato no admitido | 422 | `INVALID_PROOF` |
| Archivo dañado o incompleto | 422 | `PROOF_UNREADABLE` |
| PDF con contraseña | 422 | `PROOF_PASSWORD_PROTECTED` |
| Imagen con resolución excesiva | 422 | `PROOF_RESOLUTION_TOO_HIGH` |
| PDF con demasiadas páginas o contenido | 422 | `PROOF_TOO_COMPLEX` |
| Más de 10 MiB | 413 | `FILE_TOO_LARGE` |
| Reserva ajena o inexistente | 404 | — |
| Plazo vencido | 422 | `TRANSFER_HOLD_EXPIRED` |
| Otro medio de pago u otro estado (incluye una segunda carga) | 422 | `TRANSFER_PROOF_NOT_ALLOWED` |
| La reserva ya tiene un pago registrado | 409 | `TRANSFER_PROOF_EXISTS` |
| Fallo al guardar el archivo o en la base | 500 | — (mensaje genérico; detalle solo en el log) |

## 5. Comportamiento en la pantalla de la reserva

| Resultado | Qué ve la clienta | Puede reintentar |
| --- | --- | --- |
| Carga aceptada | Estado "Transferencia en revisión" | No hace falta |
| Aceptada, pero falla la recarga de la reserva | "Recibimos tu comprobante…", el estado en revisión y el botón "Actualizar estado" | No se le pide el archivo otra vez |
| Archivo rechazado | El mensaje del servidor | Sí, con otro archivo |
| La reserva ya no lo admite | El mensaje del servidor; se recarga su estado real | No |
| Error del servidor | "No pudimos guardar el comprobante. Intentá nuevamente en unos minutos." | Sí |
| Corte de conexión o tiempo agotado | "No pudimos confirmar si tu comprobante llegó…" y "Actualizar estado" | Después de actualizar |

El frontend corta cada pedido a los 20 s (`REQUEST_TIMEOUT_MS`). Con una conexión
lenta, un archivo grande puede agotar ese tiempo aunque haya llegado: por eso ese
caso pide actualizar el estado antes de reenviar.

## 6. Prueba manual pendiente (local)

Requisitos: backend y frontend locales, una cuenta de clienta, datos bancarios
configurados en Configuración de pagos y un servicio con transferencia habilitada
y seña mayor a cero.

1. Como clienta, reservar ese servicio eligiendo transferencia y abrir el detalle
   de la reserva.
2. Desde la raíz del repositorio, crear una copia truncada del comprobante
   sintético y subirla. Esperado: "No
   pudimos leer el comprobante…" y la reserva sigue esperando el comprobante.

   ```powershell
   $bytes = [IO.File]::ReadAllBytes("docs\pruebas\datos\comprobante-sintetico-issue-24.pdf")
   [IO.File]::WriteAllBytes("$env:TEMP\comprobante-cortado.pdf", $bytes[0..([int]($bytes.Length * 0.6))])
   ```

3. Subir un archivo de texto renombrado a `.pdf`. Esperado: "El archivo debe ser
   PDF, JPG, PNG o WebP".
4. Subir `docs/pruebas/datos/comprobante-sintetico-issue-24.png`. Esperado:
   "Transferencia en revisión" y el comprobante visible en el detalle.
5. Como ADMIN, abrir Pendientes: la reserva aparece con su comprobante y el pago
   sigue sin aprobar.
6. Con otra cuenta de clienta, intentar `POST` sobre la reserva anterior con un
   token propio (Postman). Esperado: 404.

Los casos de fallo al guardar y de recarga fallida después de la carga solo están
cubiertos por pruebas automatizadas: provocarlos a mano requiere interrumpir el
almacenamiento o la red en el momento justo.

## 7. Registro de ejecución

### Pruebas automatizadas — 27/11/2026, rama `feature/validarComprobante`

| Comando | Resultado |
| --- | --- |
| `backend: ./mvnw -o test` (PostgreSQL 16 en Testcontainers) | 395 pruebas, 0 fallos, 0 errores |
| `frontend: npx vitest run` | 383 pruebas en 47 archivos, todas aprobadas |
| `frontend: npx eslint src` | 0 errores (1 aviso previo en `AuthContext.jsx`) |
| `frontend: tsc -p jsconfig.json` (TypeScript 5.6.3 del lockfile, desde la caché local) | Sin diagnósticos |
| `frontend: npx vite build` | Correcto |

Comprobación negativa: al reemplazar temporalmente el borrado del archivo en
`TransferProofService` por una operación sin efecto,
`persistenceFailureRollsBackAndRemovesTheStoredFile` falló mostrando el archivo
residual. El código se restauró antes de continuar.

### Después de integrar `dev` — 28/11/2026, merge `6f02464`

El merge incorporó CU28 (consulta de agenda) y CU29 (registro administrativo de
reservas) desde `dev` (`118e024`). Solo coincidieron con esta rama
`BookingRequestServiceIntegrationTest` y `docs/README.md`, y ambos conservan los
cambios de los dos lados. `dev` no agregó migraciones ni otra vía de carga de
comprobantes: el único endpoint multipart sigue siendo el de la clienta y pasa por
`TransferProofValidator`. CU29 solo registra cobros en efectivo.

| Comando | Resultado |
| --- | --- |
| `backend: ./mvnw -o test` (PostgreSQL 16 en Testcontainers) | 404 pruebas, 0 fallos, 0 errores |
| `frontend: npx vitest run` | 390 pruebas en 48 archivos, todas aprobadas |
| `frontend: npx eslint src` | 0 errores (1 aviso previo en `AuthContext.jsx`) |
| `frontend: tsc -p jsconfig.json` (TypeScript 5.6.3 del lockfile, desde la caché local) | Sin diagnósticos |
| `frontend: npx vite build` | Correcto |
| `git diff --check dev...HEAD` | Sin errores |

### Prueba manual (sección 6)

| Paso | Fecha | Responsable | Resultado observado |
| --- | --- | --- | --- |
| 1 | | | |
| 2 | | | |
| 3 | | | |
| 4 | | | |
| 5 | | | |
| 6 | | | |

## Evidencia complementaria centralizada en #37 — 01/12/2026

Consultar el [registro visual de Azure dev](issue-37-validacion-desplegada.md) y su manifiesto. E03–E05 muestran errores de carga; E02 muestra un comprobante en revisión. No prueban por sí solas ausencia de efectos en backend.

Los estados y pendientes anteriores describen la evidencia de su fecha. Esta adenda incorpora capturas parciales, conserva sus límites y no declara completada la aceptación ni modifica el estado remoto de la issue.
