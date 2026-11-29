import { describe, expect, it } from 'vitest';
import {
  availableActions, bookingReference, bookingSteps, bookingTone, cancellationConsequences, countByTone, filterByTone,
  changeDeadlineLabel, needsClientAction, paymentSummary, rescheduleConsequences, splitBookings,
} from './bookingState.js';

const now = new Date('2026-11-15T12:00:00').getTime();
const booking = (overrides) => ({ bookingId: 'b1', startsAt: '2026-11-16T10:00:00',
  status: 'PENDING_PAYMENT', paymentMethod: 'BANK_TRANSFER', heldUntil: '2026-11-15T22:00:00', ...overrides });

describe('estado de la reserva para la clienta', () => {
  it('clasifica cada estado en una familia visual', () => {
    expect(bookingTone(booking())).toBe('action');
    expect(bookingTone(booking({ status: 'PENDING_TRANSFER_VALIDATION' }))).toBe('waiting');
    expect(bookingTone(booking({ status: 'CONFIRMED' }))).toBe('ok');
    expect(bookingTone(booking({ status: 'EXPIRED' }))).toBe('closed');
    expect(bookingTone(booking({ paymentStatus: 'REJECTED' }))).toBe('closed');
    expect(bookingTone(booking({ paymentMethod: 'MERCADO_PAGO', paymentStatus: 'REJECTED' }))).toBe('action');
  });

  it('pide acción solo mientras no venció la retención', () => {
    expect(needsClientAction(booking(), now)).toBe(true);
    expect(needsClientAction(booking({ heldUntil: '2026-11-15T08:00:00' }), now)).toBe(false);
    expect(needsClientAction(booking({ status: 'CONFIRMED' }), now)).toBe(false);
  });

  it('separa próximos (por fecha) de anteriores (más reciente primero)', () => {
    const later = booking({ bookingId: 'later', startsAt: '2026-11-28T15:00:00', status: 'CONFIRMED' });
    const soon = booking({ bookingId: 'soon' });
    const done = booking({ bookingId: 'done', startsAt: '2026-10-30T15:00:00', status: 'ATTENDED' });
    const expired = booking({ bookingId: 'expired', status: 'EXPIRED' });
    const { upcoming, past } = splitBookings([later, done, soon, expired], now);
    expect(upcoming.map((item) => item.bookingId)).toEqual(['soon', 'later']);
    expect(past.map((item) => item.bookingId)).toEqual(['expired', 'done']);
  });

  it('arma los pasos según el medio y el estado', () => {
    expect(bookingSteps(booking())).toEqual([
      { label: 'Solicitado', state: 'done' }, { label: 'Pago', state: 'current' },
      { label: 'Confirmado', state: 'todo' }]);
    expect(bookingSteps(booking({ paymentMethod: 'CASH', status: 'PENDING_CASH_APPROVAL' }))[1].label)
      .toBe('Aprobación');
    expect(bookingSteps(booking({ status: 'CONFIRMED' })).every((step) => step.state === 'done')).toBe(true);
    expect(bookingSteps(booking({ status: 'EXPIRED' }))).toBeNull();
  });

  it('acorta el número de reserva', () => {
    expect(bookingReference('b1b1b1b1-0000-0000-0000-000000000001')).toBe('B1B1B1B1');
  });

  it('filtra y cuenta las reservas por familia de estado', () => {
    const pending = booking({ bookingId: 'pending' });                // da 'action'
    const review = booking({ bookingId: 'review', status: 'PENDING_TRANSFER_VALIDATION' }); // 'waiting'
    const confirmed = booking({ bookingId: 'confirmed', status: 'CONFIRMED' });             // 'ok'
    const list = [pending, review, confirmed];

    expect(filterByTone(list, 'all')).toEqual(list);
    expect(filterByTone(list, 'ok').map((b) => b.bookingId)).toEqual(['confirmed']);
    expect(countByTone(list)).toEqual({ action: 1, waiting: 1, ok: 1, closed: 0 });
  });
});

