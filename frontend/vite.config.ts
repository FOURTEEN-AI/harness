import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// Local loop: the backend runs with `./gradlew bootTestRun` on port 8080.
export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
  },
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
