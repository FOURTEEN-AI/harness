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

// WCAG 1.4.11 (non-text contrast, 3:1) is not part of axe-core. This measures what the page
// really paints: the border of the form fields and the icon of the delete button (its colour with
// the opacity of the button) against the background of the page.
async function nonTextContrasts(page: Page) {
  return page.evaluate(() => {
    const parse = (color: string) => (color.match(/[\d.]+/g) ?? []).slice(0, 3).map(Number);
    const luminance = ([r = 0, g = 0, b = 0]: number[]) => {
      const [lr = 0, lg = 0, lb = 0] = [r, g, b].map((c) => {
        const v = c / 255;
        return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * lr + 0.7152 * lg + 0.0722 * lb;
    };
    const ratio = (a: number[], b: number[]) => {
      const [hi = 0, lo = 0] = [luminance(a), luminance(b)].sort((x, y) => y - x);
      return (hi + 0.05) / (lo + 0.05);
    };
    const page = parse(getComputedStyle(document.body).backgroundColor);
    const results: Record<string, number> = {};
    for (const [name, selector] of [
      ['textarea border', 'textarea'],
      ['reminder field border', 'input[type=datetime-local]'],
    ] as const) {
      const element = document.querySelector(selector);
      if (element) results[name] = ratio(parse(getComputedStyle(element).borderTopColor), page);
    }
    const icon = document.querySelector('.icon-button');
    if (icon) {
      const style = getComputedStyle(icon);
      const opacity = Number(style.opacity);
      const blended = parse(style.color).map(
        (c, i) => c * opacity + (page[i] ?? 0) * (1 - opacity),
      );
      results['delete icon'] = ratio(blended, page);
    }
    return results;
  });
}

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

    test('form with a text, enabled button and a too long text', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await page.getByPlaceholder('Neue Notiz').fill('Brot kaufen');
      await expect(page.getByRole('button', { name: 'Speichern' })).toBeEnabled();
      await expectNoViolations(page);
      await page.getByPlaceholder('Neue Notiz').fill('x'.repeat(281));
      await expect(page.getByText('Die Notiz ist zu lang.')).toBeVisible();
      await expectNoViolations(page);
    });

    test('reminder field filled in', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await page.getByLabel('Zeitpunkt der Erinnerung').fill('2030-01-01T09:00');
      await expect(page.getByRole('button', { name: 'Erinnern' })).toBeEnabled();
      await expectNoViolations(page);
    });

    test('hover on the delete button', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await page.getByRole('button', { name: 'Löschen' }).hover();
      await expectNoViolations(page);
    });

    // Every stop of the keyboard focus (the focus ring is part of what axe sees).
    test('every focus stop', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();
      await page.getByPlaceholder('Neue Notiz').fill('Brot kaufen');
      for (let stop = 0; stop < 6; stop++) {
        await page.keyboard.press('Tab');
        await expectNoViolations(page);
      }
    });

    test('contrast of borders and icons (3:1)', async ({ page }) => {
      await serve(page, withNotes);
      await page.goto('/');
      await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();
      const contrasts = await nonTextContrasts(page);
      expect(Object.keys(contrasts)).toEqual([
        'textarea border',
        'reminder field border',
        'delete icon',
      ]);
      for (const [name, ratio] of Object.entries(contrasts)) {
        expect(ratio, name).toBeGreaterThanOrEqual(3);
      }
    });
  });
}
