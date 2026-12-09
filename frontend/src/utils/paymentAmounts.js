// Decimal arithmetic mirrors BigDecimal HALF_UP without floating point rounding.
export function percentageAmount(price, percentage) {
  if (![price, percentage].every((value) => /^\d+(\.\d{1,2})?$/.test(String(value)))) return NaN;
  const hundredths = (value) => {
    const [whole, fraction = ''] = String(value).split('.');
    return BigInt(whole || '0') * 100n + BigInt(fraction.padEnd(2, '0').slice(0, 2));
  };
  const cents = (hundredths(price) * hundredths(percentage) + 5000n) / 10000n;
  return `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`;
}
