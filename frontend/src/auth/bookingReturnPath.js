/** Only booking return paths are accepted; external URLs never become redirect targets. */
export function bookingReturnPath(search) {
  const target = new URLSearchParams(search).get('returnTo');
  if (!target?.startsWith('/reservar?')) return '/mi-cuenta';
  const parsed = new URL(target, 'http://local.invalid');
  return parsed.pathname === '/reservar' ? parsed.pathname + parsed.search : '/mi-cuenta';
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
