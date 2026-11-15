import { describe, expect, it } from 'vitest';
import { buildPaymentOptions, defaultPaymentOption } from './paymentOptions.js';

const base = { price: 1800, deposit: 500 };
const ids = (preview) => buildPaymentOptions(preview).map((option) => option.id);

describe('buildPaymentOptions', () => {
  it('combina Mercado Pago (total) con seña o total por transferencia', () => {
    const preview = { ...base, paymentConditions: { paymentMode: 'DEPOSIT', mercadoPagoEnabled: true,
      mercadoPagoAvailable: true, transferEnabled: true, transferAvailable: true, cashEnabled: false } };
    expect(ids(preview)).toEqual(['MERCADO_PAGO:FULL', 'BANK_TRANSFER:DEPOSIT', 'BANK_TRANSFER:FULL']);
    const [mercadoPago, deposit] = buildPaymentOptions(preview);
    expect(mercadoPago).toMatchObject({ amount: 1800, dueNow: 1800, dueLater: 0 });
    expect(deposit).toMatchObject({ amount: 500, dueNow: 500, dueLater: 1300 });
  });

  it('no ofrece Mercado Pago si no está habilitado, no está configurado o el precio es cero', () => {
    const terms = { mercadoPagoEnabled: true, mercadoPagoAvailable: true, transferEnabled: false };
    expect(ids({ ...base, paymentConditions: { ...terms, mercadoPagoEnabled: false } })).not.toContain('MERCADO_PAGO:FULL');
    expect(ids({ ...base, paymentConditions: { ...terms, mercadoPagoAvailable: false } })).not.toContain('MERCADO_PAGO:FULL');
    expect(ids({ price: 0, deposit: 0, paymentConditions: terms })).toEqual(['NO_UPFRONT:DEPOSIT']);
  });

  it('con seña cero ofrece reservar sin anticipo y, si hay efectivo, pagar el total al asistir', () => {
    const preview = { price: 1000, deposit: 0, paymentConditions: { paymentMode: 'DEPOSIT',
      cashEnabled: true, transferEnabled: false } };
    expect(ids(preview)).toEqual(['NO_UPFRONT:DEPOSIT', 'CASH:FULL']);
  });

  it('en modo pago total no ofrece seña', () => {
    const preview = { price: 1000, deposit: 1000, paymentConditions: { paymentMode: 'FULL_PAYMENT',
      transferEnabled: true, transferAvailable: true } };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:FULL']);
  });

  it('no repite la transferencia cuando la seña es igual al total', () => {
    const preview = { price: 1000, deposit: 1000, paymentConditions: { paymentMode: 'DEPOSIT',
      transferEnabled: true, transferAvailable: true } };
    expect(ids(preview)).toEqual(['BANK_TRANSFER:FULL']);
  });

  it('sin condiciones publicadas mantiene efectivo y transferencia, como antes', () => {
    expect(ids(base)).toEqual(['CASH:DEPOSIT', 'BANK_TRANSFER:DEPOSIT', 'BANK_TRANSFER:FULL']);
  });

  it('no ofrece nada si ningún medio está habilitado para el importe', () => {
    expect(ids({ ...base, paymentConditions: { transferEnabled: false, cashEnabled: false } })).toEqual([]);
  });
});

describe('defaultPaymentOption', () => {
  it('prefiere el modo del tratamiento fuera de Mercado Pago', () => {
    const preview = { ...base, paymentConditions: { paymentMode: 'DEPOSIT', mercadoPagoEnabled: true,
      mercadoPagoAvailable: true, transferEnabled: true, transferAvailable: true } };
    expect(defaultPaymentOption(buildPaymentOptions(preview), preview).id).toBe('BANK_TRANSFER:DEPOSIT');
  });

  it('elige Mercado Pago si es la única opción', () => {
    const preview = { ...base, paymentConditions: { mercadoPagoEnabled: true, mercadoPagoAvailable: true,
      transferEnabled: false, cashEnabled: false } };
    expect(defaultPaymentOption(buildPaymentOptions(preview), preview).id).toBe('MERCADO_PAGO:FULL');
  });

  it('devuelve null si no hay opciones', () => {
    expect(defaultPaymentOption([], base)).toBeNull();
  });
});
