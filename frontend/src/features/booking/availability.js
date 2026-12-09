// @ts-check
// Presentación de los horarios libres que devuelve el catálogo público.

export const ANY_PROFESSIONAL = 'any';

const PERIODS = [
  { id: 'morning', label: 'Mañana', until: '12:00' },
  { id: 'afternoon', label: 'Tarde', until: '18:00' },
  { id: 'evening', label: 'Noche', until: '24:00' },
];

const timeOf = (slot) => slot.startsAt.slice(11, 16);

/**
 * Horarios a mostrar para el profesional elegido. Con "Cualquiera" se muestra cada hora
 * una sola vez y se toma el primer profesional libre a esa hora.
 * @param {import('../../api/types.js').Slot[]} slots
 * @param {string} [professional] professionalServiceId o ANY_PROFESSIONAL
 * @returns {import('../../api/types.js').Slot[]}
 */
export function visibleSlots(slots, professional = ANY_PROFESSIONAL) {
  const sorted = [...slots].sort((a, b) => a.startsAt.localeCompare(b.startsAt));
  if (professional !== ANY_PROFESSIONAL) {
    return sorted.filter((slot) => slot.professionalServiceId === professional);
  }
  const seen = new Set();
  return sorted.filter((slot) => {
    if (seen.has(slot.startsAt)) return false;
    seen.add(slot.startsAt);
    return true;
  });
}

/** Agrupa horarios en Mañana / Tarde / Noche, sin grupos vacíos. */
export function groupByPeriod(slots) {
  return PERIODS.map((period, index) => ({
    id: period.id,
    label: period.label,
    slots: slots.filter((slot) => {
      const time = timeOf(slot);
      const from = index === 0 ? '00:00' : PERIODS[index - 1].until;
      return time >= from && time < period.until;
    }),
  })).filter((group) => group.slots.length > 0);
}

export const slotTime = timeOf;
export const slotKey = (slot) => `${slot.professionalServiceId}|${slot.startsAt}`;
