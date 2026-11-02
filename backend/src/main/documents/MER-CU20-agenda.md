# Adenda del MER — CU20, agenda del centro

Se agrega `agenda_configuration`, un agregado único para el horario habitual y
las restricciones de la agenda del centro. No se modifican las entidades existentes
`ProfessionalAvailability`, `ProfessionalBlock` ni `ServiceAvailability`, que
representan disponibilidad por profesional/oferta y permanecen fuera del alcance
de esta primera versión.

| Campo | Tipo | Descripción |
| --- | --- | --- |
| id | bigint PK | Identificador único del centro: 1 |
| version | bigint | Versión para detectar ediciones sobre datos desactualizados |
| definition | text | Documento JSON del horario semanal, restricciones y antelación |

El documento contiene `weeklySlots` (día ISO 1–7, inicio y fin), `restrictions`
(UUID, fechas inclusivas, horas opcionales, tipo y UUID de servicios permitidos)
y `minimumAdvanceDays`. Se persiste completo en una transacción porque constituye
una configuración pequeña que se consulta y valida como unidad. Los UUID de
servicios se validan en la aplicación; no son claves foráneas dentro del JSON.
CU19 no elimina físicamente servicios. No se almacenan datos personales aquí.

La base no incorpora una tabla de configuración por profesional ni convierte
sus horarios anteriores en horarios del centro automáticamente. Sin franjas
configuradas no se ofrece disponibilidad.

El script `migrations/issue-10-agenda.sql` es repetible, no borra datos y crea la
tabla sin inventar horarios. En desarrollo, `ddl-auto: update` también crea la
tabla al arrancar el backend. El archivo documenta una actualización explícita
para los entornos que no usan esa opción.
