# Adenda al MER Logical V5 — CU19

CU19 exige publicar y desactivar servicios globalmente. Esta adenda actualiza el
modelo de servicios de `MER Logical V5.jpg`, que no incluía ese atributo. La imagen
original se conserva como referencia; este es el cambio editable que debe
incorporarse a su siguiente versión completa.

```mermaid
erDiagram
    TreatmentService {
        UUID id PK
        string name
        integer duration_minutes
        decimal current_price
        decimal current_deposit
        ServiceStatus status "DRAFT, PUBLISHED, INACTIVE; NOT NULL"
    }
    ProfessionalService {
        UUID id PK
        UUID professional_id FK
        UUID service_id FK
        boolean enabled
        AvailabilityMode availability_mode
    }
    Booking {
        UUID id PK
        UUID professional_service_id FK
        datetime starts_at
        datetime ends_at
        decimal agreed_price
        decimal agreed_deposit
    }
    TreatmentService ||--o{ ProfessionalService : "ofertado por profesional"
    ProfessionalService ||--o{ Booking : "reservas"
```

- Estado inicial: DRAFT. Publicar cambia DRAFT o INACTIVE a PUBLISHED, previa
  validación de nombre, duración, importes y seña ≤ precio.
- Desactivar cambia DRAFT o PUBLISHED a INACTIVE. Repetir una transición al mismo
  estado produce conflicto (HTTP 409).
- Editar los datos no cambia el estado. No hay eliminación física.
- Una nueva reserva requiere `status = PUBLISHED` y `ProfessionalService.enabled`.
  La consulta pública debe filtrar por PUBLISHED y luego evaluar la agenda (#14).
- El estado global no modifica `ProfessionalService.enabled`, no borra relaciones
  y no cancela ni cambia reservas existentes. Republicar no vuelve a habilitar
  asociaciones que el profesional tenga deshabilitadas.
- La actualización SQL está en `migrations/issue-9-service-status.sql`. Los
  servicios previos quedan DRAFT: el administrador debe revisarlos y publicarlos.
