import { beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ServicePhotosDialog from './ServicePhotosDialog.jsx';
import { deleteServiceImage, reorderServiceImages, uploadServiceImage } from '../../../api/servicesApi.js';

vi.mock('../../../api/servicesApi.js', () => ({
  deleteServiceImage: vi.fn(), reorderServiceImages: vi.fn(), uploadServiceImage: vi.fn(),
}));

const photo = (id, position) => ({ id, position, url: `/api/v1/catalog/public/services/s1/images/${id}` });
const service = { id: 's1', name: 'Limpieza facial', images: [photo('a', 0), photo('b', 1)] };

beforeEach(() => vi.resetAllMocks());

it('sube fotos al instante y avisa al listado', async () => {
  uploadServiceImage.mockResolvedValue(photo('c', 2));
  const onChanged = vi.fn();
  render(<ServicePhotosDialog service={service} onChanged={onChanged} onClose={vi.fn()} />);
  const file = new File(['x'], 'foto.jpg', { type: 'image/jpeg' });
  fireEvent.change(screen.getByTestId('service-photo-input'), { target: { files: [file] } });

  expect(await screen.findByText('Foto agregada.')).toBeTruthy();
  expect(uploadServiceImage).toHaveBeenCalledWith('s1', file);
  expect(onChanged).toHaveBeenLastCalledWith('s1', [photo('a', 0), photo('b', 1), photo('c', 2)]);
  expect(screen.getAllByRole('img')).toHaveLength(3);
});

it('marca la primera como portada y la cambia al mover otra antes', async () => {
  reorderServiceImages.mockResolvedValue([photo('b', 0), photo('a', 1)]);
  render(<ServicePhotosDialog service={service} onChanged={vi.fn()} onClose={vi.fn()} />);
  expect(screen.getByText('Portada')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Mover la foto 1 antes' })).toBeDisabled();

  fireEvent.click(screen.getByRole('button', { name: 'Mover la foto 2 antes' }));
  expect(await screen.findByText('Es la nueva portada.')).toBeTruthy();
  expect(reorderServiceImages).toHaveBeenCalledWith('s1', ['b', 'a']);
});

it('quita una foto y no deja agregar más de cinco', async () => {
  deleteServiceImage.mockResolvedValue(null);
  const full = { ...service, images: ['a', 'b', 'c', 'd', 'e'].map(photo) };
  render(<ServicePhotosDialog service={full} onChanged={vi.fn()} onClose={vi.fn()} />);
  expect(screen.queryByRole('button', { name: /Agregar/ })).toBeNull();

  fireEvent.click(screen.getByRole('button', { name: 'Quitar la foto 5' }));
  await waitFor(() => expect(screen.getAllByRole('img')).toHaveLength(4));
  expect(deleteServiceImage).toHaveBeenCalledWith('s1', 'e');
  expect(screen.getByRole('button', { name: 'Agregar' })).toBeTruthy();
});

it('muestra el error del servidor sin perder las fotos', async () => {
  uploadServiceImage.mockRejectedValue(new Error('La foto debe ser JPG, PNG o WebP'));
  render(<ServicePhotosDialog service={service} onChanged={vi.fn()} onClose={vi.fn()} />);
  fireEvent.change(screen.getByTestId('service-photo-input'),
    { target: { files: [new File(['x'], 'doc.png', { type: 'image/png' })] } });
  expect(await screen.findByRole('alert')).toHaveTextContent('JPG, PNG o WebP');
  expect(screen.getAllByRole('img')).toHaveLength(2);
});
