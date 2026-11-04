export function currentLocalDate() {
  const now = new Date();
  const twoDigits = (value) => String(value).padStart(2, '0');
  return `${now.getFullYear()}-${twoDigits(now.getMonth() + 1)}-${twoDigits(now.getDate())}`;
}
