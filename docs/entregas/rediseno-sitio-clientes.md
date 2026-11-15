# Rediseño del sitio de clientes

Rediseño mobile first de las pantallas que usa la clienta: inicio, tratamientos, reserva, pago y seguimiento del turno. Mantiene los tokens visuales de `index.css` y el patrón de barra inferior del panel de administración.

## Flujo de reserva

1. **Tratamiento** (`/tratamientos`): lista compacta con búsqueda sin tildes; duración, precio y seña visibles desde el inicio.
2. **Día y hora** (`/tratamientos/:id`): tira de 7 días con un punto en los que tienen lugar, horarios agrupados en mañana, tarde y noche. El profesional queda en **Cualquiera** por defecto (decisión de Leniza, 15/11/2026); si hay más de uno se puede elegir.
3. **Confirmar y pagar** (`/reservar`): una sola pregunta de pago. Cada opción combina medio e importe (por ejemplo, "Seña por transferencia bancaria"). Una barra fija muestra cuánto se paga ahora y cuánto el día del turno.
4. **Tu turno** (`/mis-turnos/:id`): pasos Solicitado → Pago/Aprobación → Confirmado, plazo con cuenta regresiva, datos bancarios para copiar, subida del comprobante, agregar al calendario y WhatsApp (si está configurado).

## Dónde está la lógica

| Módulo | Responsabilidad |
| --- | --- |
| `booking/paymentOptions.js` | Arma las opciones de pago válidas a partir de las condiciones del tratamiento. Mismas reglas que valida el backend. |
| `booking/availability.js` | "Cualquiera", filtro por profesional y agrupación por franja. |
| `booking/bookingState.js` | Familia de color del estado, pasos, próximos/anteriores y código corto de reserva. |
| `hooks/useDaysAvailability.js` | Disponibilidad de varios días. Hoy hace un pedido por día; si se agrega un endpoint por rango, solo cambia este hook. |
| `catalog/serviceDisplay.js` | Resumen del servicio, búsqueda y color de la miniatura. |
| `components/navigation/siteLinks.js` | Enlaces visibles. Las secciones sin contenido (packs, cuponeras, FAQ, orientación, nosotros) siguen como rutas pero no se muestran hasta que estén listas. |

Las pantallas solo combinan estos módulos con componentes de `components/client/`, así que las reglas se prueban sin renderizar.

## Cambio en el backend

`GET /bookings/mine` y `GET /bookings/{id}` devuelven además `serviceId`, para el botón **Repetir** de turnos anteriores. Es un campo nuevo al final del DTO; no rompe clientes existentes.

## Configuración

| Variable | Uso |
| --- | --- |
| `VITE_CONTACT_WHATSAPP` | Número de WhatsApp de la estética en formato internacional sin `+` (por ejemplo `59899123456`). Si no está definida, no se muestra el botón. |

## Pendiente (necesita backend o datos de Leniza)

- Categoría y foto por servicio (hoy se muestra la inicial sobre un color estable).
- Cancelación por parte de la clienta (existe el estado `CANCELLED_BY_CLIENT`, falta el endpoint).
- Endpoint de disponibilidad por rango de fechas, para reemplazar los 7 pedidos por semana.
