# CU21 — Configuración global de pagos y seña por servicio (#17, #28)

## Alcance y reglas acordadas

Solo ADMIN configura pagos. En **Configuración → Configuración de pagos**
(`/admin/pagos`) define para todo el centro:

- Mercado Pago, transferencia y pago al asistir habilitados.
- Una o varias cuentas bancarias, con banco, titular, tipo, número, moneda e
  instrucciones. Las cuentas nuevas deben recibir UYU, moneda de los importes.
  Si hay varias, el cliente selecciona una al reservar.
- Un plazo compartido para Mercado Pago y presentación de transferencia,
  inicialmente 12 horas.
- Otro plazo para aprobación de solicitudes sin anticipo/pago al asistir,
  inicialmente 24 horas.

Los plazos se expresan en horas enteras mayores que cero. El vencimiento es el
menor entre la fecha de solicitud más el plazo y el inicio del turno. Los cambios
solo afectan operaciones nuevas. No se renueva una retención al reintentar el POST.

En **Servicios → Condiciones de pago**, ADMIN conserva únicamente la modalidad
de pago total o seña fija/porcentual. El precio sigue en el formulario del servicio.
Los medios y plazos ya no se configuran por servicio. Las cuponeras quedan fuera
de esta entrega.

La seña fija admite $0 y no puede superar el precio. Un porcentaje debe ser mayor
que cero y hasta 100; se calcula con dos decimales y redondeo HALF_UP. Se rechazan
porcentajes que produzcan menos de un centésimo con precio positivo.

## Elección del cliente y confirmación

| Elección | Importe y resultado inicial |
| --- | --- |
| Seña positiva + Mercado Pago o transferencia | El backend calcula la seña y crea `PENDING_PAYMENT` |
| Total + Mercado Pago o transferencia | El backend calcula el precio completo y crea `PENDING_PAYMENT`, aunque la seña sea $0 |
| Seña $0 + pagar al asistir | `NO_UPFRONT`, importe anticipado $0, `PENDING_ADMIN_APPROVAL` |
| Servicio gratuito | Sin cobro, `PENDING_ADMIN_APPROVAL` |

Para un servicio con precio positivo, el pago al asistir solo aparece si está
habilitado globalmente y la seña es $0. La interfaz muestra **“Pagar al asistir —
requiere aprobación de Leniza”**. La aprobación de ADMIN confirma la reserva y
no registra un cobro. Se conservan las operaciones históricas `CASH` y su flujo.

Mercado Pago permite pagar **la seña o el total**, siempre con importe positivo y
con la integración disponible. Transferencia requiere una cuenta válida. El
comprobante queda pendiente de revisión y no confirma el turno por sí mismo.
Pagar el total de un servicio con seña $0 sigue la confirmación del pago, sin una
aprobación manual adicional por ser seña cero.

Al aprobarse la seña, puede confirmarse el turno dentro del plazo sin exigir el
saldo. El saldo se paga a Leniza al asistir y queda **fuera del flujo de reserva**:
esta entrega no inicia un segundo checkout, ni registra automáticamente ese cobro.

## Arquitectura, persistencia y compatibilidad

Casos de uso en `payments/controller`, `payments/service` y `payments/dto`.
`PaymentSettings`, `BankTransferSettings`, `PaymentConditions` y las demás entidades
permanecen en `domain/`, con repositorios en `repository/`. Reservas y agenda siguen
en `bookings/`. La integración existente que estaba en `payment/` se ubica en
`payments/`, respetando el README.

Flyway V8 crea el registro global `MAIN`. Inicializa cada medio si estaba habilitado
en al menos un servicio y utiliza plazos 12/24. Conserva la cuenta bancaria existente.
ADMIN debe revisar esa configuración global después de actualizar. Las columnas
históricas de medios por servicio se conservan por compatibilidad; ya no determinan
los medios ofrecidos. V1–V7 no se editan.

`@Version` impide sobrescribir una edición global concurrente. La API responde 409
y exige recargar. Los cambios globales se auditan junto con el usuario y fecha.
La cuenta y la configuración se actualizan en una transacción.

Cada reserva conserva precio, seña, importe elegido, elección de seña/total,
snapshot de condiciones globales y comerciales, vencimiento y datos de la cuenta
seleccionada. Deshabilitar un medio o editar/quitar una cuenta no altera reservas
previas ni impide procesar sus pagos. Los reintentos idempotentes recuperan primero
la operación original. Las solicitudes nuevas incluyen versiones de servicio y
configuración global, más la cuenta seleccionada en la firma de idempotencia.

## API

Las rutas incluyen `/api/v1`.

| Método y ruta | Contrato |
| --- | --- |
| GET `/admin/payment-settings` | Solo ADMIN; medios, disponibilidad de Mercado Pago, plazos, cuentas y versión |
| PUT `/admin/payment-settings` | Solo ADMIN; reemplazo atómico de configuración y lista de cuentas |
| GET/PUT `/admin/services/{id}/payment-conditions` | Solo ADMIN; modalidad y seña por servicio; los medios devueltos son los globales efectivos |
| GET `/admin/services/{id}/payment-conditions/history` | Historial comercial del servicio |
| GET `/bookings/preview` | Condiciones y disponibilidad efectivas, versiones y cuentas |
| POST `/bookings` | Cliente autenticado; revalida importe, versiones, medio, cuenta y horario |
| POST `/bookings/{id}/mercado-pago/checkout` | Checkout por el importe acordado, con propósito `DEPOSIT` o `FULL` |
| POST `/staff/bookings/{id}/approve-without-upfront` | Solo ADMIN; confirma sin registrar un cobro |

Ejemplo de configuración global:

```json
{
  "transferEnabled": true,
  "cashEnabled": true,
  "mercadoPagoEnabled": false,
  "paymentHoldHours": 12,
  "approvalHoldHours": 24,
  "version": 0,
  "accounts": [{
    "bankName": "Banco de ejemplo",
    "accountHolder": "Titular de ejemplo",
    "accountType": "Caja de ahorro",
    "accountNumber": "123456",
    "currency": "UYU",
    "instructions": "Indicar el número de reserva"
  }]
}
```

Ejemplo de seña por servicio:

```json
{
  "paymentMode": "DEPOSIT",
  "depositType": "PERCENTAGE",
  "depositValue": "25.00",
  "version": 3
}
```

El POST de reserva incluye `paymentChoice` (`DEPOSIT`/`FULL`), `conditionsVersion`,
`settingsVersion` y `bankAccountId` cuando se elige transferencia. Las versiones
provienen del resumen; nunca se acepta un importe arbitrario del navegador.
El checkout y las notificaciones conservan sus rutas, firma y validación de orden;
solo cambia el importe de la orden para respetar la elección acordada.

## Validación y límites

Ver [recorrido de validación](../pruebas/configuracion-global-pagos.md).
El nuevo alcance no modifica por sí mismo el tratamiento existente de pagos tardíos
ni el plazo de revisión de comprobantes ya presentados. Esas discrepancias de #28
requieren sus correcciones específicas. No hay cobro de saldo presencial, compras
de cuponeras ni reembolsos automáticos dentro de este cambio.
