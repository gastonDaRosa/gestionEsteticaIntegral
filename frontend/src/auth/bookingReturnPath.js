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
  '/admin/agenda', '/admin/pagos', '/admin/usuarios', '/admin/comprobantes'];
export function adminReturnPath(search) {
  const target = new URLSearchParams(search).get('returnTo');
  return adminPaths.includes(target) ? target : '/admin';
}

const STAFF_ROLES = ['ADMIN', 'COLLABORATOR'];

export function isStaffRole(role) {
  return STAFF_ROLES.includes(role);
}

/** Inicio de cada rol: el personal (ADMIN y COLLABORATOR) va al panel; las clientas, a "Mi cuenta". */
export function homePathForRole(role) {
  return isStaffRole(role) ? '/admin' : '/mi-cuenta';
}

/**
 * Destino después de ingresar desde el sitio público. Si venía de una reserva, vuelve a ella;
 * si no, va al inicio de su rol.
 */
export function postLoginPath(search, role) {
  const booking = bookingReturnPath(search);
  if (booking !== '/mi-cuenta') return booking;
  return homePathForRole(role);
}

/**
 * Destino después de ingresar desde cualquier formulario. `staffReturnTo` (la sección del panel que
 * se pidió desde /admin/ingresar) solo se respeta para el personal: una clienta nunca termina en /admin.
 */
export function loginDestination(search, role, staffReturnTo) {
  if (staffReturnTo && isStaffRole(role)) return staffReturnTo;
  return postLoginPath(search, role);
}
