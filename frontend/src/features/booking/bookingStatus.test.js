import { describe, expect, it } from 'vitest';
import { bookingStatusInfo, bookingTone, PANEL_TONES, statusLabel, statusTone, TONES } from './bookingStatus.js';

const STATUSES = ['PENDING_ADMIN_APPROVAL', 'PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION',
  'PENDING_CASH_APPROVAL', 'CONFIRMED', 'EXPIRED', 'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS',
  'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW'];

describe('tabla de estados de reserva', () => {
  it.each(STATUSES)('%s tiene texto y color en el sitio y en el panel', (status) => {
    const booking = { status };
    const [title, description] = bookingStatusInfo(booking);
    expect(title).not.toBe('Estado de la reserva');
    expect(description).toBeTruthy();
    expect(Object.values(TONES)).toContain(bookingTone(booking));
    expect(Object.values(PANEL_TONES)).toContain(statusTone(booking));
  });

  it('el pago define el estado antes que la reserva', () => {
    expect(statusLabel({ status: 'PENDING_PAYMENT', paymentMethod: 'MERCADO_PAGO' })).toBe('Pago en línea pendiente');
    expect(statusLabel({ status: 'EXPIRED', paymentStatus: 'REJECTED' })).toBe('Pago rechazado');
    expect(bookingTone({ status: 'EXPIRED', paymentStatus: 'APPROVED_BUT_BLOCKED' })).toBe(TONES.CLOSED);
    expect(statusTone({ status: 'EXPIRED', paymentStatus: 'APPROVED_BUT_BLOCKED' })).toBe(PANEL_TONES.WARNING);
  });

  it('un estado desconocido no rompe la pantalla', () => {
    expect(bookingStatusInfo({ status: 'NUEVO' })[0]).toBe('Estado de la reserva');
  });
});
