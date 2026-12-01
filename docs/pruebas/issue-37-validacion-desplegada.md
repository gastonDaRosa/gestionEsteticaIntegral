# Issue #37 — Evidencia visual en Azure dev y pendientes de aceptación

Registro: 01/12/2026, America/Montevideo.
Rama de preparación: qa/documentacionReservaConComprobantes.

**Estado: evidencia parcial. No acredita el cierre de la issue #37.**
El registro reúne 19 capturas de comprobantes, Mercado Pago, efectivo, un
intento no concluyente de acceso y una descarga API anónima denegada con 401. Fueron aportadas por el usuario, quien
confirmó Azure dev para la aplicación.
Esta preparación organiza evidencia existente: no ejecutó recorridos en Azure,
no creó reservas y no consultó ni modificó su base de datos.

## 1. Versión y procedencia

- El usuario informó «Azure dev y la última versión actual de dev».
- GitHub consultado el 01/12/2026: punta de dev
  82cfea5ac8ce83dca140b74f033645feef61d4bc.
- Los últimos workflows exitosos de despliegue de frontend y backend en dev
  corresponden a cf9169440e0818901f6d61ff50944f23e1854df7:
  [frontend](https://github.com/pablogallardoORT/gestion-estetica-integral/actions/runs/46548427913)
  y [backend](https://github.com/pablogallardoORT/gestion-estetica-integral/actions/runs/46548427540).
- El commit posterior 82cfea5 cambia documentación y plantillas de infraestructura,
  sin cambios en las carpetas de la aplicación. Los workflows filtran por rutas.
- No se consultó la revisión activa de Azure ni la versión del navegador.
  Los workflows identifican el último despliegue registrado, no prueban por sí
  solos qué versión atendió cada captura. Falta confirmar esa correspondencia.
- La fecha de incorporación es 01/12/2026. La hora exacta de captura y el navegador
  no quedaron registrados. Las fechas de turnos/envío/revisión visibles no son
  necesariamente la fecha de captura.
- Los hashes del [manifiesto](evidencia/issue-37/manifest.json) verifican la
  integridad de estas imágenes; **no** son hashes de comprobantes descargados
  y no acreditan persistencia de Azure Files.
- Se excluyeron las dos imágenes de búsqueda de clientes y constancia de seña
  del alta administrativa: pertenecen a otro incremento.

## 2. Inventario y resultado observado

Las referencias de reserva son los códigos abreviados visibles en la interfaz,
no UUID completos. No unir capturas de reservas diferentes como si fueran el
antes/después de una misma operación.

| Evidencia | Caso / issue | Resultado visible | Límite |
| --- | --- | --- | --- |
| E01 | Consulta posterior a aprobación; #24/#26 | Agenda muestra reserva 724FC96D confirmada, pago aprobado y «Ver comprobante». | E07 complementa con el visor aceptado; la referencia no se ve dentro del visor. No se capturó la operación de aprobación. |
| E02 | Consulta desde historial; #24/#25/#26 | Reserva F94F0D3A en revisión; visor abierto con comprobante sintético y botón de descarga. | No acredita descarga efectiva ni comparación de bytes. |
| E03 | Archivo dañado/incompleto; #25 | Reserva 3F8DD04A; comprobante-cortado.pdf; mensaje de archivo dañado o incompleto. | No acredita por sí sola ausencia de registros o efectos en backend. |
| E04 | Formato/contenido no admitido; #25 | Misma reserva; falso.pdf; mensaje que enumera PDF, JPG, PNG y WebP. | El archivo original y su contenido no se adjuntaron; la extensión .pdf no demuestra qué bytes se enviaron. |
| E05 | Límite de tamaño; #25 | Misma reserva; comprobante-grande.png; mensaje de tamaño superior a 10 MB y estado pendiente. | No registra tamaño exacto ni respuesta HTTP; no demuestra el control del servidor. |
| E06 | Rechazo trazable; #26 | F94F0D3A muestra responsable, motivo, fecha de revisión, comprobante rechazado y reserva cancelada. | No muestra el estado del pago, la auditoría persistida ni la disponibilidad del horario liberado. |
| E07 | Comprobante aceptado desde Agenda; #24 | Visor abierto, estado Aceptado y archivo visible en una semana de noviembre. | No muestra el código de reserva ni la fecha de subida. |
| E08 | Descarga efectiva; #24 | Historial del navegador con origen Azure dev y PNG abierto en el visor de archivos. | No muestra permisos, fecha de subida, revisión activa ni comparación binaria con el original. |

E02 y E06 comparten la referencia F94F0D3A: documentan visualmente la reserva
en revisión y posteriormente rechazada. La acción de confirmar el rechazo no
fue capturada. E01 corresponde a otra reserva.
La solicitud vencida que también aparece en E06 no demuestra revisión tardía.

### E01 — Acceso al comprobante desde Agenda

![E01: Acceso al comprobante desde Agenda](evidencia/issue-37/capturas/01-agenda-turno-confirmado-ver-comprobante.png)

### E02 — Visor de comprobante en revision desde el historial

![E02: Visor de comprobante en revision desde el historial](evidencia/issue-37/capturas/02-historial-visor-y-descarga-comprobante.png)

### E03 — Mensaje de archivo danado o incompleto

![E03: Mensaje de archivo danado o incompleto](evidencia/issue-37/capturas/03-rechazo-archivo-danado-o-incompleto.png)

### E04 — Mensaje de formato no admitido para falso.pdf

![E04: Mensaje de formato no admitido para falso.pdf](evidencia/issue-37/capturas/04-rechazo-contenido-no-admitido-falso-pdf.png)

### E05 — Mensaje de archivo mayor al limite indicado de 10 MB

![E05: Mensaje de archivo mayor al limite indicado de 10 MB](evidencia/issue-37/capturas/05-rechazo-archivo-mayor-a-10-MB.png)

### E06 — Responsable, motivo y estados del rechazo

![E06: Responsable, motivo y estados del rechazo](evidencia/issue-37/capturas/06-rechazo-responsable-motivo-y-estados.png)

### E07 — Comprobante aceptado abierto desde Agenda

![E07: Comprobante aceptado desde Agenda](evidencia/issue-37/capturas/07-agenda-comprobante-aceptado-abierto.png)

### E08 — Descarga desde Azure y archivo abierto

![E08: Descarga desde Azure y archivo abierto](evidencia/issue-37/capturas/08-descarga-azure-comprobante-abierto.png)

El usuario confirmó que utilizó una reserva previa y que hubo varios despliegues
desde la carga del comprobante. E07/E08 respaldan visualización y descarga legible.
El archivo visible se llama comprobante-d6f92be8-6f56-4557-ae3d-1ab2b712f77e.png.
Su asociación exacta con la reserva y la fecha de carga no está expuesta en estas
imágenes. Registrar esa relación y el despliegue intermedio para completar la
trazabilidad temporal; no es necesario repetir un despliegue si esa evidencia
histórica puede vincularse. La comparación SHA-256 con el original es adicional:
la issue #24 exige lectura posterior, no expresamente un hash.

### MP01 — Orden de prueba acreditada, evidencia aportada por el usuario

El [evento order.processed](evidencia/issue-37/mercado-pago-order-processed-2026-12-01.json)
registra modo de prueba (live_mode=false), UYU 900.00 y estado processed/accredited.

| Referencia | Valor |
| --- | --- |
| Reserva / external_reference | b452f839-f7dc-45de-869f-603ee94552f2 |
| Orden | ORDTST01M8SC0NH9S2GJM3CBK3SZ51G5 |
| Pago de Orders | PAY01M8SC5MRTMBP4JBAHMCABMWP1 |
| Referencia de pago | 191613624083 |
| Fecha del evento | 01/12/2026 17:59:18 UTC, equivalente a 14:59:18 en Uruguay |
| Total pagado | UYU 900.00 |

El [detalle del panel transcrito](evidencia/issue-37/mercado-pago-detalle-panel-2026-12-01.json)
indica orden de prueba, tarjeta de crédito, recurso acreditado y «Estado de la
solicitud: 201 OK», con horario 01/12/2026 14:56:35 GMT-3.
Ese horario corresponde al detalle de la solicitud, no al date_created del evento.

**E11 confirma la entrega del webhook con HTTP 200 — Entregado**, acción
order.processed y la misma orden ORDTST01M8SC0NH9S2GJM3CBK3SZ51G5.
Muestra como destino el backend de Azure Container Apps y la ruta
/api/v1/webhooks/mercado-pago/orders. La entrega figura a las 14:59:18 del
01/12/2026; el panel no imprime la zona en ese detalle.

El 201 de E09 corresponde a la solicitud del pago; el 200 de E11 corresponde
a la entrega de la notificación. La recepción HTTP exitosa no prueba por sí
sola que la transacción interna haya confirmado el pago y la reserva.
E13 complementa esa entrega: Agenda muestra la reserva B452F839 con turno
confirmado, medio Mercado Pago y pago aprobado. El código abreviado coincide
con el prefijo del external_reference b452f839-f7dc-45de-869f-603ee94552f2.
Queda así documentada la secuencia de evidencias: orden acreditada → webhook
entregado → resultado final visible en la app. No se observó directamente
la transacción en BD ni se capturó el retorno del navegador. No se consultó
la API de MP ni se procesó el JSON para modificar datos.

| Evidencia | Papel en MP01 | Observación |
| --- | --- | --- |
| E09 | Principal | Orden de prueba acreditada y body del evento; coincide con el JSON aportado. |
| E10 | Complementaria | La orden aparece procesada en el listado de pagos. El listado muestra R$ mientras el body declara UYU; se conserva la discrepancia visual y se registra UYU 900.00 como dato del evento, sin asumir conversión ni error en el cobro. |
| E11 | Principal | Entrega HTTP 200 a la URL del backend, misma orden y referencia de reserva. |
| E12 | Complementaria | Diez éxitos y cero errores en el período/filtros visibles; no representa todos los envíos históricos ni prueba idempotencia. |
| E13 | Principal | Agenda: reserva B452F839 confirmada, medio Mercado Pago y pago aprobado. El código abreviado enlaza con la referencia de MP01. |

### E09 — Detalle de orden de prueba acreditada

![E09: Detalle de orden de prueba acreditada](evidencia/issue-37/capturas/09-mp-detalle-orden-acreditada.png)

### E10 — Listado de pagos de prueba procesados

![E10: Listado de pagos de prueba procesados](evidencia/issue-37/capturas/10-mp-listado-pagos-de-prueba.png)

### E11 — Notificacion order.processed entregada al backend con HTTP 200

![E11: Notificacion order.processed entregada al backend con HTTP 200](evidencia/issue-37/capturas/11-mp-webhook-entregado-http-200.png)

### E12 — Listado de notificaciones con diez entregas exitosas en el rango visible

![E12: Listado de notificaciones con diez entregas exitosas en el rango visible](evidencia/issue-37/capturas/12-mp-historial-webhooks-entregados.png)

### E13 — Reserva confirmada y pago aprobado en Agenda

![E13: Reserva B452F839 confirmada con pago aprobado por Mercado Pago](evidencia/issue-37/capturas/13-mp-reserva-confirmada-pago-aprobado.png)

### EF01 — Efectivo aprobado sin registrar el cobro

E17 muestra la reserva 94A35D2B confirmada en ADMIN y cliente. ADMIN conserva
«Medio de pago: Efectivo en el local» y «Estado del pago: Se paga en efectivo al
asistir». El cliente ve el turno confirmado y el importe que pagará en el local.
Esto respalda visualmente la regresión de aprobación sin cobro. La ausencia de
una fila Payment se prueba en el caso automatizado local, no mediante la imagen.

E16 muestra la misma reserva confirmada en ADMIN y todavía pendiente en cliente.
E17 muestra ambas vistas actualizadas; no se registró si hubo recarga o navegación.
No se atribuye a actualización automática ni se demuestra un defecto persistente.

E14 corresponde a otra solicitud en efectivo rechazada. No sustituye la prueba
de rechazo de transferencia de E06. La agenda no ofrece por sí sola prueba de
disponibilidad: el selector «Ver horarios libres» está apagado y hay otros servicios
y profesionales. E15 es contexto adicional, sin código de reserva ni estado del pago.

Observación de interfaz: en la vista del cliente permanece el aviso verde
«Te avisamos cuando esté confirmado», tanto con solicitud rechazada (E14)
como con turno confirmado (E17). Registrar para revisión de mensajes según estado;
no se cambió código ni se creó una issue remota.

#### E14 — Solicitud en efectivo rechazada y agenda; no es rechazo de transferencia

![E14: Solicitud en efectivo rechazada y agenda; no es rechazo de transferencia](evidencia/issue-37/capturas/14-efectivo-solicitud-rechazada-y-agenda.png)

#### E15 — Agenda con turnos confirmados; captura complementaria sin estado de pago

![E15: Agenda con turnos confirmados; captura complementaria sin estado de pago](evidencia/issue-37/capturas/15-agenda-reservas-confirmadas.png)

#### E16 — Reserva 94A35D2B confirmada en ADMIN y aun pendiente en cliente

![E16: Reserva 94A35D2B confirmada en ADMIN y aun pendiente en cliente](evidencia/issue-37/capturas/16-efectivo-admin-confirmado-cliente-pendiente.png)

#### E17 — Reserva 94A35D2B confirmada en ambas vistas y efectivo por cobrar al asistir

![E17: Reserva 94A35D2B confirmada en ambas vistas y efectivo por cobrar al asistir](evidencia/issue-37/capturas/17-efectivo-confirmado-sin-cobro-admin-cliente.png)

### P01 — Intento de acceso que no verifica permisos

![E18: Error al abrir una URL blob](evidencia/issue-37/capturas/18-enlace-blob-no-prueba-autorizacion.png)

El usuario intentó abrir el enlace sin cuenta ADMIN. E18 muestra una URL blob:
y ERR_FILE_NOT_FOUND del navegador. No es una petición al endpoint protegido,
por lo que se registra como **no concluyente**, nunca como 401/403 del servidor.
Las capturas posteriores de una ruta del frontend sin el prefijo blob y de
Network en esa pestaña tampoco contienen la descarga API; no se incorporaron
como éxitos de autorización.

Para la prueba: abrir Historial de comprobantes como ADMIN, abrir Network en
esa misma pestaña, limpiar las peticiones y pulsar Ver comprobante. Identificar
la petición que termina en /file y copiar únicamente Request URL. Probar el
endpoint real sin sesión y con otra cuenta sin permiso sobre el comprobante.
Registrar HTTP y ausencia de archivo; no incluir tokens, cookies ni claves.
Una solicitud anónima no sustituye la comprobación de propiedad con otra cuenta.

### P02 — Descarga sin sesión denegada por el servidor

![E19: GET de comprobante sin sesión devuelve HTTP 401](evidencia/issue-37/capturas/19-descarga-api-sin-sesion-http-401.png)

El usuario identificó la URL real de descarga desde el flujo autenticado y
aportó E19 después de la instrucción de abrirla sin sesión. Network muestra:

| Dato | Observado |
| --- | --- |
| Método | GET |
| Endpoint | /api/v1/transfer-proofs/66a16d20-2780-4bdb-86f9-018cf7a67771/file |
| Servidor | estetica-backend.delightfuldune-c6f34ec9.canadacentral.azurecontainerapps.io |
| Status Code | 401 Unauthorized |
| Content-Type | application/problem+json |
| Content-Length | 95 |
| Date de la respuesta | 01/12/2026 19:36:12 GMT, equivalente a 16:36:12 en Uruguay |

**Acceso anónimo denegado: evidencia positiva del criterio de autenticación.**
Se devuelve una respuesta de error, no el PNG/PDF del comprobante.
La fecha proviene de la cabecera del servidor; no es una medición separada de
la hora de captura. La imagen no muestra el body del error ni el archivo.
El proofId de este caso no se presume igual al de E08.

Queda pendiente la prueba de autorización con otro usuario autenticado sin
permiso sobre ese comprobante. Abrir la URL en la barra de direcciones no envía
automáticamente el Bearer token guardado por la SPA: un 401 obtenido así no
demuestra denegación de propiedad para una sesión válida.

### PERSIST01 — Recuperación posterior a despliegues existentes

El [historial consultado de GitHub Actions](evidencia/issue-37/despliegues-backend-dev-2026-12-01.json)
registra once despliegues exitosos de backend desde el 24/11 hasta la consulta.
Entre ellos:

| Commit desplegado | Inicio UTC | Resultado | Evidencia |
| --- | --- | --- | --- |
| 07544bb | 29/11/2026 23:00:42 | success | [Run 46320906490](https://github.com/pablogallardoORT/gestion-estetica-integral/actions/runs/46320906490) |
| c00b503 | 30/11/2026 11:57:55 | success | [Run 46414084040](https://github.com/pablogallardoORT/gestion-estetica-integral/actions/runs/46414084040) |
| cf91694 | 01/12/2026 00:50:02 | success | [Run 46548427540](https://github.com/pablogallardoORT/gestion-estetica-integral/actions/runs/46548427540) |

El usuario confirmó que el comprobante recuperado en E07/E08 ya existía antes
de varios despliegues. Se registra **lectura posterior a despliegues reportada
por el ejecutor**, respaldada por capturas de archivo legible y el historial
independiente de despliegues exitosos. No se exige ejecutar otro despliegue.
No se consultó la fecha de carga en BD, no se identificó la revisión que atendió
la descarga y no se comparó el archivo con el original; esas limitaciones
permanecen explícitas. Los commits de código por sí solos no demuestran despliegue:
los enlaces anteriores son ejecuciones de Deploy backend.
El acceso anónimo queda comprobado en P02/E19. El acceso autenticado de una
cuenta sin permiso sobre el comprobante sigue pendiente.

## 3. Cobertura de los criterios de #37

| Criterio | Evidencia disponible | Pendiente |
| --- | --- | --- |
| Concurrencia, vencimiento y fallo al reprogramar en PostgreSQL | [Matriz local L01–L06](issue-37-regresion-local.md), pruebas automatizadas y evidencia histórica sanitizada. | No atribuir esa corrida histórica a una versión posterior. Consultar la revalidación de esta rama. |
| Propiedad y permisos en servidor | Matriz local L07/L12 y E19: descarga anónima denegada con HTTP 401. | Petición autenticada de otra cuenta sin permiso sobre el recurso, sin publicar credenciales. |
| Aprobación de efectivo sin cobro | Matriz local L08 y E17: misma reserva confirmada en ADMIN/cliente con pago al asistir. | Cubierto visualmente; no se inspeccionó la BD de Azure. |
| Trazabilidad del pago en línea | Matriz local L04/L09/L10; MP01/E09–E13 muestran orden acreditada, referencias, webhook HTTP 200 y resultado final aprobado/confirmado en Agenda. | Retorno del navegador no capturado; confirmar version/revision del entorno. |
| Transferencias y evidencia desplegada | E01–E08, vinculadas a #24/#25/#26. | Completar versión activa, fecha de ejecución y resultados no observables en las imágenes. |
| Persistencia después de reinicio/despliegue | PERSIST01: ejecutor confirma recuperación de comprobante previo; E07/E08 y once despliegues corroborados en Actions. | No se requiere repetir el despliegue. Conservar límites de la evidencia manual y completar autorización de cuenta ajena; autenticación cubierta en P02. |

## 4. Próxima evidencia necesaria

1. Completar la identificación de versión/revisión y hora de los casos manuales.
2. Descarga legible en E08 y denegación sin sesión en E19 ya registradas.
   Completar la petición autenticada de una cuenta sin permiso. No publicar
   tokens, cookies ni cabeceras de autorización.
3. Persistencia: evidencia manual PERSIST01 registrada con los despliegues
   existentes. Conservar la procedencia y límites, sin exigir otro despliegue.
4. Agenda ya muestra el comprobante aceptado abierto en E07. Completar el acceso
   desde Mis turnos del propietario y el estado del pago después del rechazo.
5. Efectivo sin cobro cubierto visualmente por E17. MP01 ya tiene entrega HTTP 200 y
   resultado aprobado/confirmado en Agenda. El retorno del navegador queda
   sin captura; documentar esa limitación o agregar evidencia existente,
   sin repetir el pago solo para obtener una imagen.
6. Completar cancelación/reprogramación y disponibilidad resultante, sin
   reconstruir estados anteriores ni modificar datos para aparentar una prueba.
7. Validar la recuperación de pantalla tras una carga exitosa (#25) si no hay
   evidencia previa, y vincular las pruebas que acreditan que una carga inválida
   no cambia comprobante, pago ni reserva.

No repetir ni inventar capturas de un estado anterior si la auditoría y las
pruebas disponibles sustentan el escenario. Registrar la limitación.
No provocar fallos de persistencia sobre la base compartida: se prueban aislados.

## 5. Registro para completar con el equipo

| Caso | Fecha/hora | Ambiente | Commit frontend/backend y revisión | Rol/cuenta de prueba | Esperado | Observado | Evidencia | Brecha |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| E01–E08 | Hora pendiente | Azure dev, informado por usuario | Último deploy cf91694; revisión activa pendiente de confirmar | Cliente/administración según pantalla; permisos efectivos no comprobados aquí | Consultar/validar/resolver según escenario | Sección 2 | Ocho PNG y manifiesto | Secciones 3 y 4 |
| MP01 | 01/12/2026 14:59:18 GMT-3 (evento); solicitud 14:56:35 | Prueba MP, informado por usuario | Revisión activa de nuestra app pendiente | No acreditado por el JSON | Pago acreditado y reserva coherente | MP acreditado, webhook HTTP 200 y Agenda con pago aprobado/reserva confirmada | Dos JSON y E09–E13 | Retorno no capturado; revision activa pendiente |
| EF01 | Hora no registrada | Azure dev informado por usuario | Revisión activa pendiente | ADMIN/cliente según capturas | Confirmar sin registrar cobro | E17 coincide en ambas vistas y conserva pago al asistir | E14–E17 | Aviso verde desactualizado; transición de refresco no observada |
| P01 | Hora no registrada | Navegador | No aplica | Usuario informa sin ADMIN | Denegación en servidor | No concluyente: URL blob | E18 | Intento inicial reemplazado para autenticación por P02; no cuenta como prueba positiva |
| P02 | Date HTTP: 01/12/2026 16:36:12 Uruguay | Backend Azure dev | Revisión activa no visible | Sin sesión, según recorrido del ejecutor | Denegar descarga | 401 Unauthorized, application/problem+json | E19 | Falta caso autenticado sin permiso |

## 6. Referencias y aceptación

- [#24: almacenamiento y descarga](issue-24-comprobantes-azure.md).
- [#25: carga de comprobantes](issue-25-carga-comprobantes.md).
- [#26: revisión y trazabilidad](issue-26-revision-transferencias.md).
- [#37: resultados locales y matriz completa](issue-37-regresion-local.md).
- [Criterios de la issue #37](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/37#issuecomment-7073621292).

Las capturas se conservan sin edición, tal como fueron aportadas. Revisar con
el equipo la autorización de difusión de los datos visibles antes de una
publicación fuera del repositorio del proyecto.

La preparación es exclusivamente local. No se publicaron comentarios, no se
cerraron issues y no se hicieron despliegues. El estado de una issue en GitHub
no sustituye su evidencia; la aceptación final corresponde al equipo.
