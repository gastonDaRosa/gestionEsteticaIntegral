import { expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import ServiceGallery from './ServiceGallery.jsx';
import ServiceThumb from './ServiceThumb.jsx';

const images = [{ id: 'a', url: '/api/v1/catalog/public/services/s1/images/a' },
  { id: 'b', url: '/api/v1/catalog/public/services/s1/images/b' }];

it('muestra las fotos del tratamiento con texto alternativo', () => {
  render(<ServiceGallery service={{ name: 'Facial', images }} />);
  expect(screen.getByRole('list', { name: 'Fotos de Facial' })).toBeTruthy();
  expect(screen.getByRole('img', { name: 'Foto 1 de 2 de Facial' }).getAttribute('src'))
    .toMatch(/\/api\/v1\/catalog\/public\/services\/s1\/images\/a$/);
});

it('sin fotos no muestra nada y la miniatura usa la inicial', () => {
  const { container } = render(<ServiceGallery service={{ name: 'Facial', images: [] }} />);
  expect(container.firstChild).toBeNull();
  render(<ServiceThumb service={{ id: 's1', name: 'Facial' }} />);
  expect(screen.getByText('F')).toBeTruthy();
});

it('la miniatura usa la portada cuando hay fotos', () => {
  const { container } = render(<ServiceThumb service={{ id: 's1', name: 'Facial', images }} />);
  expect(container.querySelector('img').getAttribute('src')).toMatch(/images\/a$/);
});
