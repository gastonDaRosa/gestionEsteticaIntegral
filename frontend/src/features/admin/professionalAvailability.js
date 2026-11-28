/**
 * Los tres tipos de horario de un servicio asignado a una profesional, con nombres de uso diario.
 * Los valores son los del backend (AvailabilityMode).
 */
export const AVAILABILITY_MODES = [
  ['CENTER_HOURS', 'Cuando abre el centro', 'Toma las franjas vigentes del centro.'],
  ['GENERAL', 'En su horario de siempre', 'Usa el horario habitual de la profesional.'],
  ['SPECIFIC_WINDOWS', 'Solo en días y horas especiales', 'Se reserva solo en las franjas que cargues para este servicio.'],
];

export const availabilityModeName = (mode) => AVAILABILITY_MODES.find(([value]) => value === mode)?.[1] ?? mode;
export const availabilityModeHint = (mode) => AVAILABILITY_MODES.find(([value]) => value === mode)?.[2] ?? '';

/** ¿La profesional tiene un horario habitual activo? */
export const hasOwnHours = (professional) => Boolean(professional?.weeklySlots?.some((slot) => slot.enabled));

/**
 * Horario con el que se asigna un servicio sin preguntar: el de siempre de la profesional si lo
 * tiene, y si no, el del centro. Se cambia después en la tarjeta del servicio.
 */
export const defaultAvailabilityMode = (professional) => (hasOwnHours(professional) ? 'GENERAL' : 'CENTER_HOURS');

/** Profesionales que hoy ofrecen el servicio. */
export const professionalsFor = (professionals, serviceId) => (professionals || [])
  .filter((professional) => professional.services?.some((offering) => offering.serviceId === serviceId
    && offering.enabled));

const DAYS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

/**
 * Horario del centro en una línea, juntando los días seguidos con el mismo horario:
 * "Lunes a viernes 09:00–19:00; sábado 09:00–13:00".
 */
export function centerSummary(slots) {
  const byDay = DAYS.map((_, index) => slots
    .filter((slot) => slot.weekday === index + 1)
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
    .map((slot) => `${slot.startTime.slice(0, 5)}–${slot.endTime.slice(0, 5)}`)
    .join(' y '));
  const groups = [];
  byDay.forEach((hours, index) => {
    if (!hours) return;
    const last = groups[groups.length - 1];
    if (last && last.hours === hours && last.to === index - 1) last.to = index;
    else groups.push({ from: index, to: index, hours });
  });
  return groups.map(({ from, to, hours }, position) => {
    const name = (index) => (position === 0 && index === from ? DAYS[index] : DAYS[index].toLowerCase());
    const range = from === to ? name(from)
      : `${name(from)} ${to === from + 1 ? 'y' : 'a'} ${DAYS[to].toLowerCase()}`;
    return `${range} ${hours}`;
  }).join('; ');
}
