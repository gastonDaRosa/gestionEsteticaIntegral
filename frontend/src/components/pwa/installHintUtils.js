/** iPhone/iPad fuera de la app instalada: ahí Safari no ofrece instalar por su cuenta. */
export function shouldShowIosInstallHint(nav = window.navigator, matchMedia = window.matchMedia) {
  const ios = /iPhone|iPad|iPod/.test(nav.userAgent)
    || (nav.platform === 'MacIntel' && nav.maxTouchPoints > 1);
  const standalone = nav.standalone === true || matchMedia?.('(display-mode: standalone)').matches;
  return ios && !standalone;
}
