import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// /api is proxied to the Spring Boot backend in dev. Set VITE_MOCK=1 to use
// the in-browser mock layer (src/mocks) instead — see README section in BUILD_LOG.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
    },
  },
  test: {
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
});
