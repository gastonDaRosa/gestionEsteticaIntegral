const SPA_PATH_PARAMETER = '__spa_path';

/** Restore the original same-origin route after Azure Storage serves public/404.html. */
export function restoreSpaPath(browserWindow = window) {
  const current = new URL(browserWindow.location.href);
  const requestedPath = current.searchParams.get(SPA_PATH_PARAMETER);
  if (!requestedPath?.startsWith('/') || requestedPath.startsWith('//')) return false;

  const destination = new URL(requestedPath, current.origin);
  if (destination.origin !== current.origin) return false;

  browserWindow.history.replaceState(
    browserWindow.history.state,
    '',
    destination.pathname + destination.search + destination.hash
  );
  return true;
}
