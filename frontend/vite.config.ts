import react from '@vitejs/plugin-react';
import { configDefaults, defineConfig } from 'vitest/config';

// Local loop: the backend runs with `./gradlew bootTestRun` on port 8080.
export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    // The test files that playwright-bdd generates from features/ are Playwright tests.
    exclude: [...configDefaults.exclude, '.features-gen/**'],
  },
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
