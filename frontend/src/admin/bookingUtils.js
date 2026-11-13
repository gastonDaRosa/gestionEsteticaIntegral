import { bookingStatusInfo } from '../components/bookingStatusInfo.js';
import { formatTime } from '../utils/dateFormat.js';

// Utilidades compartidas por Hoy, Pendientes y Agenda. Las fechas llegan como
// LocalDateTime sin zona ("2035-06-08T10:00:00") y se interpretan en hora local.

const CLOSED = ['EXPIRED', 'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS'];

export const PAYMENT_LABELS = {
  CASH: 'Efectivo en el local',
  NO_UPFRONT: 'Sin anticipo',
  BANK_TRANSFER: 'Transferencia',
  MERCADO_PAGO: 'Mercado Pago',
};

export function paymentLabel(method) {
  return PAYMENT_LABELS[method] || 'Medio de pago sin informar';
}

/** Turnos que el personal puede resolver ahora mismo desde la bandeja. */
/** Transferencia con comprobante subido, esperando que la administración la valide. */
export function isTransferPending(item) {
  return item.status === 'PENDING_TRANSFER_VALIDATION';
}

/** Única regla de "necesita aprobación": la usan Pendientes, Hoy, Historial y el contador del menú. */
export function needsAction(item, canReviewTransfers) {
  return (canReviewTransfers && item.status === 'PENDING_ADMIN_APPROVAL') || item.status === 'PENDING_CASH_APPROVAL'
    || (canReviewTransfers && item.status === 'PENDING_TRANSFER_VALIDATION' && Boolean(item.proofId));
}

/** Turnos que siguen ocupando un horario (no vencidos ni cancelados). */
export function isActive(item) {
  return !CLOSED.includes(item.status);
}

export function startOfDay(date) {
  const day = new Date(date);
  day.setHours(0, 0, 0, 0);
  return day;
}

export function addDays(date, amount) {
  const day = new Date(date);
  day.setDate(day.getDate() + amount);
  return day;
}

/** Lunes de la semana que contiene la fecha. */
export function startOfWeek(date) {
  const day = startOfDay(date);
  const offset = (day.getDay() + 6) % 7;
  return addDays(day, -offset);
}

export function isSameDay(a, b) {
  return startOfDay(a).getTime() === startOfDay(b).getTime();
}

export function sortByStart(items) {
  return [...items].sort((a, b) => new Date(a.startsAt) - new Date(b.startsAt));
}

const longDate = new Intl.DateTimeFormat('es-UY', { weekday: 'long', day: 'numeric', month: 'long' });
const shortDate = new Intl.DateTimeFormat('es-UY', { weekday: 'short', day: 'numeric', month: 'numeric' });

export const formatLongDate = (value) => longDate.format(new Date(value));
export const formatShortDate = (value) => shortDate.format(new Date(value));

export { formatTime };

export function formatRange(item) {
  return item.endsAt ? `${formatTime(item.startsAt)} a ${formatTime(item.endsAt)}` : formatTime(item.startsAt);
}

export function capitalize(text) {
  return text ? text.charAt(0).toUpperCase() + text.slice(1) : text;
}

/** Texto corto para el plazo de retención ("Vence en 2 h"). */
export function deadlineLabel(heldUntil, now = Date.now()) {
  if (!heldUntil) return null;
  const minutes = Math.round((new Date(heldUntil).getTime() - now) / 60000);
  if (minutes <= 0) return 'Plazo vencido';
  if (minutes < 60) return `Vence en ${minutes} min`;
  const hours = Math.round(minutes / 60);
  if (hours < 48) return `Vence en ${hours} h`;
  return `Vence en ${Math.round(hours / 24)} días`;
}

export function isUrgent(heldUntil, now = Date.now()) {
  return Boolean(heldUntil) && new Date(heldUntil).getTime() - now < 3 * 60 * 60 * 1000;
}

/** Tono visual del estado. El texto del estado siempre acompaña al color. */
export function statusTone(status) {
  if (['PENDING_ADMIN_APPROVAL', 'PENDING_CASH_APPROVAL', 'PENDING_TRANSFER_VALIDATION', 'PENDING_PAYMENT',
    'PENDING_ATTENDANCE_CONFIRMATION'].includes(status)) return 'warning';
  if (status === 'CONFIRMED') return 'success';
  if (status === 'NO_SHOW' || status === 'CANCELLED_BY_BUSINESS') return 'danger';
  return 'neutral';
}

export function statusLabel(item) {
  return bookingStatusInfo(item)[0];
}
