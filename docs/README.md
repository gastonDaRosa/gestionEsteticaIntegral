# Documentación del proyecto

La documentación se centraliza en esta carpeta. El [README principal](../README.md) contiene la presentación y las instrucciones generales.

## Arquitectura

- [Diseño de servicios y agenda](arquitectura/servicios-agenda-diseno.md)
- [Modelo entidad-relación V6](<arquitectura/MER Logical V6.jpg>)
- [Adenda del MER: estado de servicios (CU19)](arquitectura/MER-CU19-service-status.md)
- [Adenda del MER: agenda (CU20)](arquitectura/MER-CU20-agenda.md)

## Operación

- [Procedimientos de operación administrativa: registrar, resolver, cancelar y reprogramar (issue #38)](operacion/procedimientos-administrativos.md)

## Funcionalidades

- [Consultar la agenda (CU28, issue #32)](funcionalidades/cu28-consultar-agenda.md)
- [Registro administrativo de reservas (CU29, issue #33)](funcionalidades/cu29-registro-administrativo-reserva.md)

- [Cancelación administrativa de reservas (CU30, issue #34)](funcionalidades/cu30-cancelacion-administrativa.md)

- [Resolución de solicitudes de efectivo al asistir (CU24, issue #36)](funcionalidades/cu24-decision-efectivo.md)

- [Reprogramación administrativa de reservas (CU31, issue #35)](funcionalidades/cu31-reprogramacion-administrativa.md)

- [Confirmación de pagos en línea (CU45, issue #23)](funcionalidades/cu45-confirmacion-pago-en-linea.md)

- [Comprobantes de transferencia: consulta, historial y revisión tardía](funcionalidades/comprobantes-transferencia.md)

- [Pago en línea para reservas (CU11, issue #22)](funcionalidades/cu11-pago-en-linea.md)

- [Condiciones de pago de servicios (CU21, issue #17)](funcionalidades/cu21-condiciones-pago.md)

- [Servicios (CU19)](funcionalidades/issue-9-services.md)
- [Disponibilidad de agenda (CU20)](funcionalidades/issue-10-agenda.md)
- [Usuarios y roles (CU06)](funcionalidades/issue-13-users.md)
- [Profesionales y servicios reservables](funcionalidades/professional-service-availability.md)
- [Solicitud de reserva (CU02)](funcionalidades/cu02-solicitud-reserva.md)
- [Navegación de la cuenta](funcionalidades/account-navigation.md)

## Desarrollo y pruebas

- [Guía de interfaz del frontend: qué revisar antes de agregar una pantalla, botón o formulario](guia-ui-frontend.md)
- [Migraciones con Flyway](desarrollo/migraciones-flyway.md)
- [Precarga del catálogo y limpieza de servicios de prueba](desarrollo/precarga-servicios.md)
- [Usuarios demo](desarrollo/demo-users.md)
- [Guía de pruebas](pruebas/testing.md)
- [Mercado Pago: calidad de la integración](<integracion mercado pago/calidad-integracion.md>)
- [Configuración global de pagos: validación](pruebas/configuracion-global-pagos.md)
- [Comprobantes en Azure: persistencia y descarga (issue #24)](pruebas/issue-24-comprobantes-azure.md)
- [Carga de comprobantes de transferencia (issue #25)](pruebas/issue-25-carga-comprobantes.md)
- [Revisión y trazabilidad de transferencias (issue #26)](pruebas/issue-26-revision-transferencias.md)
- [Regresión local del Sprint 3 (issue #37)](pruebas/issue-37-regresion-local.md)
- [Informe final de evidencias de QA en Azure dev (issue #37)](pruebas/issue-37-validacion-desplegada.md)
- [Validación de la entrega inicial del frontend](pruebas/issue-6-validation.md)

## Entregas históricas

Estos documentos describen el alcance de su entrega original y pueden diferir del estado actual.

- [Frontend base: issue #6](entregas/issue-6-frontend-base.md)
- [Descripción del PR: issue #6](entregas/issue-6-pr.md)

## Dónde agregar documentación

Usar `arquitectura/` para modelos y decisiones, `operacion/` para procedimientos del personal, `funcionalidades/` para alcance y API, `desarrollo/` para configuración local, `pruebas/` para guías y evidencias, y `entregas/` para documentos históricos de revisión. Mantener los enlaces relativos a cada archivo.

Las migraciones SQL ejecutables permanecen en `backend/src/main/resources/db/migration/`; no son documentación y Flyway las necesita en esa ruta.
