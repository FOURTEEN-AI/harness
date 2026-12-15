import { defineConfig, devices } from '@playwright/test';

// Browser tests (pnpm run e2e), two kinds in e2e/:
//  - notes.e2e.ts is end-to-end: the real frontend (Vite, which proxies /api) in the browser, the
//    real Spring application and a real PostgreSQL in Docker (`./gradlew bootTestRun`, login
//    dev / dev). Nothing is stubbed.
//  - accessibility.e2e.ts checks the rendering of states (error, overdue, ...) that are hard to
//    provoke in a real backend, so it answers the API inside the test (page.route).
// The browser is installed by .devcontainer/install-chromium.sh locally and by `playwright install`
// in CI; Docker must run for the database.
const all = [
  ['chromium', 'Desktop Chrome'],
  ['firefox', 'Desktop Firefox'],
  ['webkit', 'Desktop Safari'],
] as const;
const browsers = process.env['CI'] || process.env['CROSS_BROWSER'] ? all : all.slice(0, 1);

export default defineConfig({
  testDir: 'e2e',
  // The axe tests answer the API inside the test and are independent: they run in parallel. The end-to-end
  // tests share one database and one list of notes: they run one after the other, and so do their
  // projects (each depends on the one before, so only one end-to-end run is active at a time).
  workers: 3,
  use: {
    baseURL: 'http://localhost:5173',
    httpCredentials: { username: 'dev', password: 'dev', send: 'always' },
  },
  // The same tests in the three engines: Blink, Gecko and WebKit. Locally only Chromium runs, which
  // is the one the devcontainer has; CROSS_BROWSER=1 adds the others once they are installed
  // (`pnpm exec playwright install --with-deps firefox webkit`). CI always runs all three.
  projects: browsers.flatMap(([name, device], index) => [
    {
      name: `axe-${name}`,
      testMatch: 'accessibility.e2e.ts',
      fullyParallel: true,
      use: devices[device],
    },
    {
      name: `e2e-${name}`,
      testMatch: 'notes.e2e.ts',
      dependencies: index === 0 ? [] : [`e2e-${browsers[index - 1]?.[0]}`],
      use: devices[device],
    },
  ]),
  webServer: [
    {
      command: './gradlew bootTestRun',
      cwd: '..',
      url: 'http://localhost:8080/actuator/health',
      timeout: 300_000,
      reuseExistingServer: !process.env['CI'],
    },
    {
      command: 'pnpm exec vite --port 5173 --strictPort',
      url: 'http://localhost:5173',
      reuseExistingServer: !process.env['CI'],
    },
  ],
});
