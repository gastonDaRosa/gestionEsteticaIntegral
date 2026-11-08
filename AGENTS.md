# Reglas de trabajo del proyecto

Para toda implementación o modificación, mantener la arquitectura definida en el `README.md` raíz. Leer esa sección antes de realizar cambios y consultar `docs/README.md` para localizar documentación relacionada. El README es la fuente de referencia; no modificarlo para justificar un desvío arquitectónico.

- Mantener el backend como monolito modular con estructura híbrida: entidades JPA y tipos del dominio en `domain/`, repositorios de persistencia en `repository/` y casos de uso en el módulo funcional correspondiente.
- Usar los módulos `identity`, `clients`, `catalog`, `bookings`, `payments`, `vouchers`, `notifications`, `reports` y `shared`. Separar `controller/`, `service/` y `dto/` según la responsabilidad de cada clase.
- Reservas y agenda pertenecen a `bookings`; pagos, comprobantes, revisión de transferencias y configuración bancaria pertenecen a `payments`. Colocar seguridad, configuración y excepciones transversales en `shared`.
- Los controladores delegan los casos de uso en servicios. Mantener las reglas de negocio y el estado de las operaciones centralizados en el backend; n8n coordina integraciones mediante la API.
- En el frontend, mantener clientes HTTP en `api/`, componentes reutilizables en `components/`, hooks con prefijo `use` en `hooks/`, vistas en `pages/` y estilos en `styles/`. Respetar el enfoque mobile-first y las convenciones existentes.
- Centralizar documentación en `docs/`, organizada según su índice. Mantener el README raíz como punto de entrada. Las migraciones ejecutables de Flyway permanecen en `backend/src/main/resources/db/migration/`.
- Al mover archivos o cambiar paquetes, actualizar imports, referencias, enlaces y pruebas afectadas. Ejecutar las verificaciones pertinentes antes de dar el cambio por terminado.
