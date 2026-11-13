const UUID = '[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}';
const PAYMENT_RETURN = new RegExp(`^/reservas/${UUID}/pago/retorno/(aprobado|pendiente|rechazado)$`);
const BOOKING_DETAILS = new RegExp(`^/mis-turnos/${UUID}$`);

/** Only known internal booking paths are accepted; external URLs never become redirect targets. */
export function bookingReturnPath(search) {
  const target = new URLSearchParams(search).get('returnTo');
  if (!target?.startsWith('/') || target.startsWith('//')) return '/mi-cuenta';
  const parsed = new URL(target, 'http://local.invalid');
  if (parsed.origin !== 'http://local.invalid' || parsed.hash) return '/mi-cuenta';
  const allowed = parsed.pathname === '/reservar'
    || PAYMENT_RETURN.test(parsed.pathname)
    || BOOKING_DETAILS.test(parsed.pathname);
  return allowed ? parsed.pathname + parsed.search : '/mi-cuenta';
}

const adminPaths = ['/admin', '/admin/pendientes', '/admin/turnos', '/admin/servicios', '/admin/profesionales',
  '/admin/agenda', '/admin/pagos', '/admin/usuarios'];
export function adminReturnPath(search) {
  const target = new URLSearchParams(search).get('returnTo');
  return adminPaths.includes(target) ? target : '/admin';
}

const STAFF_ROLES = ['ADMIN', 'COLLABORATOR'];

/**
 * Destino después de ingresar desde el sitio público. Si venía de una reserva, vuelve a ella;
 * si no, el personal va al panel y las clientas a "Mi cuenta".
 */
export function postLoginPath(search, role) {
  const booking = bookingReturnPath(search);
  if (booking !== '/mi-cuenta') return booking;
  return STAFF_ROLES.includes(role) ? '/admin' : '/mi-cuenta';
}
