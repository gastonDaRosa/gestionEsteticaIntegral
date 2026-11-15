import { expect, it } from 'vitest';
import { filterServices, serviceFacts, servicePalette } from './serviceDisplay.js';

const services = [
  { id: '1', name: 'Depilación láser', description: 'Piernas', durationMinutes: 40, currentPrice: 2400, currentDeposit: 600 },
  { id: '2', name: 'Masaje', description: 'Descontracturante', durationMinutes: 50, currentPrice: 1500, currentDeposit: 0 },
];

it('busca sin tildes ni mayúsculas en nombre y descripción', () => {
  expect(filterServices(services, 'depilacion').map((item) => item.id)).toEqual(['1']);
  expect(filterServices(services, 'DESCONTRACT').map((item) => item.id)).toEqual(['2']);
  expect(filterServices(services, '  ')).toBe(services);
});

it('resume duración, precio y seña', () => {
  expect(serviceFacts(services[0])).toMatch(/^40 min · \$\s2\.400 · seña \$\s600$/);
  expect(serviceFacts(services[1])).toMatch(/sin seña$/);
});

it('asigna siempre el mismo color al mismo servicio', () => {
  expect(servicePalette('abc')).toBe(servicePalette('abc'));
  expect(servicePalette('abc')).toBeLessThan(4);
});
