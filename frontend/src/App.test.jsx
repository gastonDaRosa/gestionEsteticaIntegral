import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from './App.jsx';
import { useAuth } from './auth/AuthContext.jsx';

vi.mock('./auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('./features/booking/hooks/useMyBookings.js', () => ({
  default: () => ({ bookings: [], error: '', reload: vi.fn() }),
}));
vi.mock('./features/catalog/hooks/usePublicServices.js', () => ({
  default: () => ({ services: [], error: false, retry: vi.fn() }),
}));

vi.mock('@react-oauth/google', () => ({
  GoogleOAuthProvider: ({ children }) => children,
  GoogleLogin: () => <button type="button">Continuar con Google</button>,
  useGoogleOneTapLogin: () => {},
}));

function renderApp(path = '/', role = null) {
  useAuth.mockReturnValue({ isAuthenticated: Boolean(role), role, profile: null,
    endSession: vi.fn(), startSession: vi.fn() });
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>
  );
}

describe('Navegación pública', () => {
  it.each([
    ['/nosotros', 'Nosotros y contacto'],
    ['/contacto', 'Contacto'],
    ['/ingresar', 'Ingresar'],
    ['/registrarse', 'Registrarse'],
    ['/reservar', 'Solicitar una reserva'],
    ['/admin', 'Ingreso del personal'],
    ['/admin/usuarios', 'Ingreso del personal'],
  ])('permite entrar directamente a %s sin backend', async (path, title) => {
    renderApp(path);
    expect((await screen.findByRole('heading', { level: 1 })).textContent).toBe(title);
    expect(document.title).toBe(`${title} | Leniza Acuña`);
  });

  it('protege el panel cuando no hay sesión', async () => {
    renderApp('/admin');
    expect(await screen.findByRole('heading', { level: 1, name: 'Ingreso del personal' })).toBeTruthy();
  });

  it('protege el retorno de Mercado Pago y conserva el destino interno', () => {
    const target = '/reservas/223e4567-e89b-42d3-a456-426614174000/pago/retorno/aprobado';
    renderApp(target);
    expect(screen.getByRole('heading', { level: 1, name: 'Ingresar' })).toBeTruthy();
    expect(window.location.href).not.toContain('mercadopago');
  });

  it('muestra la navegación y el menú de cuenta para Admin', async () => {
    renderApp('/admin', 'ADMIN');
    expect((await screen.findByRole('banner')).classList.contains('admin-topbar')).toBe(true);
    expect(screen.queryByLabelText('Tipo de perfil')).toBeNull();
    const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
    ['Hoy', 'Agenda', 'Pendientes', 'Servicios', 'Profesionales', 'Horarios', 'Pagos',
      'Usuarios y roles'].forEach((name) => expect(within(navigation).getByRole('link', { name })).toBeTruthy());
    expect(within(navigation).getByRole('link', { name: 'Hoy' }).getAttribute('aria-current')).toBe('page');
    const quick = screen.getByRole('navigation', { name: 'Accesos rápidos' });
    expect(within(quick).getByRole('link', { name: 'Pendientes' }).getAttribute('href')).toBe('/admin/pendientes');
    expect(within(quick).queryByRole('link', { name: 'Comprobantes' })).toBeNull();
    expect(within(navigation).getByRole('link', { name: 'Historial de comprobantes' }).getAttribute('href'))
      .toBe('/admin/comprobantes');
    // En el celular, "Más" es el único botón que abre los ajustes.
    expect(screen.queryByRole('button', { name: 'Abrir menú' })).toBeNull();
    fireEvent.click(within(quick).getByRole('button', { name: 'Más opciones' }));
    const sheet = screen.getByRole('dialog', { name: 'Ajustes' });
    expect(within(sheet).getByRole('link', { name: 'Historial de comprobantes' })).toBeTruthy();
    expect(within(sheet).queryByRole('link', { name: 'Hoy' })).toBeNull();
    fireEvent.click(within(sheet).getByRole('button', { name: 'Cerrar' }));
    expect(screen.queryByRole('dialog', { name: 'Ajustes' })).toBeNull();
    fireEvent.click(screen.getByLabelText('Cuenta de Administración'));
    expect(screen.getByRole('link', { name: 'Mi perfil' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Ver el sitio' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Salir' })).toBeTruthy();
  });

  it('muestra el panel de Admin desde el menú de cuenta del sitio público', () => {
    renderApp('/mi-cuenta', 'ADMIN');
    fireEvent.click(screen.getByText('Mi cuenta', { selector: 'summary' }));
    expect(screen.getByRole('link', { name: 'Panel de administrador' })).toBeTruthy();
  });

  it('en el sitio público "Mis turnos" lleva a las reservas propias aunque sea personal', () => {
    renderApp('/mi-cuenta', 'ADMIN');
    const navigation = screen.getByRole('navigation', { name: 'Navegación principal' });
    expect(within(navigation).getByRole('link', { name: 'Mis turnos' }).getAttribute('href')).toBe('/mis-turnos');
    const quick = screen.getByRole('navigation', { name: 'Accesos rápidos' });
    expect(within(quick).getByRole('link', { name: 'Mis turnos' }).getAttribute('href')).toBe('/mis-turnos');
    expect(within(quick).getByRole('link', { name: 'Perfil' }).getAttribute('href')).toBe('/mi-perfil');
  });

  it('muestra los accesos profesionales en el panel', async () => {
    renderApp('/admin', 'COLLABORATOR');
    expect(await screen.findByText('Panel profesional')).toBeTruthy();
    const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
    expect(within(navigation).getByRole('link', { name: 'Mis turnos' }).getAttribute('href'))
      .toBe('/admin/turnos');
    expect(within(navigation).getByRole('link', { name: 'Mis horarios' })).toBeTruthy();
    expect(within(navigation).queryByRole('link', { name: 'Configuración de pagos' })).toBeNull();
    expect(within(navigation).queryByRole('link', { name: 'Usuarios y roles' })).toBeNull();
  });

  it.each(['ADMIN', 'COLLABORATOR'])('con sesión, %s que ya está en /ingresar va al panel', async (role) => {
    renderApp('/ingresar', role);
    expect(await screen.findByRole('navigation', { name: 'Navegación administrativa' })).toBeTruthy();
  });

  it('redirige la antigua pantalla de transferencias a Pendientes', async () => {
    renderApp('/admin/transferencias', 'ADMIN');
    expect(await screen.findByRole('heading', { level: 1, name: 'Pendientes' })).toBeTruthy();
  });

  it('mantiene Inicio visible fuera del menú compacto del cliente', () => {
    renderApp('/mi-cuenta', 'CUSTOMER');
    const navigation = screen.getByRole('navigation', { name: 'Navegación principal' });
    expect(within(screen.getByRole('banner')).getByRole('link', { name: 'Inicio' })).toBeTruthy();
    expect(within(navigation).queryByRole('link', { name: 'Inicio' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir menú' }));
    expect(navigation.classList.contains('is-open')).toBe(true);
    expect(within(navigation).getByRole('link', { name: 'Tratamientos' })).toBeTruthy();
  });

  it('conecta las secciones administrativas y permite volver al sitio público', async () => {
    renderApp('/admin', 'ADMIN');
    const navigation = await screen.findByRole('navigation', { name: 'Navegación administrativa' });
    fireEvent.click(within(navigation).getByRole('link', { name: 'Usuarios y roles' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Usuarios y roles' })).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByRole('main'));
    expect(
      within(navigation).getByRole('link', { name: 'Usuarios y roles' }).getAttribute('aria-current')
    ).toBe('page');
    expect(
      within(navigation).getByRole('link', { name: 'Hoy' }).getAttribute('aria-current')
    ).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al sitio público' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toMatch(/^Hola/);
    expect(screen.queryByRole('navigation', { name: 'Navegación administrativa' })).toBeNull();
  });

  it('oculta la gestión de usuarios para visitantes y permite volver al sitio público', async () => {
    renderApp('/admin');
    expect(await screen.findByRole('heading', { name: 'Ingreso del personal' })).toBeTruthy();
    expect(screen.queryByRole('navigation', { name: 'Navegación administrativa' })).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al sitio público' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent)
      .toBe('Belleza, salud y cuidado en un solo lugar');
    expect(screen.queryByRole('navigation', { name: 'Navegación administrativa' })).toBeNull();
  });

  it('el inicio público lleva a reservar y el pie solo muestra secciones con contenido', () => {
    renderApp();
    const footer = screen.getByRole('navigation', { name: 'Enlaces del pie de página' });
    ['Packs', 'Reservas', 'Preguntas frecuentes', 'Orientación inicial'].forEach((name) =>
      expect(within(footer).queryByRole('link', { name })).toBeNull());
    expect(screen.queryByRole('navigation', { name: 'Accesos rápidos' })).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: 'Reservar un turno' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Tratamientos');
  });

  it('recupera una ruta administrativa inexistente sin mostrar operaciones', async () => {
    renderApp('/admin/no-existe', 'ADMIN');
    expect(await screen.findByRole('heading', { name: 'Página no encontrada' })).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al inicio' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toMatch(/^Hola/);
  });
  it('redirige una ruta administrativa inexistente al acceso del personal sin sesión', async () => {
    renderApp('/admin/no-existe');
    expect(await screen.findByRole('heading', { name: 'Ingreso del personal' })).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al sitio público' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(
      'Belleza, salud y cuidado en un solo lugar'
    );
  });
  it('cierra el menú al navegar y lleva el foco al contenido de destino', () => {
    renderApp();
    const toggle = screen.getByRole('button', { name: 'Abrir menú' });
    fireEvent.click(toggle);
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    const navigation = screen.getByRole('navigation', { name: 'Navegación principal' });
    fireEvent.click(within(navigation).getByRole('link', { name: 'Tratamientos' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Tratamientos');
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(screen.getByRole('main'));
    expect(
      within(navigation).getByRole('link', { name: 'Tratamientos' }).getAttribute('aria-current')
    ).toBe('page');
    expect(document.title).toBe('Tratamientos | Leniza Acuña');
  });

  it('permite cerrar el menú con Escape y devuelve el foco al botón', () => {
    renderApp();
    const toggle = screen.getByRole('button', { name: 'Abrir menú' });
    fireEvent.click(toggle);
    fireEvent.keyDown(screen.getByRole('navigation', { name: 'Navegación principal' }), {
      key: 'Escape',
    });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(toggle);
  });

  it('permite volver al inicio desde una ruta inexistente', () => {
    renderApp('/ruta-inexistente');
    expect(screen.getByRole('heading', { name: 'Página no encontrada' })).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al inicio' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(
      'Belleza, salud y cuidado en un solo lugar'
    );
  });

  it.each([
    ['/packs/sin-datos', 'Detalle de pack', 'Volver a packs', 'Packs y cuponeras'],
  ])(
    'muestra el estado sin datos de %s y permite regresar al catálogo',
    async (path, title, back, catalog) => {
      renderApp(path);
      expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(title);
      if (path.startsWith('/packs')) {
        expect(screen.getByRole('heading', { name: 'Información no disponible' })).toBeTruthy();
      } else {
        expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos consultar los horarios.');
      }
      expect(screen.queryByRole('button', { name: /reservar|comprar/i })).toBeNull();
      fireEvent.click(screen.getByRole('link', { name: back }));
      expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(catalog);
    }
  );

  it.each([
    ['/preguntas-frecuentes', 'Preguntas frecuentes'],
    ['/orientacion', 'Orientación inicial'],
  ])('mantiene accesible %s aunque todavía no esté en el menú', (path, title) => {
    renderApp(path);
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(title);
  });
});
