# Issue #37 — Integración y regresión local del Sprint 3

Fecha: 29/11/2026, America/Montevideo. Evidencia exclusivamente local.

## Versión y alcance

Por indicación posterior del usuario, la validación definitiva se realiza en
`feature/trazabilidadTransferenciaRechazada`, sobre `359a5f4`, más las pruebas de
regresión de esta entrega (commit local `b19f7f6`). Esa rama incluye `dev` `07544bb` (#25) y el incremento
#26, incluida la visualización del responsable y motivo del rechazo.

Se creó inicialmente `test/regresion-sprint-3-local` desde `dev`, en el worktree
`qa37-local`. Las corridas preliminares de ese worktree NO prueban la integración
de #26 y se distinguen abajo de la corrida definitiva. No se hizo merge, push,
PR, despliegue ni modificación remota.

Los criterios corresponden al alcance de la [issue #37](https://github.com/pablogallardoORT/gestion-estetica-integral/issues/37#issuecomment-7073621292).
Las referencias CU se toman de la documentación funcional y de los contratos de
las pruebas existentes. RF09/RF27 (retenciones) y RF18 (cancelación/reprogramación)
figuran en `backend/src/main/resources/application.yml`. No se asignan RF a los
casos que no tienen una correspondencia explícita en las fuentes revisadas.

## Resultado local

**Validación local completada:** suites aprobadas, matriz L01–L14 vinculada a pruebas y tres casos adicionales de regresión. Sin defectos funcionales reproducidos en esta corrida. La aceptación de #37 sigue pendiente de la evidencia desplegada; ver límites y lista A01–A09.

## Entorno aislado

- PostgreSQL 16 Alpine creado por `TestcontainersConfiguration`, con
  `@ServiceConnection`, Flyway y validación de esquema de Hibernate.
- Integraciones con perfil `test`, tareas automáticas de vencimiento/procesamiento deshabilitadas. Los tests de controlador aislados pueden informar perfil `dev`, pero usan servicios simulados, sin datasource real.
- Archivos de prueba en directorios temporales; rutas por defecto redirigidas a
  `backend/target/qa37-storage`. No se cargó `.env` ni se utilizó la base de Azure.
- Cuentas y archivos sintéticos de las fixtures. No se usaron las credenciales
  proporcionadas para pruebas manuales ni se guardaron en el informe.
- Mercado Pago simulado con Mockito o servidor HTTP en loopback. Base de API por
  defecto forzada a `http://127.0.0.1:1` en la ejecución. Sin pagos reales.
- Concurrencia mediante latches, transacciones y comprobación de bloqueos; sin
  sleeps añadidos. Los casos de vencimiento fijan explícitamente `heldUntil` en
  relación con `agendaClock`; los casos de reprogramación usan fixtures futuras.
- Java Temurin 25.0.4.1, Docker 29.9.2, Node 24.11.1. CI configura Node 22:
  esta corrida acredita Node 24 local, no equivale a ejecutar CI con Node 22.
- TypeScript 5.6.3 instalado desde el lockfile mediante `npm ci --offline` en el
  worktree inicial. Se usó ese ejecutable porque faltaba TypeScript en el
  `node_modules` del directorio original. No se alteraron manifests ni lockfiles.

## Matriz de escenarios

Los nombres de clases corresponden a `backend/src/test/java/com/gestionesteticaintegral/`.
En cada fila, el resultado definitivo se acredita con el reporte de ejecución;
la sola existencia de una prueba no implica aprobación.

| Caso | RF/CU | Prueba o fuente ejecutable | Resultado esperado |
| --- | --- | --- | --- |
| L01 — Competencia por horario | CU02/CU29 | `BookingRequestServiceIntegrationTest.simultaneousRequestsForOneProfessionalProduceOneBooking` y pruebas de registro administrativo de la misma clase | Un único ganador, sin doble ocupación |
| L02 — Reprogramaciones al mismo destino | CU31 | `BookingRequestServiceIntegrationTest.simultaneousReschedulesPreserveTheLosersOriginalSlot` | Solo una mueve el turno; la otra conserva el original |
| L03 — Persistencia fallida al reprogramar | RF18, CU15/CU31 | **Nueva:** `ClientRescheduleIntegrationTest.persistenceFailureDuringReschedulePreservesOriginalSlotAndLeavesDestinationFree` (cliente y ADMIN) | Rollback de horario, estado, retención, contador y auditoría; sin avisos nuevos; original ocupado y destino reservable |
| L04 — Pago concurrente con cancelación | CU11/CU14/CU45 | **Nueva:** `BookingCancellationIntegrationTest.cancellationWhileProviderVerificationIsInFlightPreservesTheAccreditedPayment` | Se cancela mientras el proveedor simulado está siendo consultado; al acreditar queda cancelada con `APPROVED_BUT_BLOCKED`, un pago, sin confirmación y duplicado ignorado |
| L05 — Revisión y cancelación simultáneas | CU14/CU23/CU30 | `TransferReviewIntegrationTest.resolutionsWaitingForACancellationDoNotReviveTheBooking`, `anAdministrativeCancellationKeepsTheTransferForItsEconomicResolution` | No reactivar el turno cancelado; preservar resolución económica |
| L06 — Vencimiento durante revisión | RF09/RF27, CU23/CU44 | `TransferReviewIntegrationTest.aRejectionWaitingForAnExpirationDoesNotOverwriteIt`, `anExpirationWaitingForARejectionFindsItResolved` | La segunda operación revalida y no sobrescribe la decisión anterior |
| L07 — Propiedad y permisos del servidor | CU13/CU14/CU15/CU23/CU28/CU31 | `BookingRequestServiceIntegrationTest.ownBookingEndpointsDoNotExposeAnotherClientsReservation`, `ClientRescheduleIntegrationTest.httpEndpointsListOptionsRescheduleAndMapErrors`, `BookingCancellationIntegrationTest.httpEndpointCancelsAndMapsErrors`, `TransferReviewIntegrationTest.onlyAdminsSeeAndResolveTransfers`, `AdminAgendaIntegrationTest` | 401 sin sesión, denegación/404 para recursos ajenos o permisos insuficientes; acceso propio/asignado/ADMIN según operación |
| L08 — Regresión de efectivo | CU24/CU46 | `BookingRequestServiceIntegrationTest.professionalOnlySeesAndApprovesOwnPendingCashWhileAdminCanFilterEveryone`, `cashApprovalIsAuditedOnceEvenIfRepeated`, `simultaneousCashApprovalAndRejectionRegisterOneDecision` | Reserva confirmada tras aprobación, sin dar por cobrado; rechazo libera horario y decisiones no se duplican |
| L09 — Firma y validación del pago en línea | CU11/CU45 | `MercadoPagoWebhookSignatureTest`, `BookingRequestServiceIntegrationTest.invalidCommunicationAndMismatchedCurrencyHavePersistentReviewEvidence`, `mismatchedApplicationOrSellerNeverConfirmsTheBooking` y `mismatchedOrderAmountNeverConfirmsTheBooking` (importe, referencia y moneda) | Firma/datos inválidos no confirman; conservar evidencia de verificación |
| L10 — Duplicados y pagos tardíos | CU45/CU46 | `BookingRequestServiceIntegrationTest.concurrentWebhooksApproveAndContinueExactlyOnce`, `latePaymentAndNewReservationCannotBothAcquireTheSameSlot`, `approvedPaymentSurvivesFailedConfirmationAndDurableRecoveryDoesNotChargeAgain` | Una acreditación, continuidad recuperable y sin doble ocupación |
| L11 — Carga válida/inválida | CU12, #25 | `TransferProofValidatorTest`, `TransferProofUploadIntegrationTest`, `BookingFollowUp.test.jsx`, `proofUploadErrors.test.js` | Archivo íntegro asociado a reserva propia elegible; inválidos sin efectos; diferenciar error de subida y recarga |
| L12 — Descarga autorizada y conservación tras revisión | CU12, #24 | `BookingRequestServiceIntegrationTest.transferProofsStayReadableByAuthorizedPeopleAfterReview`, `missingTransferProofFileIsReportedWithoutExposingItsLocation` | Mismos bytes, autorización en backend, ausencia de archivo informada sin rutas internas |
| L13 — Resolución de transferencias | CU23, #26 | `TransferReviewIntegrationTest`, `TransferProofAdministrationIntegrationTest` | Motivo/responsable, estados coherentes, rollback, repetición, revisión tardía y concurrencia |
| L14 — Interfaz de revisión y regresión web | CU12/CU23 y operaciones del Sprint 3 | Suite Vitest completa; `AdminPanelPages.test.jsx`, `AdminTransferProofsPage.test.jsx`, `StaffBookings.test.jsx`, `MercadoPagoReturnPage.test.jsx` | Contratos/componentes, errores y navegación coherentes; sin reemplazar prueba real en navegador |

## Cambios de esta entrega

1. Se agregan dos variantes de rollback al reprogramar. Un trigger temporal de
   PostgreSQL rechaza la escritura de `starts_at` únicamente para la reserva
   sintética. Se elimina en `finally`. Luego se comprueba el estado anterior,
   ausencia de auditoría/avisos nuevos y ocupación real mediante otra solicitud.
2. Se agrega verificación de pago en vuelo contra cancelación. Dos latches hacen
   que la consulta simulada al proveedor empiece antes de cancelar y termine
   después. Se valida el estado económico y el reprocesamiento del webhook.
3. Se refuerza la prueba de aprobación de efectivo: tras aprobar y repetir, no hay registros Payment y el detalle conserva método CASH con paymentStatus nulo (la interfaz lo representa como «Se paga en efectivo al asistir»).
4. No se cambiaron servicios, entidades, migraciones ni reglas de negocio.

## Comandos y resultados

| Ejecución | Comando | Resultado |
| --- | --- | --- |
| Backend definitivo, rama #26 + nuevas pruebas | `mvnw.cmd -o -B test` | **425 aprobadas**, 0 fallos, 0 errores, 0 omitidas. 3 min 38 s. Log `backend/target/qa37-backend-full.log` |
| Frontend definitivo | `npm.cmd test` | **419 aprobadas**, 51 archivos. Log `frontend/qa37-tests.log` |
| Lint definitivo | `npm.cmd run lint` | 0 errores, 1 aviso previo. Log `frontend/qa37-lint.log` |
| Tipos definitivo | `node <worktree-qa37>/frontend/node_modules/typescript/bin/tsc -p jsconfig.json` | Sin diagnósticos. TypeScript 5.6.3. Log `frontend/qa37-typecheck.log` |
| Build definitivo | `npm.cmd run build` | Correcto, incluye generación PWA. Log `frontend/qa37-build.log` |
| Efectivo, después de reforzar aserciones | `mvnw.cmd -o -B "-Dtest=BookingRequestServiceIntegrationTest#cashApprovalIsAuditedOnceEvenIfRepeated" test` | **1 aprobada**, 0 fallos/errores; reejecución de un caso del total de 425. Log `backend/target/qa37-cash-final.log` |
| Preliminar, dev sin #26 | `mvnw.cmd -o -B -Dtest=ClientRescheduleIntegrationTest test` | 14 aprobadas, incluidas las 2 variantes nuevas de rollback. Reejecutadas en la suite definitiva |
| Preliminar, dev sin #26 | `npm.cmd test` | 414 aprobadas / 1 fallida por espera de botón; no es el resultado de la rama definitiva |

Las filas L01–L14 tienen cobertura ejecutada en las suites definitivas aprobadas.
La aserción reforzada de efectivo tiene su reejecución específica registrada
arriba. [Resumen sanitizado por clase](evidencia/issue-37-local-2026-11-29.json).
Los reportes nativos están en `backend/target/surefire-reports`; una ejecución
selectiva puede sobrescribir el XML de su clase, por eso se conservó el resumen
antes de reejecutar efectivo.

Preparación reproducible: Docker iniciado, Java 25 en JAVA_HOME, dependencias del
lockfile. La instalación auxiliar fue `npm.cmd ci --offline --no-audit --no-fund`
en el worktree inicial. Antes de Maven se fijaron únicamente en el proceso:

```powershell
$env:MP_API_BASE_URL = 'http://127.0.0.1:1'
$env:RECEIPTS_STORAGE_PATH = '<repo>/backend/target/qa37-storage/receipts'
$env:SERVICE_IMAGES_STORAGE_PATH = '<repo>/backend/target/qa37-storage/images'
```

No se cargó ningún script de arranque de la app ni `.env`. Los comandos Git se
limitaron a inspección, creación inicial de worktree/rama y commits locales de
los archivos de la entrega; la rama original conserva `.vscode/tasks.json`.

Los logs completos son locales e ignorados por Git. No se publican logs de
Spring ni XML completos de Surefire: pueden contener propiedades del entorno.
Se adjunta únicamente un resumen sanitizado de clases, cantidades y resultados.

## Hallazgos y límites

- En la corrida preliminar sobre `dev` hubo una espera fallida del botón
  `14:00` en `RescheduleBookingPage.test.jsx` bajo carga paralela. Al
  contrastar con la corrida definitiva, ese mismo caso pasó en la suite de 419.
  Se registra como observación de estabilidad bajo carga, no como defecto funcional
  demostrado. No se modificó la interfaz ni se aumentaron timeouts para ocultarlo.
- Aviso previo de ESLint en `AuthContext.jsx` por Fast Refresh.
- La configuración y persistencia de archivos en Azure no se prueban aquí.
- No hubo uso de navegador, capturas ni cuentas reales. Vitest usa jsdom y
  APIs simuladas; no constituye una prueba de la app desplegada.

## Trazabilidad con transferencias

- [#24 — Persistencia y descarga en Azure](issue-24-comprobantes-azure.md): aquí
  se verifican permisos, bytes y tratamiento de archivo ausente. La lectura
  después de reinicio/despliegue sigue requiriendo evidencia del ambiente real.
- [#25 — Carga de comprobantes](issue-25-carga-comprobantes.md): reutilizar sus
  pruebas y registrar por separado el recorrido manual.
- [#26 — Revisión de transferencias](issue-26-revision-transferencias.md):
  reutilizar pruebas de resolución y auditoría. La visualización local y la
  evidencia desplegada deben identificarse con su versión.

## Lista para la validación posterior en Azure

Antes de operar: identificar commits de frontend/backend, revisión desplegada,
cuentas de prueba, permisos y autorización sobre datos sintéticos. No inferir
la versión desplegada por la rama abierta en el IDE.

| Caso | Evidencia a registrar |
| --- | --- |
| A01 — Cliente propio y otro cliente | Consulta permitida y solicitud directa ajena denegada |
| A02 — COLAB/ADMIN | Alcance de agenda, acciones permitidas y denegación del servidor |
| A03 — Cancelación/reprogramación | Antes/después, horario original/destino y estados |
| A04 — Efectivo | Confirmación de reserva con cobro pendiente |
| A05 — Mercado Pago de prueba | Checkout, retorno, webhook/estado real y referencias sin secretos |
| A06 — Transferencia válida e inválida | Carga, estado en revisión, mensaje de archivo inválido |
| A07 — Aprobar/rechazar transferencia | Visor, estados, motivo y responsable; auditoría de lectura |
| A08 — Vista desactualizada | Segunda decisión denegada y bandeja actualizada |
| A09 — Persistencia #24 | Mismo comprobante y SHA-256 antes/después de reinicio o despliegue autorizado |

Para cada caso: fecha, commit(s), ambiente, rol, escenario, esperado, obtenido,
archivo de captura/evidencia y brecha. No provocar fallos de persistencia ni
pruebas de carga sobre la base compartida. No cerrar #37 con esta evidencia
local: requiere la validación desplegada y aceptación del equipo.

## Traslado a la rama de QA — 01/12/2026

Los commits originales b19f7f6 y a90d692 fueron incorporados mediante cherry-pick como 3b752a0 y 6d73710 en qa/documentacionReservaConComprobantes, con base 82cfea5. Los resultados del 29/11 conservan su versión original; no se presentan como una nueva ejecución sobre esta base.

El [informe final de evidencias de QA](issue-37-validacion-desplegada.md) consolida 19 capturas aportadas por el usuario, los resultados observados en Azure dev y sus límites. Las dos capturas originales de reserva administrativa no forman parte de esta entrega. La matriz manual anterior se conserva como guía histórica; los resultados efectivamente documentados se consultan en el informe final.

### Revalidación selectiva en la nueva rama

El 01/12/2026 se reejecutaron los casos trasladados sobre el código 6d73710
(base 82cfea5). **4 casos aprobados, 0 fallos, 0 errores y 0 omitidos**:
rollback al reprogramar como cliente y ADMIN (dos variantes), cancelación
durante verificación simulada del pago y aprobación de efectivo sin cobro.

Se usó Java Temurin 25, perfil test y PostgreSQL 16 de Testcontainers.
Mercado Pago estuvo simulado, con URL por defecto en loopback; almacenamiento
en backend/target/qa37-recheck. No se cargó .env ni se usó la base compartida.
Los mensajes de fallo de persistencia simulado son parte esperada del test de
rollback; Maven finalizó BUILD SUCCESS.

El [resultado sanitizado](evidencia/issue-37/revalidacion-local-2026-12-01.json)
contiene el comando y los nombres exactos de los casos. El log completo queda
local en backend/target/qa37-recheck.log, fuera del commit.
No se reejecutó la suite completa ni frontend en esta preparación: los totales
425/419 anteriores siguen siendo evidencia fechada del 29/11.
