import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Host exacto del túnel temporal usado para probar retornos y webhooks.
    allowedHosts: process.env.MP_TUNNEL_HOST ? [process.env.MP_TUNNEL_HOST] : [],
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    // Comparte la configuración y limpieza entre todas las pruebas.
    setupFiles: ['./src/test/setup.js'],
    globals: true,
    environment: 'jsdom',
  },
});
