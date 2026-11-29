// Menú del panel según rol y permisos. La API valida los permisos reales;
// esto solo decide qué accesos se muestran.
// - daily: el trabajo de todos los días. En el celular va completo en la barra inferior.
// - settings: lo que se configura de vez en cuando. En el celular se abre desde "Más".

export function adminNavigation(role, permissions = []) {
  if (role === 'ADMIN') {
    return {
      daily: [
        { to: '/admin', label: 'Hoy', icon: 'home', end: true },
        { to: '/admin/turnos', label: 'Agenda', icon: 'calendar' },
        { to: '/admin/pendientes', label: 'Pendientes', icon: 'inbox', badge: true },
      ],
      settings: [
        { to: '/admin/servicios', label: 'Servicios', icon: 'sparkle' },
        { to: '/admin/profesionales', label: 'Profesionales', icon: 'person' },
        { to: '/admin/agenda', label: 'Horarios', icon: 'clock' },
        { to: '/admin/pagos', label: 'Pagos', icon: 'card' },
        { to: '/admin/usuarios', label: 'Usuarios y roles', icon: 'shield' },
        { to: '/admin/comprobantes', label: 'Historial de comprobantes', icon: 'file' },
      ],
    };
  }
  return {
    daily: [
      { to: '/admin', label: 'Hoy', icon: 'home', end: true },
      { to: '/admin/turnos', label: 'Mis turnos', icon: 'calendar' },
      { to: '/admin/pendientes', label: 'Pendientes', icon: 'inbox', badge: true },
    ],
    settings: [
      { to: '/admin/profesionales', label: 'Mis horarios', icon: 'clock' },
      ...(permissions.includes('MANAGE_SERVICES')
        ? [{ to: '/admin/servicios', label: 'Servicios', icon: 'sparkle' }] : []),
      ...(permissions.includes('MANAGE_AGENDA')
        ? [{ to: '/admin/agenda', label: 'Horarios del centro', icon: 'clock' }] : []),
    ],
  };
}
