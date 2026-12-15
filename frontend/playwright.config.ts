import { defineConfig } from '@playwright/test';

// Browser tests (pnpm run e2e). The page is the real frontend on the Vite dev server; the API is
// answered inside the test (page.route), so no backend is needed. The browser is installed by
// .devcontainer/install-chromium.sh locally and by `playwright install` in CI.
export default defineConfig({
  testDir: 'e2e',
  testMatch: '*.e2e.ts',
  use: { baseURL: 'http://localhost:5173' },
  webServer: {
    command: 'pnpm exec vite --port 5173 --strictPort',
    url: 'http://localhost:5173',
    reuseExistingServer: !process.env['CI'],
  },
});
