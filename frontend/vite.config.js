import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [
    react(),
    // PWA instalable: solo se guarda en caché la "cáscara" de la app (HTML, JS, CSS, íconos).
    // Las llamadas a /api nunca se guardan: tienen datos personales (Ley 18.331) y
    // la disponibilidad de turnos tiene que estar siempre al día.
    VitePWA({
      registerType: 'prompt',
      injectRegister: false,
      includeAssets: ['icons/favicon-64.png', 'icons/apple-touch-icon.png'],
      manifest: {
        id: '/',
        name: 'Estética & Salud · Leniza Acuña',
        short_name: 'Estética & Salud',
        description: 'Reservas y gestión de turnos de Estética & Salud.',
        lang: 'es-UY',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        theme_color: '#39265f',
        background_color: '#ffffff',
        icons: [
          { src: '/icons/pwa-192.png', sizes: '192x192', type: 'image/png' },
          { src: '/icons/pwa-512.png', sizes: '512x512', type: 'image/png' },
          { src: '/icons/maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
        shortcuts: [
          { name: 'Pendientes', url: '/admin/pendientes', icons: [{ src: '/icons/pwa-192.png', sizes: '192x192' }] },
          { name: 'Agenda', url: '/admin/turnos', icons: [{ src: '/icons/pwa-192.png', sizes: '192x192' }] },
          { name: 'Reservar un turno', url: '/reservar', icons: [{ src: '/icons/pwa-192.png', sizes: '192x192' }] },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,png,svg,woff2}'],
        // El panel (archivos Admin*) no se guarda para uso sin conexión: así las clientas no lo
        // descargan en segundo plano, y el personal lo usa siempre con conexión.
        globIgnores: ['**/Admin*'],
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [/^\/api\//],
        cleanupOutdatedCaches: true,
        runtimeCaching: [
          { urlPattern: ({ url }) => url.pathname.startsWith('/api/'), handler: 'NetworkOnly' },
        ],
      },
      devOptions: { enabled: false },
    }),
  ],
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
