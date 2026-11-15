// @ts-check
// Formato único de importes en pesos uruguayos para todo el sitio.
const pesos = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });
const roundPesos = new Intl.NumberFormat('es-UY', {
  style: 'currency', currency: 'UYU', maximumFractionDigits: 0,
});

/** "$ 1.800,00". Para resúmenes y comprobantes. */
export const formatMoney = (value) => pesos.format(Number(value));

/** "$ 1.800" si no tiene centésimos, para listas y botones. */
export function formatMoneyShort(value) {
  const amount = Number(value);
  return Number.isInteger(amount) ? roundPesos.format(amount) : pesos.format(amount);
}
