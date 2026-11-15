// @ts-check
// Opciones de pago que ve la clienta al confirmar un turno.
//
// El backend recibe dos datos separados: el medio (paymentMethod) y cuánto se paga por
// adelantado (paymentChoice: DEPOSIT = seña, FULL = total). Para la clienta es una sola
// decisión, así que acá se combinan en una lista de opciones válidas según las condiciones
// de pago vigentes del tratamiento (preview.paymentConditions).

export const PAYMENT_METHODS = Object.freeze({
  MERCADO_PAGO: 'MERCADO_PAGO',
  BANK_TRANSFER: 'BANK_TRANSFER',
  CASH: 'CASH',
  NO_UPFRONT: 'NO_UPFRONT',
});

export const PAYMENT_CHOICES = Object.freeze({ DEPOSIT: 'DEPOSIT', FULL: 'FULL' });

const { MERCADO_PAGO, BANK_TRANSFER, CASH, NO_UPFRONT } = PAYMENT_METHODS;
const { DEPOSIT, FULL } = PAYMENT_CHOICES;

function describe(method, choice) {
  if (method === MERCADO_PAGO) return {
    title: 'Mercado Pago',
    detail: 'Pagás el total en línea. El turno se confirma cuando se acredita el pago.',
  };
  if (method === BANK_TRANSFER) return choice === DEPOSIT ? {
    title: 'Seña por transferencia bancaria',
    detail: 'Transferís la seña y subís el comprobante. El resto lo pagás el día del turno.',
  } : {
    title: 'Total por transferencia bancaria',
    detail: 'Transferís el total y subís el comprobante. El día del turno no pagás nada.',
  };
  if (method === CASH) return {
    title: 'Efectivo al asistir',
    detail: 'La estética aprueba la solicitud y pagás en el local.',
  };
  return {
    title: 'Reservar sin anticipo',
    detail: 'No pagás nada ahora. La estética aprueba la solicitud.',
  };
}

function option(method, choice, amount, price) {
  const paysNow = method === MERCADO_PAGO || method === BANK_TRANSFER;
  const dueNow = paysNow ? amount : 0;
  return {
    id: `${method}:${choice}`,
    method,
    choice,
    amount,
    dueNow,
    dueLater: Math.max(price - dueNow, 0),
    ...describe(method, choice),
  };
}

/** Medios habilitados para un importe adelantado mayor a cero. */
function methodsForAmount(terms, price, deposit) {
  const methods = [];
  if (!terms || (terms.cashEnabled && deposit === 0 && price > 0)) methods.push(CASH);
  if (terms?.transferEnabled !== false && terms?.transferAvailable !== false) methods.push(BANK_TRANSFER);
  return methods;
}

/**
 * Lista de opciones válidas para el resumen de reserva, en el orden en que se muestran.
 * Reglas iguales a las que valida el backend al crear la reserva.
 * @param {import('../../api/types.js').BookingPreview | null} preview
 */
export function buildPaymentOptions(preview) {
  if (!preview) return [];
  const terms = preview.paymentConditions;
  const price = Number(preview.price);
  const deposit = Number(preview.deposit);
  const options = [];
  const seen = new Set();
  const add = (method, choice, amount) => {
    // Un mismo medio no se ofrece dos veces con el mismo importe (por ejemplo, seña igual al total).
    const key = method === NO_UPFRONT || method === CASH ? method : `${method}:${amount}`;
    if (seen.has(key)) return;
    seen.add(key);
    options.push(option(method, choice, amount, price));
  };

  if (terms?.mercadoPagoEnabled === true && terms?.mercadoPagoAvailable === true && price > 0) {
    add(MERCADO_PAGO, FULL, price);
  }
  const choices = terms?.paymentMode === 'FULL_PAYMENT' ? [FULL] : [DEPOSIT, FULL];
  choices.forEach((choice) => {
    // Si la seña cubre el precio, la opción es en realidad pagar el total.
    if (choice === DEPOSIT && price > 0 && deposit >= price) return;
    const amount = choice === FULL ? price : deposit;
    if (amount === 0) add(NO_UPFRONT, choice, 0);
    else methodsForAmount(terms, price, deposit).forEach((method) => add(method, choice, amount));
  });
  return options;
}

/**
 * Opción marcada al abrir la pantalla: la del modo de pago del tratamiento (seña o total)
 * que no sea Mercado Pago; Mercado Pago solo queda preseleccionado si es la única opción.
 * @param {ReturnType<typeof buildPaymentOptions>} options
 * @param {import('../../api/types.js').BookingPreview | null} preview
 */
export function defaultPaymentOption(options, preview) {
  if (!options.length) return null;
  const preferred = preview?.paymentConditions?.paymentMode === 'FULL_PAYMENT' ? FULL : DEPOSIT;
  const offline = options.filter((item) => item.method !== MERCADO_PAGO);
  return offline.find((item) => item.choice === preferred) || offline[0] || options[0];
}
