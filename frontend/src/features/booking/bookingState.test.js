import { describe, expect, it } from 'vitest';
import { bookingReference, bookingSteps, bookingTone, needsClientAction, splitBookings, filterByTone, countByTone } from './bookingState.js';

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