describe('acciones disponibles para cancelar (CU14)', () => {
  const confirmed = (startsAt) => booking({ status: 'CONFIRMED', heldUntil: null, startsAt });

  it('permite cancelar con 24 horas exactas o más', () => {
    expect(availableActions(confirmed('2026-11-16T12:00:00'), now)).toMatchObject({ cancel: true, cancelLate: false });
    expect(availableActions(confirmed('2026-11-20T10:00:00'), now)).toMatchObject({ cancel: true, cancelLate: false });
  });

  it('con menos de 24 horas indica comunicarse con la estética en lugar de cancelar', () => {
    expect(availableActions(confirmed('2026-11-16T11:59:00'), now)).toMatchObject({ cancel: false, cancelLate: true });
  });

  it('un turno que ya empezó no ofrece ninguna acción', () => {
    expect(availableActions(confirmed('2026-11-15T12:00:00'), now)).toMatchObject({ cancel: false, cancelLate: false });
    expect(availableActions(confirmed('2026-11-14T10:00:00'), now)).toMatchObject({ cancel: false, cancelLate: false });
  });

  it.each(['PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL', 'PENDING_ADMIN_APPROVAL'])(
    'una solicitud %s vigente se puede cancelar', (status) => {
      expect(availableActions(booking({ status, startsAt: '2026-11-18T10:00:00' }), now).cancel).toBe(true);
    });

  it.each(['PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW', 'EXPIRED', 'CASH_REJECTED',
    'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS'])('una reserva %s no ofrece cancelar', (status) => {
    expect(availableActions(booking({ status, startsAt: '2026-11-18T10:00:00' }), now))
      .toMatchObject({ cancel: false, cancelLate: false });
  });

  it('una solicitud con la retención vencida ya no se ofrece cancelar', () => {
    const expired = booking({ startsAt: '2026-11-18T10:00:00', heldUntil: '2026-11-15T11:00:00' });
    expect(availableActions(expired, now)).toMatchObject({ cancel: false, cancelLate: false });
  });
});

describe('acciones disponibles para reprogramar (CU15)', () => {
  const confirmed = (overrides) => booking({ status: 'CONFIRMED', heldUntil: null, ...overrides });

  it('una confirmada o con el comprobante en revisión se puede reprogramar con 24 horas exactas o más', () => {
    expect(availableActions(confirmed({ startsAt: '2026-11-16T12:00:00' }), now).reschedule).toBe(true);
    expect(availableActions(confirmed({ status: 'PENDING_TRANSFER_VALIDATION', startsAt: '2026-11-20T10:00:00' }),
      now).reschedule).toBe(true);
  });

  it('con menos de 24 horas indica comunicarse con la estética (E1)', () => {
    expect(availableActions(confirmed({ startsAt: '2026-11-16T11:59:00' }), now))
      .toMatchObject({ reschedule: false, rescheduleLate: true, rescheduleUsed: false });
  });

  it('después de la única reprogramación ya no la ofrece y lo explica (E2)', () => {
    expect(availableActions(confirmed({ startsAt: '2026-11-20T10:00:00', clientRescheduleCount: 1 }), now))
      .toMatchObject({ reschedule: false, rescheduleLate: false, rescheduleUsed: true, cancel: true });
  });

  it('sin el contador (respuesta vieja) asume que no se reprogramó', () => {
    expect(availableActions(confirmed({ startsAt: '2026-11-20T10:00:00', clientRescheduleCount: undefined }), now)
      .reschedule).toBe(true);
  });

  it.each(['PENDING_PAYMENT', 'PENDING_CASH_APPROVAL', 'PENDING_ADMIN_APPROVAL', 'ATTENDED', 'EXPIRED',
    'CANCELLED_BY_CLIENT'])('una reserva %s no se reprograma desde la web', (status) => {
    expect(availableActions(booking({ status, startsAt: '2026-11-20T10:00:00' }), now))
      .toMatchObject({ reschedule: false, rescheduleLate: false, rescheduleUsed: false });
  });

  it('un turno que ya empezó no ofrece reprogramar', () => {
    expect(availableActions(confirmed({ startsAt: '2026-11-15T12:00:00' }), now))
      .toMatchObject({ reschedule: false, rescheduleLate: false, rescheduleUsed: false });
  });
});

