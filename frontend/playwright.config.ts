import { defineConfig, devices } from '@playwright/test';

// Browser tests (pnpm run e2e). The page is the real frontend on the Vite dev server; the API is
// answered inside the test (page.route), so no backend is needed. The browser is installed by
// .devcontainer/install-chromium.sh locally and by `playwright install` in CI.
export default defineConfig({
  testDir: 'e2e',
  testMatch: '*.e2e.ts',
  use: { baseURL: 'http://localhost:5173' },
  // The same tests in the three engines: Blink, Gecko and WebKit. Locally only Chromium runs, which
  // is the one the devcontainer has; CROSS_BROWSER=1 adds the others once they are installed
  // (`pnpm exec playwright install --with-deps firefox webkit`). CI always runs all three.
  projects: [
    { name: 'chromium', use: devices['Desktop Chrome'] },
    ...(process.env['CI'] || process.env['CROSS_BROWSER']
      ? [
          { name: 'firefox', use: devices['Desktop Firefox'] },
          { name: 'webkit', use: devices['Desktop Safari'] },
        ]
      : []),
  ],
  webServer: {
    command: 'pnpm exec vite --port 5173 --strictPort',
    url: 'http://localhost:5173',
    reuseExistingServer: !process.env['CI'],
  },
});
