import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import InfoTip from './InfoTip.jsx';

it('describe el botón con el texto de ayuda sin ocupar lugar en el diseño', () => {
  render(<InfoTip label="Qué significa">Texto de ayuda</InfoTip>);
  const button = screen.getByRole('button', { name: 'Qué significa' });
  expect(button.getAttribute('type')).toBe('button');
  const tooltip = screen.getByRole('tooltip', { hidden: true });
  expect(tooltip.textContent).toBe('Texto de ayuda');
  expect(button.getAttribute('aria-describedby')).toBe(tooltip.id);
});
