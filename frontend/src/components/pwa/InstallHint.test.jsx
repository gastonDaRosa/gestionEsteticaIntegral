import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it } from 'vitest';
import { act } from 'react';
import { vi } from 'vitest';
import InstallHint from './InstallHint.jsx';
import { shouldShowIosInstallHint } from './installHintUtils.js';

const iphone = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Version/18.0 Mobile Safari/604.1';
const notStandalone = () => ({ matches: false });

afterEach(() => localStorage.clear());

it('solo aplica en iOS fuera de la app instalada', () => {
  expect(shouldShowIosInstallHint({ userAgent: iphone }, notStandalone)).toBe(true);
  expect(shouldShowIosInstallHint({ userAgent: iphone, standalone: true }, notStandalone)).toBe(false);
  expect(shouldShowIosInstallHint({ userAgent: 'Mozilla/5.0 (Linux; Android 14) Chrome/130' }, notStandalone)).toBe(false);
  expect(shouldShowIosInstallHint({ userAgent: 'Mozilla/5.0 (Macintosh)', platform: 'MacIntel', maxTouchPoints: 5 },
    notStandalone)).toBe(true);
});

it('no se muestra fuera de iOS', () => {
  render(<InstallHint />);
  expect(screen.queryByRole('complementary', { name: 'Instalar la app' })).toBeNull();
});

it('en iPhone explica cómo instalar y recuerda que se cerró', () => {
  const original = Object.getOwnPropertyDescriptor(window.navigator, 'userAgent');
  Object.defineProperty(window.navigator, 'userAgent', { value: iphone, configurable: true });
  try {
    const view = render(<InstallHint />);
    expect(screen.getByRole('complementary', { name: 'Instalar la app' }))
      .toHaveTextContent('Agregar a pantalla de inicio');
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar aviso de instalación' }));
    expect(screen.queryByRole('complementary')).toBeNull();
    view.unmount();
    render(<InstallHint />);
    expect(screen.queryByRole('complementary')).toBeNull();
  } finally {
    if (original) Object.defineProperty(window.navigator, 'userAgent', original);
    else delete window.navigator.userAgent;
  }
});

it('en Chrome muestra el botón Instalar app cuando el navegador lo permite', async () => {
  render(<InstallHint />);
  expect(screen.queryByRole('button', { name: 'Instalar app' })).toBeNull();
  const event = new Event('beforeinstallprompt', { cancelable: true });
  event.prompt = vi.fn();
  event.userChoice = Promise.resolve({ outcome: 'accepted' });
  act(() => { window.dispatchEvent(event); });
  expect(event.defaultPrevented).toBe(true);
  await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Instalar app' })); });
  expect(event.prompt).toHaveBeenCalled();
  expect(screen.queryByRole('complementary')).toBeNull();
});
