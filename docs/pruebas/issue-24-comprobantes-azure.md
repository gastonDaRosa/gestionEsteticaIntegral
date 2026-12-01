# Issue #24 — Persistencia y descarga de comprobantes en Azure

Guía de verificación para el ambiente dev de Azure. Reúne la evidencia ya
obtenida, lo comprobado en el repositorio y el procedimiento que falta ejecutar.

**Estado: issue abierta; aceptación pendiente.** La configuración persistente
está registrada por lecturas de Azure, pero falta la prueba funcional. No cerrar
la issue hasta completar la sección 9 con resultados observados. Que la prueba
esté bloqueada por falta de autorización no es un fallo de persistencia.

Esta guía prepara la evidencia para que una persona del equipo la comente
manualmente en la issue. No autoriza publicar comentarios en GitHub ni cambiar
datos o recursos de Azure. Los hashes se registran en la tabla de la sección 9;
no se guardan en la base ni requieren migraciones.

Marcas: **[V]** verificado, **[I]** inferido, **[P]** pendiente.

## Actualización del 01/12/2026

La [evidencia centralizada de #37](issue-37-validacion-desplegada.md#persist01--recuperación-posterior-a-despliegues-existentes)
incorpora descarga legible de un comprobante previo, confirmación del ejecutor
de que sobrevivió a varios despliegues y once runs exitosos de Deploy backend
consultados en GitHub. La persistencia se registra como observación manual
reportada y respaldada; no se repite el despliegue. E19 acredita la descarga anónima denegada (401) sobre el endpoint real.
Falta la prueba autenticada de una cuenta sin permiso. El intento blob previo
se conserva como no concluyente.
Las secciones originales siguientes conservan el estado de sus fechas.

## 1. Criterios de aceptación y estado

| Criterio | Estado | Fuente |
| --- | --- | --- |
| La aplicación guarda los comprobantes en almacenamiento persistente | [V] configuración (23/11 y 24/11); [P] prueba funcional | Secciones 2 y 3 |
| ADMIN recupera un comprobante real, íntegro y legible | [P] | Sección 8, pasos 4–5 |
| Sin sesión no se puede descargar | [V] 401 con identificador ficticio (23/11); [P] con un comprobante real | Sección 2; sección 8, paso 6 |
| Un usuario autenticado sin permiso sobre ese comprobante no puede descargarlo | [P] | Sección 8, paso 6 |
| El mismo archivo sigue disponible después de un reinicio o despliegue | [P] | Sección 8, pasos 7–9 |
| Restauración desde backup | Fuera de alcance; backup configurado, restauración no probada | Sección 2 |

## 2. Evidencia del 23/11/2026 — lectura de Azure

Consultas de solo lectura con Azure CLI realizadas el 23/11/2026 a las 17:30 UTC
(14:30 en Uruguay). Es evidencia **fechada**: no se repitió al preparar esta guía
y no reemplaza la prueba funcional. El reporte completo, con los comandos
ejecutados, se conserva fuera del repositorio
(`REPORTE_ISSUE_24_AZURE_COMPROBANTES_2026-11-23.md`).

| Elemento | Observado el 23/11 |
| --- | --- |
| Container App | `estetica-backend`, entorno `estetica-env-std` |
| Revisión activa | `estetica-backend--0000024`, Healthy, 100 % del tráfico, modo Single |
| Imagen | `estetica-backend:8b96455279e6298bdbf3752cd56b09b781b4d466` |
| Volumen | `receipts-vol`, tipo AzureFile, storageName `receipts` |
| Montaje | `/app/uploads/receipts` → `receipts-vol` |
| `RECEIPTS_STORAGE_PATH` en la Container App | Sin override. [I] El proceso usa el valor del Dockerfile (inferencia del 23/11, no se leyó el entorno del proceso) |
| Escalado | minReplicas = 1, maxReplicas = 1 |
| Almacenamiento del entorno | `receipts` → cuenta `esteticafront`, share SMB `comprobantes`, ReadWrite |
| Share | Cuota 5 GiB; borrado recuperable de shares por 14 días |
| Azure Backup | Share protegido en `vault-mwe62slz`; último backup completado el 22/11 a las 19:38 UTC |
| Descarga sin sesión | `GET /api/v1/admin/transfers/{uuid ficticio}/file` → 401 |

Conclusión de esa revisión: la configuración usa Azure Files y no se confirma la
hipótesis de almacenamiento solo efímero. No se subió, descargó ni reinició nada.

## 3. Evidencia del 24/11/2026 — nueva lectura de Azure

Consultas de solo lectura realizadas por Codex el 24/11/2026 con
`az containerapp show` y `az containerapp env storage list`, con proyecciones
que excluyen claves de la cuenta de almacenamiento. No se subió, descargó ni
reinició nada. Es configuración observada, **no** una prueba funcional.

| Elemento | Observado el 24/11 |
| --- | --- |
| Revisión | `estetica-backend--0000024` |
| Imagen | `estetica-backend:8b96455279e6298bdbf3752cd56b09b781b4d466` |
| Volumen | `receipts-vol`, tipo AzureFile, storageName `receipts` |
| Montaje | `/app/uploads/receipts` |
| `RECEIPTS_STORAGE_PATH` en la Container App | Sin override. [I] Igual que el 23/11: el proceso usaría el valor del Dockerfile |
| Almacenamiento del entorno | `receipts` → `esteticafront/comprobantes`, ReadWrite |

Esa lectura no registró salud, estado de ejecución ni reparto de tráfico de las
revisiones. El paso 1 de la sección 8 los incluye para la prueba funcional.

## 4. Verificaciones en el repositorio — 24/11/2026

Lectura del código en `8b96455`, el mismo SHA que la imagen observada el 23/11
y el 24/11.

- [V] `backend/Dockerfile` define `RECEIPTS_STORAGE_PATH=/app/uploads/receipts`,
  crea esa carpeta y ejecuta como usuario `app`. Los permisos de un volumen SMB
  montado no dependen de esa propiedad: la escritura se prueba subiendo un archivo.
- [V] `application.yml` enlaza `app.integrations.receipts-storage-path` con
  `RECEIPTS_STORAGE_PATH` (por defecto `./uploads/receipts`).
- [V] `TransferProofService.upload` guarda el archivo como `<uuid>.<ext>` en esa
  carpeta y persiste la **ruta absoluta** en `payment_proofs.file_reference`. Solo
  admite un comprobante por reserva, con la reserva en `PENDING_PAYMENT` y el plazo
  vigente. Archivos de hasta 10 MB, con firma PDF, JPEG, PNG o WebP.
- [V] `TransferReviewController` expone `GET /api/v1/admin/transfers/{proofId}/file`
  con `hasRole('ADMIN')`. En `8b96455` es el único endpoint que entrega el
  archivo, así que en ese endpoint un usuario autenticado sin rol ADMIN debería
  recibir 403. Eso no significa que todo usuario no ADMIN carezca de acceso a
  cualquier comprobante en versiones posteriores: ver la sección 6.
- [V] `TransferReviewService.content` lee el archivo de cualquier comprobante,
  sin importar el estado de revisión ni el de la reserva.
- [V] Si el archivo no existe en disco, la descarga responde **500** con
  "Ocurrió un error inesperado" y el backend registra `Error no controlado` con la
  causa `No se pudo leer el comprobante`.
  No hay un código específico de archivo ausente.
- [V] Al vencer el plazo de validación (`transfer-validation-hold-hours`, 24 h),
  la reserva pasa a `EXPIRED` y deja de figurar en Pendientes. El archivo no se
  borra y ADMIN puede seguir descargándolo por API con su `proofId`.
- [V] El visor de Pendientes descarga el archivo como `comprobante-<proofId>.<ext>`,
  lo que permite registrar el `proofId` sin consultar la base.
- [V] `.github/workflows/deploy-backend.yml` solo ejecuta
  `az containerapp update --image`. [I] Ese comando conserva los volúmenes de la
  plantilla actual; se comprueba en el paso 8 tras cualquier despliegue.
- [V] El repositorio no versiona la infraestructura del volumen. Eso no prueba
  que el volumen no exista: la sección 2 lo registra en Azure.

## 5. Cómo interpretar las respuestas

Aplica al endpoint ADMIN `GET /api/v1/admin/transfers/{proofId}/file` de la
imagen `8b96455`.

| Respuesta | Significado probable | Acción |
| --- | --- | --- |
| 200 y mismo SHA-256 | Archivo íntegro | Registrar |
| 200 y SHA-256 distinto | Archivo alterado o se descargó otro comprobante | Detener y revisar `proofId` |
| 401 | Sin sesión o token vencido | Esperado solo en la prueba sin sesión |
| 403 | Sesión válida sin rol ADMIN | Esperado en la prueba sin permiso sobre este endpoint |
| 404 "Comprobante no encontrado" | El `proofId` no existe en la base | Revisar el identificador |
| 500 "Ocurrió un error inesperado" | Puede ser un archivo ausente u otro error | Revisar el log y el montaje antes de concluir |

Ante un 500, no atribuirlo automáticamente al disco efímero. Registrar la
respuesta, la revisión, el montaje y la línea del log, y mantener la issue abierta.

## 6. Endpoint según la versión desplegada

Antes de la prueba, registrar la imagen desplegada (paso 1) y elegir los
endpoints que corresponden a esa versión:

- **Imagen `8b96455`** (la observada el 23/11 y el 24/11): solo existe el
  endpoint ADMIN de la sección 5. La prueba de rechazo autenticado usa una
  cuenta sin rol ADMIN y espera 403.
- **Versiones que incorporen la consulta compartida de comprobantes** (no
  desplegadas al 24/11): clientes y colaboradores pueden tener acceso a sus
  propios comprobantes. La prueba de rechazo debe usar un usuario sin permiso
  sobre **ese** comprobante (otra cuenta cliente o un colaborador de otro
  profesional), no cualquier usuario no ADMIN. Esas versiones exponen:

  | Endpoint | Quién lo obtiene (200) | Sin permiso sobre ese comprobante | Sin sesión |
  | --- | --- | --- | --- |
  | `GET /api/v1/admin/transfers/{proofId}/file` | ADMIN | 403 (cualquier rol no ADMIN) | 401 |
  | `GET /api/v1/transfer-proofs/{proofId}/file` | ADMIN, la clienta de la reserva y el colaborador de su profesional | 404 "Comprobante no encontrado" (no revela si existe) | 401 |

  En ambos, si el comprobante existe pero falta su archivo, la respuesta es
  404 con `code` `PROOF_FILE_MISSING` y el backend registra
  `Falta el archivo del comprobante <proofId>`. Ante esa respuesta, revisar el
  montaje y mantener la issue abierta; no atribuirla automáticamente al disco
  efímero. Confirmar con el paso 1 que la imagen desplegada es la que incluye
  estos endpoints antes de usarlos.

## 7. Requisitos antes de la prueba funcional

Autorizaciones, registradas antes de empezar, con responsable y fecha:

1. **Escribir datos de prueba en dev**: crear una reserva y subir un comprobante.
   Modifica la base compartida y ocupa un horario hasta su vencimiento.
2. **Reiniciar o desplegar** el backend en una ventana acordada con el equipo.
3. **Limpieza posterior**: acuerdo aparte; esta guía no borra datos ni archivos.

Datos y accesos:

- Cuenta CUSTOMER de prueba con correo no real, sin datos personales ni bancarios.
- Cuenta ADMIN existente para descargar desde Pendientes.
- Usuario autenticado **sin permiso sobre el comprobante de prueba**, según la
  versión desplegada (sección 6). Con la imagen `8b96455` puede ser la misma
  cuenta CUSTOMER; con versiones posteriores debe ser otra cuenta cliente o un
  colaborador de otro profesional.
- Servicio con transferencia habilitada e importe anticipado positivo, y un
  horario de prueba que no afecte a clientes reales.
- Comprobante sintético en PNG o PDF de menos de 10 MB, sin datos bancarios reales
  (ver 7.1).
- Persona con Azure CLI y permiso de lectura para registrar revisión y montaje,
  y con permiso para el reinicio o despliegue si se autoriza.

[I] Crear la reserva puede generar notificaciones al correo del cliente de
prueba; por eso debe ser un correo controlado por el equipo o no entregable.

### 7.1 Datos sintéticos versionados

Los archivos están en [`datos/`](datos/). Dicen "COMPROBANTE SINTETICO DE
PRUEBA … SIN VALOR", con monto 0,00 y sin cuenta, nombre ni banco reales. Se
generaron con Pillow el 24/11/2026; los hashes de abajo son los de los archivos
versionados y sirven como SHA-256 del original (paso 2).

| Archivo | Tamaño | SHA-256 |
| --- | --- | --- |
| `comprobante-sintetico-issue-24.png` | 24 396 bytes | `2C28588E3A81A4E14FFE68DF220D758E71788C6D3763ADFE27C329025DCE2990` |
| `comprobante-sintetico-issue-24.pdf` | 38 469 bytes | `76DA05D0DFF90799B90550FDD799E317651428141DE035A5956B7D55F4AFA2E4` |

Usar uno solo (preferentemente el PNG) y confirmar el hash antes de subirlo; si
no coincide, el archivo cambió y debe registrarse el hash nuevo:

```powershell
Get-FileHash .\docs\pruebas\datos\comprobante-sintetico-issue-24.png -Algorithm SHA256
```

### 7.2 Guion de ejecución

Pensado para una sesión de unos 30 minutos más la ventana de reinicio. Cada
paso remite a la sección 8 y se registra en la sección 9.

| # | Quién | Acción | Escribe en dev | Si falla |
| --- | --- | --- | --- | --- |
| 1 | Persona con Azure CLI | Paso 1: revisión, salud, tráfico, imagen y montaje | No | Detener si hay más de una revisión con tráfico |
| 2 | Quien ejecuta | Paso 2: hash del archivo de 7.1 | No | Registrar el hash nuevo |
| 3 | CUSTOMER de prueba | Paso 3: reserva por transferencia y subida | **Sí (autorización 1)** | Registrar la respuesta; no reintentar con otra reserva sin avisar |
| 4 | ADMIN | Pasos 4–5: descarga y hash | No | Ver sección 5 |
| 5 | Sin sesión y usuario sin permiso | Paso 6: rechazos | No | Si se obtiene el archivo, detener y reportar como fallo de autorización |
| 6 | Responsable acordado | Paso 7: reinicio o despliegue | **Sí (autorización 2)** | No repetir sin acordarlo |
| 7 | Persona con Azure CLI | Paso 8: estado posterior | No | Detener si cambió el montaje |
| 8 | ADMIN | Paso 9: segunda descarga y hash | No | Ver sección 5; no cerrar la issue |
| 9 | Quien ejecuta | Paso 10: texto de evidencia | No | — |

La subida del paso 3 y el reinicio o despliegue del paso 7 son las únicas
escrituras. Sin las autorizaciones 1 y 2 registradas no se ejecutan, y ningún
resultado de pruebas locales (Testcontainers) sustituye este guion: esas pruebas
no usan Azure Files.

## 8. Procedimiento pendiente

No registrar tokens, claves ni el contenido del comprobante. No navegar el
contenido del share: contiene comprobantes reales de clientes. Completar los
pasos 2 a 9 dentro de las 24 h de validación; si no, usar la descarga por API
del paso 5 con el `proofId` registrado.

1. **Estado inicial (solo lectura).** Registrar imagen, volumen y montaje de la
   plantilla:

   ```powershell
   az containerapp show -g gestion-estetica-integral -n estetica-backend --query "{latestReady:properties.latestReadyRevisionName,image:properties.template.containers[0].image,volumes:properties.template.volumes,mounts:properties.template.containers[0].volumeMounts}" -o json
   ```

   `latestReadyRevisionName` no siempre es la revisión que atiende los pedidos.
   Registrar también qué revisiones están activas, su salud y su tráfico:

   ```powershell
   az containerapp revision list -g gestion-estetica-integral -n estetica-backend --query "[].{name:name,active:properties.active,health:properties.healthState,running:properties.runningState,traffic:properties.trafficWeight,replicas:properties.replicas,created:properties.createdTime}" -o table
   ```

   La revisión de la prueba es la activa, sana y con 100 % del tráfico. Si hay
   más de una revisión con tráfico, detenerse: no se puede saber cuál atendió
   cada pedido. Anotar la fecha y hora de la consulta; lo que se deduzca del
   entorno del proceso (por ejemplo, la ruta efectiva de almacenamiento) se
   registra como inferencia fechada.

2. **Hash del original.** Antes de subirlo:

   ```powershell
   Get-FileHash .\comprobante-sintetico.png -Algorithm SHA256
   ```

3. **Subida (requiere autorización 1).** Como CUSTOMER de prueba, crear la reserva
   por transferencia y subir el archivo desde `/mis-turnos/<bookingId>`. Registrar
   el `bookingId` de la URL y el estado "Transferencia en revisión".
4. **Descarga ADMIN.** En `/admin/pendientes`, usar "Ver comprobante" y luego
   "Descargar comprobante". Si la versión desplegada incluye el menú
   Comprobantes (`/admin/comprobantes`), también sirve desde ahí, aunque la
   reserva ya no esté pendiente. Con la imagen `8b96455` el nombre del archivo es
   `comprobante-<proofId>.<ext>`, que trae el `proofId`. Calcular su SHA-256 y
   comprobar que coincide con el original y que se abre correctamente:

   ```powershell
   Get-FileHash "$env:USERPROFILE\Downloads\comprobante-<proofId>.png" -Algorithm SHA256
   ```
5. **Descarga ADMIN por API (alternativa).** Sirve aunque la reserva ya no figure
   en Pendientes (por ejemplo, si venció o ya se revisó). En la consola del
   navegador, con sesión ADMIN en el frontend, reemplazar `<API>` por la URL base
   de la API (`VITE_API_BASE_URL` del build de Azure, termina en `/api/v1`) y
   `<proofId>` por el registrado:

   ```js
   const r = await fetch('<API>/admin/transfers/<proofId>/file',
     { headers: { Authorization: `Bearer ${localStorage.getItem('authToken')}` } });
   const data = r.ok ? await r.arrayBuffer() : null;
   const sha256 = data && [...new Uint8Array(await crypto.subtle.digest('SHA-256', data))]
     .map((b) => b.toString(16).padStart(2, '0')).join('').toUpperCase();
   ({ status: r.status, type: r.headers.get('content-type'), bytes: data?.byteLength, sha256 });
   ```

   El resultado muestra solo el estado HTTP, el tipo, el tamaño y el SHA-256 en
   mayúsculas, el mismo formato que `Get-FileHash`. No imprime el token ni el
   contenido; no copiar el token ni pegarlo en la evidencia. Para comprobar además
   que el archivo se abre, guardarlo con el visor o ejecutar después en la misma
   consola:

   ```js
   const a = document.createElement('a');
   a.href = URL.createObjectURL(new Blob([data], { type: r.headers.get('content-type') }));
   a.download = 'comprobante-<proofId>'; a.click();
   ```

   y calcular `Get-FileHash` sobre el archivo descargado.
6. **Rechazos.** Con el mismo `proofId` y el endpoint de la versión desplegada
   (sección 6):
   - Sin sesión (el `fetch` anterior sin el header `Authorization`): esperar 401.
   - Con un usuario autenticado sin permiso sobre ese comprobante: con la imagen
     `8b96455`, una cuenta sin rol ADMIN en el endpoint ADMIN, que debe recibir
     403 y ningún archivo.
7. **Reinicio o despliegue (requiere autorización 2).** Ejecutarlo con el mecanismo
   acordado. Cerrar sesión en el navegador no cuenta. Opciones, ninguna ejecutada:
   - Reinicio de la revisión activa:
     `az containerapp revision restart -g gestion-estetica-integral -n estetica-backend --revision <revisión>`.
   - Despliegue del workflow `deploy-backend.yml`, que crea una revisión nueva y
     prueba además que el despliegue conserva el montaje.
8. **Estado posterior (solo lectura).** Repetir las dos consultas del paso 1 y
   confirmar qué revisión atiende el tráfico, su salud, el mismo volumen y el
   mismo `mountPath`. Tras un reinicio, la revisión puede ser la misma; tras un
   despliegue, debe ser una nueva.
9. **Segunda descarga.** Repetir el paso 4 (o 5) con el mismo `proofId` y comparar
   el SHA-256 con el original.
10. **Resultado.** Si los hashes coinciden y los rechazos se cumplen, preparar el
    texto con la tabla de la sección 9 para que una persona del equipo lo comente
    manualmente en la issue. Si algo falla, mantenerla abierta con la respuesta
    observada, el log, la revisión y el montaje (sección 5).

No borrar shares, archivos ni backups para simular pérdidas. No cambiar el estado
de reservas ni crear comprobantes para corregir referencias faltantes.

## 9. Registro de evidencia

Completar una fila por paso ejecutado. Fecha y hora en Uruguay; las de Azure en UTC.
En "Revisión", anotar la revisión activa con tráfico, su salud y su porcentaje
de tráfico (por ejemplo, `--0000024`, Healthy, 100 %).

| Paso | Fecha y hora | Responsable | Revisión | bookingId | proofId | SHA-256 original | SHA-256 descargado | HTTP | Resultado |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1. Estado inicial |  |  |  | — | — | — | — | — |  |
| 2. Hash original |  |  | — | — | — |  | — | — |  |
| 3. Subida |  |  |  |  |  | — | — |  |  |
| 4/5. Descarga ADMIN |  |  |  |  |  |  |  |  |  |
| 6. Sin sesión |  |  |  |  |  | — | — |  |  |
| 6. Sin permiso sobre el comprobante |  |  |  |  |  | — | — |  |  |
| 7. Reinicio/despliegue |  |  |  | — | — | — | — | — |  |
| 8. Estado posterior |  |  |  | — | — | — | — | — |  |
| 9. Segunda descarga ADMIN |  |  |  |  |  |  |  |  |  |

Autorizaciones registradas:

| Autorización | Otorgada por | Fecha | Alcance |
| --- | --- | --- | --- |
| Datos de prueba en dev |  |  |  |
| Reinicio o despliegue |  |  |  |
| Limpieza de datos de prueba |  |  |  |

## Evidencia complementaria centralizada en #37 — 01/12/2026

Consultar el [registro visual de Azure dev](issue-37-validacion-desplegada.md) y su manifiesto. E01/E02 muestran acceso y visor; no prueban descarga efectiva, permisos por servidor ni persistencia tras reinicio.

Los estados y pendientes anteriores describen la evidencia de su fecha. Esta adenda incorpora capturas parciales, conserva sus límites y no declara completada la aceptación ni modifica el estado remoto de la issue.

### Descarga legible de comprobante previo — 01/12/2026

El usuario aportó E07 (visor aceptado en Agenda) y E08 (descarga desde Azure dev
y PNG abierto), disponibles en el [registro de #37](issue-37-validacion-desplegada.md#e08--descarga-desde-azure-y-archivo-abierto).
Informó que el comprobante fue cargado antes de varios despliegues. La descarga
y lectura quedan respaldadas visualmente; falta vincular fecha de carga,
reserva/comprobante y despliegue intermedio, y registrar la denegación de acceso
sin permiso. No se compararon bytes con el original. No se requiere otro
despliegue si puede documentarse la secuencia histórica. Esta adenda actualiza
la evidencia disponible sin reescribir los resultados fechados del 23/24 de noviembre.

### Acceso anónimo denegado — 01/12/2026

[P02/E19 en #37](issue-37-validacion-desplegada.md#p02--descarga-sin-sesión-denegada-por-el-servidor)
muestra GET /api/v1/transfer-proofs/66a16d20-2780-4bdb-86f9-018cf7a67771/file
respondido con HTTP 401 y application/problem+json. La cabecera Date indica
01/12/2026 19:36:12 GMT. Se actualiza la evidencia de autenticación sin alterar
los resultados históricos de las secciones anteriores. Queda pendiente la
denegación con una cuenta autenticada sin permiso sobre ese comprobante.
