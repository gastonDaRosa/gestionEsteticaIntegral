// Menú del panel según rol y permisos. La API valida los permisos reales;
// esto solo decide qué accesos se muestran. `quick: false` deja el acceso en el
// menú lateral (y en "Más" en el celular) pero fuera de la barra inferior.

export function adminNavigation(role, permissions = []) {
  if (role === 'ADMIN') {
    return {
      daily: [
        { to: '/admin', label: 'Hoy', icon: 'home', end: true },
        { to: '/admin/turnos', label: 'Agenda', icon: 'calendar' },
        { to: '/admin/pendientes', label: 'Pendientes', icon: 'inbox', badge: true },
        { to: '/admin/comprobantes', label: 'Comprobantes', icon: 'file', quick: false },
      ],
      settings: [
        { to: '/admin/servicios', label: 'Servicios', icon: 'sparkle' },
        { to: '/admin/profesionales', label: 'Profesionales', icon: 'person' },
        { to: '/admin/agenda', label: 'Horarios del centro', icon: 'clock' },
        { to: '/admin/pagos', label: 'Configuración de pagos', icon: 'card' },
        { to: '/admin/usuarios', label: 'Usuarios y roles', icon: 'shield' },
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
        ? [{ to: '/admin/agenda', label: 'Horarios del centro', icon: 'calendar' }] : []),
    ],
  };
}
