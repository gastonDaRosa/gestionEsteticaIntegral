import { act, renderHook, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import useApi from './useApi.js';

it('carga los datos y permite reintentar después de un error', async () => {
  const request = vi.fn().mockRejectedValueOnce(new Error('caído')).mockResolvedValueOnce(['ok']);
  const { result } = renderHook(() => useApi(request));
  await waitFor(() => expect(result.current.error?.message).toBe('caído'));
  expect(result.current.data).toBeNull();
  act(() => result.current.reload());
  await waitFor(() => expect(result.current.data).toEqual(['ok']));
  expect(result.current.error).toBeNull();
  expect(result.current.loading).toBe(false);
});

it('cancela el pedido anterior al desmontar y no consulta si está deshabilitado', async () => {
  let signal;
  const request = vi.fn((received) => { signal = received; return new Promise(() => {}); });
  const { unmount } = renderHook(() => useApi(request));
  unmount();
  expect(signal.aborted).toBe(true);

  const disabled = vi.fn();
  const { result } = renderHook(() => useApi(disabled, { enabled: false }));
  expect(disabled).not.toHaveBeenCalled();
  expect(result.current.loading).toBe(false);
});
