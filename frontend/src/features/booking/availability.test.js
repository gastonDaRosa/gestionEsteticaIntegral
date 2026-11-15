import { expect, it } from 'vitest';
import { ANY_PROFESSIONAL, groupByPeriod, visibleSlots } from './availability.js';

const slot = (time, professionalServiceId = 'leniza') => ({
  professionalServiceId, professionalName: professionalServiceId, startsAt: `2026-11-16T${time}:00` });

it('con "Cualquiera" muestra cada hora una vez, ordenada', () => {
  const slots = [slot('10:00', 'ana'), slot('09:00'), slot('10:00')];
  expect(visibleSlots(slots, ANY_PROFESSIONAL).map((item) => item.startsAt.slice(11, 16)))
    .toEqual(['09:00', '10:00']);
});

it('con un profesional elegido muestra solo sus horarios', () => {
  const slots = [slot('10:00', 'ana'), slot('09:00')];
  expect(visibleSlots(slots, 'ana')).toEqual([slots[0]]);
});

it('agrupa en mañana, tarde y noche sin grupos vacíos', () => {
  const groups = groupByPeriod([slot('09:00'), slot('11:59'), slot('12:00'), slot('19:30')]);
  expect(groups.map((group) => [group.label, group.slots.length]))
    .toEqual([['Mañana', 2], ['Tarde', 1], ['Noche', 1]]);
  expect(groupByPeriod([slot('15:00')]).map((group) => group.label)).toEqual(['Tarde']);
});
