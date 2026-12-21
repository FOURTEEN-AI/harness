import { defineConfig, devices } from '@playwright/test';
import { cucumberReporter, defineBddConfig } from 'playwright-bdd';

// Browser tests (pnpm run e2e), two kinds in e2e/:
//  - notes.e2e.ts is end-to-end: the real frontend (Vite, which proxies /api) in the browser, the
//    real Spring application and a real PostgreSQL in Docker (`./gradlew bootTestRun`, login
//    dev / dev). Nothing is stubbed.
//  - accessibility.e2e.ts checks the rendering of states (error, overdue, ...) that are hard to
//    provoke in a real backend, so it answers the API inside the test (page.route).
// Chromium is installed by .devcontainer/install-chromium.sh locally and all three by `playwright
// install` in CI; Docker must run for the database. Firefox and WebKit do not start on the
// devcontainer's Ubuntu: .devcontainer/webkit.sh runs them in Playwright's image.
const all = [
  ['chromium', 'Desktop Chrome'],
  ['firefox', 'Desktop Firefox'],
  ['webkit', 'Desktop Safari'],
] as const;
// CROSS_BROWSER=1 runs all three, CROSS_BROWSER=webkit (or firefox) only that one.
const cross = process.env['CROSS_BROWSER'];
const browsers =
  process.env['CI'] || cross === '1'
    ? all
    : cross
      ? all.filter(([name]) => name === cross)
      : all.slice(0, 1);

// The scenarios of features/ (Gherkin, German) run as Playwright tests: playwright-bdd generates the
// test files from the feature files and the steps (pnpm run e2e does it first). They use the real
// application like notes.e2e.ts, so they run after it, one project at a time.
const bddTestDir = defineBddConfig({
  features: 'features/*.feature',
  steps: 'features/steps/*.ts',
  outputDir: '.features-gen',
});

export default defineConfig({
  testDir: 'e2e',
  // The Cucumber JSON of the scenarios; cucumber/cucumber-to-jgiven.ts turns it into the JGiven report.
  reporter: [['list'], cucumberReporter('json', { outputFile: 'cucumber-report/report.json' })],
  // The axe tests answer the API inside the test and are independent: they run in parallel. The end-to-end
  // tests share one database and one list of notes: they run one after the other, and so do their
  // projects (each depends on the one before, so only one end-to-end run is active at a time).
  // One browser server on the devcontainer (.devcontainer/webkit.sh) next to the Gradle start timed
  // out with three workers, so it gets one.
  workers: process.env['PW_TEST_CONNECT_WS_ENDPOINT'] ? 1 : 3,
  use: {
    baseURL: 'http://localhost:5173',
    httpCredentials: { username: 'dev', password: 'dev', send: 'always' },
  },
  // The same tests in the three engines: Blink, Gecko and WebKit. Locally only Chromium runs, which
  // is the one the devcontainer has; CROSS_BROWSER=1 adds the others (.devcontainer/webkit.sh
  // starts them in a container and runs the tests). CI always runs all three.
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
      dependencies: index === 0 ? [] : [`cucumber-${browsers[index - 1]?.[0]}`],
      use: devices[device],
    },
    {
      name: `cucumber-${name}`,
      testDir: bddTestDir,
      dependencies: [`e2e-${name}`],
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
