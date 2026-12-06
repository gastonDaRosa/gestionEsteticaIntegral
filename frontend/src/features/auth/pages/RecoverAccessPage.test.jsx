import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { requestPasswordRecovery } from '../../../api/authApi.js';
import { ApiError } from '../../../api/httpClient.js';
import RecoverAccessPage from './RecoverAccessPage.jsx';

vi.mock('../../../api/authApi.js', () => ({ requestPasswordRecovery: vi.fn() }));

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/recuperar-acceso']}>
      <RecoverAccessPage />
    </MemoryRouter>
  );
}

function send(email) {
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: email } });
  fireEvent.click(screen.getByRole('button', { name: 'Enviarme el enlace' }));
}

it('pide el enlace y muestra el mismo aviso exista o no la cuenta', async () => {
  requestPasswordRecovery.mockResolvedValue(undefined);
  renderPage();
  send('  clienta@example.test ');

  expect(await screen.findByText(/Si hay una cuenta con ese email/)).toBeTruthy();
  expect(requestPasswordRecovery).toHaveBeenCalledWith('clienta@example.test');
  expect(screen.queryByRole('form', { name: 'Recuperar el acceso' })).toBeNull();
  expect(screen.getByRole('link', { name: 'Volver a ingresar' }).getAttribute('href')).toBe('/ingresar');
});

it('no llama a la API si el email está incompleto', () => {
  renderPage();
  send('clienta@');

  expect(screen.getByText('Ingresá el email con el que creaste tu cuenta.')).toBeTruthy();
  expect(screen.getByLabelText('Email').getAttribute('aria-invalid')).toBe('true');
  expect(requestPasswordRecovery).not.toHaveBeenCalled();
});

it('si falla la conexión deja el email escrito y muestra el error', async () => {
  requestPasswordRecovery.mockRejectedValue(
    new ApiError('No pudimos conectarnos. Revisá tu conexión a internet e intentá de nuevo.', 0, 'NETWORK_ERROR')
  );
  renderPage();
  send('clienta@example.test');

  expect((await screen.findByRole('alert')).textContent).toMatch('No pudimos conectarnos');
  expect(screen.getByLabelText('Email').value).toBe('clienta@example.test');
});
