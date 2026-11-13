import { expect, it } from 'vitest';
import { percentageAmount } from './paymentAmounts.js';

it('redondea porcentajes a centésimos como el backend, sin errores de coma flotante', () => {
  expect(percentageAmount('1234.50', '15')).toBe('185.18');
  expect(percentageAmount('10.05', '10')).toBe('1.01');
  expect(percentageAmount('0', '100')).toBe('0.00');
  expect(percentageAmount('9999999999.99', '100')).toBe('9999999999.99');
  expect(percentageAmount('1000', '')).toBeNaN();
});
