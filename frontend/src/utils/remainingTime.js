// @ts-check
/** "11 h 20 min", "45 min" o "menos de 1 min" hasta `target`. Null si ya pasó. */
export function remainingTime(target, now = Date.now()) {
  const minutes = Math.floor((new Date(target).getTime() - now) / 60000);
  if (minutes < 0) return null;
  if (minutes < 1) return 'menos de 1 min';
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (!hours) return `${rest} min`;
  return rest ? `${hours} h ${rest} min` : `${hours} h`;
}
