import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const note = { id: 1, text: 'Milch kaufen', createdAt: '2026-12-15T10:00:00Z' };
const overdue = { id: 7, noteId: 1, dueAt: '2020-01-01T09:00:00Z' };

// Answers the API of the page; a missing entry means the call fails.
async function serve(page: Page, answers: Record<string, { status?: number; body?: unknown }>) {
  await page.route('**/api/**', (route) => {
    const request = route.request();
    const answer = answers[new URL(request.url()).pathname];
    return route.fulfill({
      status: answer ? (answer.status ?? 200) : 500,
      contentType: 'application/json',
      body: JSON.stringify(answer?.body ?? {}),
    });
  });
}

const withNotes = {
  '/api/notes': { body: [note] },
  '/api/notes/count': { body: { count: 1 } },
  '/api/reminders': { body: [overdue] },
};

for (const colorScheme of ['light', 'dark'] as const) {
  test.describe(`Accessibility (axe-core, ${colorScheme})`, () => {
    test.use({ colorScheme });

    // All rules of axe, colour contrast included: it needs the real layout of a browser.
    async function expectNoViolations(page: Page) {
      const { violations } = await new AxeBuilder({ page }).analyze();
      expect(violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target).join(', ')}`)).toEqual(
        [],
      );
    }

    test('notes with an overdue reminder', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();
      await expectNoViolations(page);
    });

    test('empty list', async ({ page }) => {
      await serve(page, {
        '/api/notes': { body: [] },
        '/api/notes/count': { body: { count: 0 } },
        '/api/reminders': { body: [] },
      });
      await page.goto('/');
      await expect(page.getByText('Notizen insgesamt: 0')).toBeVisible();
      await expectNoViolations(page);
    });

    test('error message', async ({ page }) => {
      await serve(page, { '/api/reminders': { body: [] } });
      await page.goto('/');
      await expect(page.getByText('Notizen konnten nicht geladen werden.')).toBeVisible();
      await expectNoViolations(page);
    });
  });
}
