/** Only booking return paths are accepted; external URLs never become redirect targets. */
export function bookingReturnPath(search) {
  const target = new URLSearchParams(search).get('returnTo');
  if (!target?.startsWith('/reservar?')) return '/mi-cuenta';
  const parsed = new URL(target, 'http://local.invalid');
  return parsed.pathname === '/reservar' ? parsed.pathname + parsed.search : '/mi-cuenta';
}
