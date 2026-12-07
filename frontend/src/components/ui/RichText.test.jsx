import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import RichText from './RichText.jsx';

it('muestra negrita, cursiva y listas como elementos, sin interpretar HTML', () => {
  const { container } = render(<RichText text={'Incluye **todo**:\n- *Limpieza*\n- <img src=x onerror=alert(1)>\n\n2. Paso'} />);
  expect(container.querySelector('strong').textContent).toBe('todo');
  expect(container.querySelector('em').textContent).toBe('Limpieza');
  expect(screen.getAllByRole('listitem')).toHaveLength(3);
  expect(container.querySelector('img')).toBeNull();
  expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeTruthy();
  expect(container.querySelector('ol').getAttribute('start')).toBe('2');
});

it('no dibuja nada si el texto está vacío', () => {
  const { container } = render(<RichText text="  " />);
  expect(container.innerHTML).toBe('');
});
