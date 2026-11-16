import { describe, expect, it } from 'vitest';
import { buildPaymentOptions, defaultPaymentOption } from './paymentOptions.js';

const base = { price: 1800, deposit: 500 };
const ids = (preview) => buildPaymentOptions(preview).map((option) => option.id);
const allMethods = { paymentMode: 'DEPOSIT', mercadoPagoEnabled: true, mercadoPagoAvailable: true,
  transferEnabled: true, transferAvailable: true, cashEnabled: false };

describe('buildPaymentOptions', () => {
  it('ofrece seña o total por transferencia y por Mercado Pago', () => {
    const preview = { ...base, paymentConditions: allMethods };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:DEPOSIT', 'MERCADO_PAGO:DEPOSIT',
      'BANK_TRANSFER:FULL', 'MERCADO_PAGO:FULL']);
    const [, depositOnline, , fullOnline] = buildPaymentOptions(preview);
    expect(depositOnline).toMatchObject({ amount: 500, dueNow: 500, dueLater: 1300, title: 'Seña con Mercado Pago' });
    expect(fullOnline).toMatchObject({ amount: 1800, dueNow: 1800, dueLater: 0, title: 'Total con Mercado Pago' });
  });

  it('no ofrece Mercado Pago si no está habilitado o no está configurado', () => {
    expect(ids({ ...base, paymentConditions: { ...allMethods, mercadoPagoEnabled: false } }))
      .toEqual(['BANK_TRANSFER:DEPOSIT', 'BANK_TRANSFER:FULL']);
    expect(ids({ ...base, paymentConditions: { ...allMethods, mercadoPagoAvailable: false } }))
      .toEqual(['BANK_TRANSFER:DEPOSIT', 'BANK_TRANSFER:FULL']);
  });

  it('no ofrece transferencia sin cuentas cargadas', () => {
    expect(ids({ ...base, paymentConditions: { ...allMethods, transferAvailable: false } }))
      .toEqual(['MERCADO_PAGO:DEPOSIT', 'MERCADO_PAGO:FULL']);
  });

  it('con seña cero y pago al asistir habilitado ofrece no pagar nada ahora', () => {
    const preview = { price: 1000, deposit: 0, paymentConditions: { ...allMethods, cashEnabled: true } };
    expect(ids(preview)).toEqual(['NO_UPFRONT:DEPOSIT', 'BANK_TRANSFER:FULL', 'MERCADO_PAGO:FULL']);
    expect(buildPaymentOptions(preview)[0]).toMatchObject({ title: 'Pagar al asistir', dueNow: 0, dueLater: 1000 });
  });

  it('con seña cero sin pago al asistir solo queda pagar el total', () => {
    const preview = { price: 1000, deposit: 0, paymentConditions: { ...allMethods, mercadoPagoEnabled: false } };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:FULL']);
  });

  it('un servicio gratis se reserva sin anticipo una sola vez', () => {
    const preview = { price: 0, deposit: 0, paymentConditions: allMethods };
    expect(ids(preview)).toEqual(['NO_UPFRONT:DEPOSIT']);
    expect(buildPaymentOptions(preview)[0].title).toBe('Reservar sin anticipo');
  });

  it('en modo pago total no ofrece seña', () => {
    const preview = { price: 1000, deposit: 1000, paymentConditions: { ...allMethods, paymentMode: 'FULL_PAYMENT',
      mercadoPagoEnabled: false } };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:FULL']);
  });

  it('no repite el medio cuando la seña es igual al total', () => {
    const preview = { price: 1000, deposit: 1000, paymentConditions: { ...allMethods, mercadoPagoEnabled: false } };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:FULL']);
  });

  it('no ofrece nada si ningún medio está habilitado', () => {
    expect(ids(base)).toEqual([]);
    expect(ids({ ...base, paymentConditions: { transferEnabled: false, mercadoPagoEnabled: false } })).toEqual([]);
  });
});

describe('defaultPaymentOption', () => {
  it('prefiere el modo del tratamiento fuera de Mercado Pago', () => {
    const preview = { ...base, paymentConditions: allMethods };
    expect(defaultPaymentOption(buildPaymentOptions(preview), preview).id).toBe('BANK_TRANSFER:DEPOSIT');
  });

  it('si Mercado Pago es el único medio, marca la seña', () => {
    const preview = { ...base, paymentConditions: { ...allMethods, transferEnabled: false } };
    expect(defaultPaymentOption(buildPaymentOptions(preview), preview).id).toBe('MERCADO_PAGO:DEPOSIT');
  });

  it('devuelve null si no hay opciones', () => {
    expect(defaultPaymentOption([], base)).toBeNull();
  });
});
