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
