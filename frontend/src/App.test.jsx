import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from './App.jsx';

vi.mock('@react-oauth/google', () => ({
  GoogleOAuthProvider: ({ children }) => children,
  GoogleLogin: () => <button type="button">Continuar con Google</button>,
  useGoogleOneTapLogin: () => {},
}));

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function renderApp(path = '/') {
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
    ['/admin', 'Administración'],
    ['/admin/servicios', 'Administrar servicios'],
    ['/admin/agenda', 'Configurar disponibilidad'],
    ['/admin/usuarios', 'Usuarios y roles'],
  ])('permite entrar directamente a %s sin backend', (path, title) => {
    renderApp(path);
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(title);
    expect(document.title).toBe(`${title} | Leniza Acuña`);
  });

  it('conecta las secciones administrativas y permite volver al sitio público', () => {
    renderApp('/admin');
    const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
    fireEvent.click(within(navigation).getByRole('link', { name: 'Disponibilidad' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Configurar disponibilidad');
    expect(document.activeElement).toBe(screen.getByRole('main'));
    expect(
      within(navigation).getByRole('link', { name: 'Disponibilidad' }).getAttribute('aria-current')
    ).toBe('page');
    expect(
      within(navigation).getByRole('link', { name: 'Resumen' }).getAttribute('aria-current')
    ).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al sitio público' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(
      'Belleza, salud y cuidado en un solo lugar'
    );
    expect(screen.queryByRole('navigation', { name: 'Navegación administrativa' })).toBeNull();
  });

  it('permite llegar a reservas desde el pie', () => {
    renderApp();
    fireEvent.click(screen.getByRole('link', { name: 'Reservas' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Solicitar una reserva');
    expect(screen.queryByRole('button', { name: /confirmar/i })).toBeNull();
  });

  it('recupera una ruta administrativa inexistente sin mostrar operaciones', () => {
    renderApp('/admin/no-existe');
    expect(screen.getByRole('heading', { name: 'Página no encontrada' })).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Volver al inicio' }));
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
    ['/tratamientos/sin-datos', 'Detalle de tratamiento', 'Volver a tratamientos', 'Tratamientos'],
    ['/packs/sin-datos', 'Detalle de pack', 'Volver a packs', 'Packs y cuponeras'],
  ])(
    'muestra el estado sin datos de %s y permite regresar al catálogo',
    (path, title, back, catalog) => {
      renderApp(path);
      expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(title);
      expect(screen.getByRole('heading', { name: 'Información no disponible' })).toBeTruthy();
      expect(screen.queryByRole('button', { name: /reservar|comprar/i })).toBeNull();
      fireEvent.click(screen.getByRole('link', { name: back }));
      expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(catalog);
    }
  );

  it('permite acceder a preguntas frecuentes y orientación desde el pie y continuar al catálogo', () => {
    renderApp();
    const footer = screen.getByRole('navigation', { name: 'Enlaces del pie de página' });
    fireEvent.click(within(footer).getByRole('link', { name: 'Preguntas frecuentes' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Preguntas frecuentes');
    fireEvent.click(within(footer).getByRole('link', { name: 'Orientación inicial' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Orientación inicial');
    fireEvent.click(screen.getByRole('link', { name: 'Ver tratamientos' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Tratamientos');
  });
});
