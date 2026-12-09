import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { PRIVACY_POLICY_VERSION } from '../../../api/authApi.js';
import PrivacyPage from './PrivacyPage.jsx';

it('muestra la versión que acepta el registro y cómo ejercer los derechos', () => {
  render(<MemoryRouter><PrivacyPage /></MemoryRouter>);

  expect(screen.getByRole('heading', { level: 1, name: 'Política de privacidad' })).toBeInTheDocument();
  expect(screen.getByText(new RegExp(`Versión ${PRIVACY_POLICY_VERSION}`))).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: '8. Tus derechos' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /URCDP/ })).toHaveAttribute('target', '_blank');
});
