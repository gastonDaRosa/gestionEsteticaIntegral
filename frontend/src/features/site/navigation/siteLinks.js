// Enlaces del sitio público. Las secciones que todavía no tienen contenido (packs, cuponeras,
// preguntas frecuentes, orientación, nosotros) siguen existiendo como rutas, pero no se
// muestran en la navegación hasta que estén listas: se habilitan agregándolas acá.

export const visitorLinks = [
  { to: '/', label: 'Inicio', end: true },
  { to: '/tratamientos', label: 'Tratamientos' },
];

// En el sitio público "Mis turnos" son las reservas propias, también para el personal.
export const clientLinks = [
  { to: '/mi-cuenta', label: 'Inicio', icon: 'home', end: true },
  { to: '/tratamientos', label: 'Tratamientos', icon: 'sparkle' },
  { to: '/mis-turnos', label: 'Mis turnos', icon: 'bookings' },
  { to: '/mi-perfil', label: 'Perfil', icon: 'person' },
];
