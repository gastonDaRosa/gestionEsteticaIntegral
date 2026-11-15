// @ts-check
/** Minúsculas y sin tildes, para buscar "depilacion" y encontrar "Depilación". */
export function normalizeSearch(text) {
  return (text || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}
