// @ts-check
// Opciones de pago que ve la clienta al confirmar un turno.
//
// El backend recibe dos datos separados: el medio (paymentMethod) y cuánto se paga por
// adelantado (paymentChoice: DEPOSIT = seña, FULL = total). Para la clienta es una sola
// decisión, así que acá se combinan en una lista de opciones válidas según las condiciones
// de pago vigentes del tratamiento (preview.paymentConditions), que ya incluyen la
// configuración global de pagos (medios habilitados, plazos y cuentas).

export const PAYMENT_METHODS = Object.freeze({
  MERCADO_PAGO: 'MERCADO_PAGO',
  BANK_TRANSFER: 'BANK_TRANSFER',
  CASH: 'CASH',
  NO_UPFRONT: 'NO_UPFRONT',
});

export const PAYMENT_CHOICES = Object.freeze({ DEPOSIT: 'DEPOSIT', FULL: 'FULL' });

const { MERCADO_PAGO, BANK_TRANSFER, CASH, NO_UPFRONT } = PAYMENT_METHODS;
const { DEPOSIT, FULL } = PAYMENT_CHOICES;

function describe(method, choice, price) {
  if (method === MERCADO_PAGO) return choice === DEPOSIT ? {
    title: 'Seña con Mercado Pago',
    detail: 'Pagás la seña en línea y el resto el día del turno. Se confirma cuando se acredita el pago.',
  } : {
    title: 'Total con Mercado Pago',
    detail: 'Pagás el total en línea. El turno se confirma cuando se acredita el pago.',
  };
  if (method === BANK_TRANSFER) return choice === DEPOSIT ? {
    title: 'Seña por transferencia bancaria',
    detail: 'Transferís la seña y subís el comprobante. El resto lo pagás el día del turno.',
  } : {
    title: 'Total por transferencia bancaria',
    detail: 'Transferís el total y subís el comprobante. El día del turno no pagás nada.',
  };
  return price > 0 ? {
    title: 'Pagar al asistir',
    detail: 'No pagás nada ahora. La estética aprueba la solicitud y pagás en el local.',
  } : {
    title: 'Reservar sin anticipo',
    detail: 'Este tratamiento no tiene costo. La estética aprueba la solicitud.',
  };
}

function option(method, choice, amount, price) {
  const dueNow = amount;
  return {
    id: `${method}:${choice}`,
    method,
    choice,
    amount,
    dueNow,
    dueLater: Math.max(price - dueNow, 0),
    ...describe(method, choice, price),
  };
}

/**
 * Lista de opciones válidas para el resumen de reserva, en el orden en que se muestran.
 * Son las mismas reglas que valida el backend al crear la reserva (BookingRequestService):
 * - Transferencia y Mercado Pago, con la seña o con el total, si el importe es mayor a cero y el
 *   medio está habilitado en la configuración global de pagos.
 * - Si el importe es cero, se ofrece sin anticipo para servicios gratuitos o efectivo
 *   al asistir para servicios con precio cuando esa opción está habilitada.
 * @param {import('../../api/types.js').BookingPreview | null} preview
 */
export function buildPaymentOptions(preview) {
  if (!preview) return [];
  const terms = preview.paymentConditions;
  const price = Number(preview.price);
  const deposit = Number(preview.deposit);
  const transfer = terms?.transferEnabled === true && terms?.transferAvailable === true;
  const mercadoPago = terms?.mercadoPagoEnabled === true && terms?.mercadoPagoAvailable === true;
  const options = [];
  const choices = terms?.paymentMode === 'FULL_PAYMENT' ? [FULL] : [DEPOSIT, FULL];
  choices.forEach((choice) => {
    // Si la seña cubre el precio, la opción es en realidad pagar el total.
    if (choice === DEPOSIT && choices.includes(FULL) && price > 0 && deposit >= price) return;
    const amount = choice === FULL ? price : deposit;
    if (amount === 0) {
      if (price === 0) options.push(option(NO_UPFRONT, choice, 0, price));
      else if (terms?.cashEnabled === true) options.push(option(CASH, choice, 0, price));
      return;
    }
    if (transfer) options.push(option(BANK_TRANSFER, choice, amount, price));
    if (mercadoPago) options.push(option(MERCADO_PAGO, choice, amount, price));
  });
  // Un servicio gratis da «sin anticipo» con la seña y con el total: alcanza con una.
  return options.filter((item, index) => item.method !== NO_UPFRONT
    || options.findIndex((other) => other.method === NO_UPFRONT) === index);
}

/**
 * Opción marcada al abrir la pantalla: la del modo de pago del tratamiento (seña o total)
 * que no sea Mercado Pago; Mercado Pago solo queda preseleccionado si es el único medio.
 * @param {ReturnType<typeof buildPaymentOptions>} options
 * @param {import('../../api/types.js').BookingPreview | null} preview
 */
export function defaultPaymentOption(options, preview) {
  if (!options.length) return null;
  const preferred = preview?.paymentConditions?.paymentMode === 'FULL_PAYMENT' ? FULL : DEPOSIT;
  const offline = options.filter((item) => item.method !== MERCADO_PAGO);
  return offline.find((item) => item.choice === preferred) || offline[0]
    || options.find((item) => item.choice === preferred) || options[0];
}
