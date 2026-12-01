# Issue #37 — Evidencia visual en Azure dev y pendientes de aceptación

Registro: 01/12/2026, America/Montevideo.
Rama de preparación: qa/documentacionReservaConComprobantes.

**Estado: evidencia parcial. No acredita el cierre de la issue #37.**
Las seis capturas fueron aportadas por el usuario, quien confirmó Azure dev.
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
| E01 | Consulta posterior a aprobación; #24/#26 | Agenda muestra reserva 724FC96D confirmada, pago aprobado y «Ver comprobante». | No muestra el archivo abierto de esa reserva ni la operación de aprobación. |
| E02 | Consulta desde historial; #24/#25/#26 | Reserva F94F0D3A en revisión; visor abierto con comprobante sintético y botón de descarga. | No acredita descarga efectiva ni comparación de bytes. |
| E03 | Archivo dañado/incompleto; #25 | Reserva 3F8DD04A; comprobante-cortado.pdf; mensaje de archivo dañado o incompleto. | No acredita por sí sola ausencia de registros o efectos en backend. |
| E04 | Formato/contenido no admitido; #25 | Misma reserva; falso.pdf; mensaje que enumera PDF, JPG, PNG y WebP. | El archivo original y su contenido no se adjuntaron; la extensión .pdf no demuestra qué bytes se enviaron. |
| E05 | Límite de tamaño; #25 | Misma reserva; comprobante-grande.png; mensaje de tamaño superior a 10 MB y estado pendiente. | No registra tamaño exacto ni respuesta HTTP; no demuestra el control del servidor. |
| E06 | Rechazo trazable; #26 | F94F0D3A muestra responsable, motivo, fecha de revisión, comprobante rechazado y reserva cancelada. | No muestra el estado del pago, la auditoría persistida ni la disponibilidad del horario liberado. |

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

## 3. Cobertura de los criterios de #37

| Criterio | Evidencia disponible | Pendiente |
| --- | --- | --- |
| Concurrencia, vencimiento y fallo al reprogramar en PostgreSQL | [Matriz local L01–L06](issue-37-regresion-local.md), pruebas automatizadas y evidencia histórica sanitizada. | No atribuir esa corrida histórica a una versión posterior. Consultar la revalidación de esta rama. |
| Propiedad y permisos en servidor | Matriz local L07/L12 y pruebas de las issues #24/#26. | En el despliegue: peticiones sin sesión y de una cuenta sin permiso sobre el mismo recurso, con respuestas y sin credenciales. |
| Aprobación de efectivo sin cobro | Matriz local L08. | Recorrido desplegado con reserva confirmada y cobro pendiente. No confundirlo con efectivo ya recibido en alta administrativa. |
| Trazabilidad del pago en línea | Matriz local L04/L09/L10, Mercado Pago simulado. | Pago de prueba, retorno, referencia de orden/pago y estado real confirmado por backend. |
| Transferencias y evidencia desplegada | E01–E06, vinculadas a #24/#25/#26. | Completar versión activa, fecha de ejecución y resultados no observables en las imágenes. |
| Persistencia después de reinicio/despliegue | Guía de #24; no acreditada por estas capturas. | Descargar el mismo comprobante antes y después, comparar SHA-256 y registrar revisión/HTTP. Requiere coordinación y autorización. |

## 4. Próxima evidencia necesaria

1. Completar la identificación de versión/revisión y hora de los casos manuales.
2. Descargar un comprobante y verificar denegación por servidor sin sesión y con
   una cuenta sin permiso. No publicar tokens, cookies ni cabeceras de autorización.
3. Vincular o ejecutar la prueba de persistencia descrita en #24; abrir el visor
   o cerrar sesión no sustituye reiniciar/desplegar y comparar el mismo archivo.
4. Mostrar el comprobante aceptado abierto desde Agenda y desde Mis turnos del
   propietario, y el estado del pago después del rechazo.
5. Registrar el recorrido de efectivo con cobro pendiente y Mercado Pago de
   prueba con trazabilidad de la operación.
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
| E01–E06 | Hora pendiente | Azure dev, informado por usuario | Último deploy cf91694; revisión activa pendiente de confirmar | Cliente/administración según pantalla; permisos efectivos no comprobados aquí | Consultar/validar/resolver según escenario | Sección 2 | Seis PNG y manifiesto | Secciones 3 y 4 |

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
