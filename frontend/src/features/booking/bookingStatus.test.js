import { describe, expect, it } from 'vitest';
import { bookingStatusInfo, bookingTone, PANEL_TONES, statusLabel, statusTone, TONES, paymentStatusLabel } from './bookingStatus.js';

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

describe('situación del pago para la clienta (CU13)', () => {
  it('sin pago, explica según el medio elegido sin mostrarlo como rechazado (A3)', () => {
    expect(paymentStatusLabel({ paymentMethod: 'BANK_TRANSFER', paymentStatus: null }))
      .toBe('Todavía no registramos tu pago');
    expect(paymentStatusLabel({ paymentMethod: 'MERCADO_PAGO' })).toBe('Todavía no registramos tu pago');
    expect(paymentStatusLabel({ paymentMethod: 'CASH', paymentStatus: null }))
      .toBe('Se paga en efectivo al asistir');
    expect(paymentStatusLabel({ paymentMethod: 'NO_UPFRONT', paymentStatus: null }))
      .toBe('No requiere pago anticipado');
  });

  it('sin medio ni pago, indica que la reserva está respaldada con cuponera (A3)', () => {
    expect(paymentStatusLabel({ paymentMethod: null, paymentStatus: null })).toBe('Respaldada con cuponera');
  });

  it('un pago pendiente o en revisión no se muestra como aprobado (E4)', () => {
    expect(paymentStatusLabel({ paymentMethod: 'BANK_TRANSFER', paymentStatus: 'PENDING_VALIDATION' }))
      .toBe('En revisión');
    expect(paymentStatusLabel({ paymentMethod: 'MERCADO_PAGO', paymentStatus: 'PENDING' })).toBe('Pendiente');
  });

  it.each(['PENDING', 'PENDING_VALIDATION', 'PENDING_COLLECTION', 'APPROVED', 'APPROVED_BUT_BLOCKED',
    'REJECTED', 'REFUNDED', 'COMPENSATED'])('%s tiene un texto propio', (paymentStatus) => {
    expect(paymentStatusLabel({ paymentMethod: 'MERCADO_PAGO', paymentStatus }))
      .not.toBe('Estado del pago no disponible');
  });

  it('un estado desconocido muestra un texto por defecto en lugar de quedar vacío', () => {
    expect(paymentStatusLabel({ paymentMethod: 'MERCADO_PAGO', paymentStatus: 'FOO' }))
      .toBe('Estado del pago no disponible');
  });
});
