import { formatMoneyShort } from '../../utils/money.js';
import { normalizeSearch } from '../../utils/text.js';
import { plainText } from '../../utils/richText.js';

const PALETTES = 4;

/** Color estable por servicio para la miniatura, hasta que los servicios tengan foto. */
export function servicePalette(id = '') {
  let hash = 0;
  for (const character of String(id)) hash = (hash * 31 + character.charCodeAt(0)) >>> 0;
  return hash % PALETTES;
}

/** "60 min · $ 1.800 · seña $ 500". */
export function serviceFacts(service) {
  const deposit = Number(service.currentDeposit);
  return [
    `${service.durationMinutes} min`,
    formatMoneyShort(service.currentPrice),
    deposit > 0 ? `seña ${formatMoneyShort(deposit)}` : 'sin seña',
  ].join(' · ');
}

/** Filtra por nombre o descripción, sin distinguir mayúsculas ni tildes. */
export function filterServices(services, query) {
  const wanted = normalizeSearch(query);
  if (!wanted) return services;
  return services.filter((service) =>
    normalizeSearch(`${service.name} ${plainText(service.description)}`).includes(wanted));
}