describe('consecuencias de reprogramar', () => {
  it('avisa que es la única vez y que el horario actual se libera', () => {
    const notes = rescheduleConsequences(booking({ status: 'CONFIRMED' }));
    expect(notes[0]).toMatch(/única reprogramación/);
    expect(notes[1]).toMatch(/se libera/);
  });

  it('con el comprobante en revisión aclara que el plazo no cambia', () => {
    expect(rescheduleConsequences(booking({ status: 'PENDING_TRANSFER_VALIDATION' })).at(-1))
      .toMatch(/plazo para validarlo no cambia/);
  });

  it('con pago aprobado aclara que sigue asociado al turno', () => {
    expect(rescheduleConsequences(booking({ status: 'CONFIRMED', paymentStatus: 'APPROVED' })).at(-1))
      .toMatch(/sigue asociado/);
  });
});

describe('consecuencias de cancelar', () => {
  it('siempre avisa que se libera el horario y queda en el historial', () => {
    const notes = cancellationConsequences(booking());
    expect(notes[0]).toMatch(/se libera/);
    expect(notes[1]).toMatch(/historial/);
  });

  it('sin pago aprobado aclara que no hay nada que devolver', () => {
    expect(cancellationConsequences(booking()).at(-1)).toMatch(/no queda nada pendiente/);
  });

  it('con pago aprobado avisa que la estética coordina la devolución o lo deja a favor', () => {
    const paid = booking({ status: 'CONFIRMED', paymentStatus: 'APPROVED' });
    expect(cancellationConsequences(paid).at(-1)).toMatch(/devolución o dejarlo a favor/);
  });

  it('con el comprobante en revisión avisa que la estética se comunica si ya transfirió', () => {
    const review = booking({ status: 'PENDING_TRANSFER_VALIDATION', paymentStatus: 'PENDING' });
    expect(cancellationConsequences(review).at(-1)).toMatch(/Si ya transferiste/);
  });
});

describe('resumen del turno', () => {
  const money = (value) => '$ ' + value;
  const priced = (overrides) => booking({ agreedPrice: 1800, agreedDeposit: 500, requestedPaymentAmount: 500, ...overrides });

  it('muestra el plazo para cambiar el turno como fecha y hora, 24 horas antes', () => {
    expect(changeDeadlineLabel('2026-12-01T10:00:00')).toBe('lunes 30 de noviembre a las 10:00');
    expect(changeDeadlineLabel('2027-01-01T09:30:00')).toBe('jueves 31 de diciembre a las 09:30');
  });

  it('resume lo pagado y lo que queda para el local', () => {
    expect(paymentSummary(priced({ status: 'CONFIRMED', paymentStatus: 'APPROVED' }), money))
      .toEqual(['Pagaste $ 500 de seña por transferencia.', 'Te quedan $ 1300 para pagar en el local.']);
    expect(paymentSummary(priced({ status: 'CONFIRMED', paymentStatus: 'APPROVED', requestedPaymentAmount: 1800 }), money))
      .toEqual(['Pagaste el total, $ 1800, por transferencia.']);
  });

  it('antes de pagar dice cuánto falta para confirmar', () => {
    expect(paymentSummary(priced({ paymentMethod: 'MERCADO_PAGO' }), money))
      .toEqual(['Para confirmar, pagás $ 500 de seña con Mercado Pago.', 'El resto ($ 1300) lo pagás en el local.']);
  });

  it('en efectivo, sin anticipo o cancelado no habla de saldo pendiente', () => {
    expect(paymentSummary(priced({ paymentMethod: 'CASH', status: 'CONFIRMED' }), money))
      .toEqual(['Pagás $ 1800 en efectivo en el local.']);
    expect(paymentSummary(priced({ paymentMethod: 'NO_UPFRONT', status: 'CONFIRMED' }), money))
      .toEqual(['Pagás $ 1800 en el local, el día del turno.']);
    expect(paymentSummary(priced({ status: 'CANCELLED_BY_CLIENT', paymentStatus: 'APPROVED' }), money))
      .toEqual(['Pagaste $ 500 de seña por transferencia.']);
    expect(paymentSummary(priced({ status: 'CANCELLED_BY_BUSINESS', paymentStatus: 'REFUNDED' }), money))
      .toEqual(['Precio del turno: $ 1800.', 'Pago: devuelto.']);
  });
});
