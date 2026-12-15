import { expect, test, type APIRequestContext, type Page } from '@playwright/test';

// End-to-end: the real frontend in a real browser against the real Spring application and a real
// PostgreSQL (see playwright.config.ts). Nothing is stubbed. The database is shared and the read
// models (note count, planned reminders) are filled from the outbox a moment after a write, which
// is why the tests wait with expect instead of assuming an answer.

const list = (page: Page) => page.locator('[data-ui=Notizliste] > li');

// Every test starts with no notes (and so, once the outbox has caught up, no reminders).
test.beforeEach(async ({ request }) => {
  await request.get('/api/notes'); // Spring hands out the CSRF cookie with the first answer
  const token = (await request.storageState()).cookies.find((c) => c.name === 'XSRF-TOKEN')?.value;
  const notes = (await (await request.get('/api/notes')).json()) as { id: number }[];
  for (const { id } of notes) {
    const response = await request.delete(`/api/notes/${id}`, {
      headers: { 'X-XSRF-TOKEN': decodeURIComponent(token ?? '') },
    });
    expect(response.ok()).toBe(true);
  }
  await expectEmpty(request);
});

async function expectEmpty(request: APIRequestContext) {
  await expect
    .poll(async () => {
      const [reminders, count] = await Promise.all([
        request.get('/api/reminders').then((r) => r.json() as Promise<unknown[]>),
        request.get('/api/notes/count').then((r) => r.json() as Promise<{ count: number }>),
      ]);
      return [reminders.length, count.count];
    })
    .toEqual([0, 0]);
}

// The page is ready when the notes are loaded: the first answer also hands out the CSRF cookie that
// a write needs.
async function open(page: Page) {
  await page.goto('/');
  await expect(page.getByText(/^Notizen insgesamt: \d+$/)).toBeVisible();
}

async function write(page: Page, text: string) {
  await page.getByPlaceholder('Neue Notiz').fill(text);
  await page.getByRole('button', { name: 'Speichern' }).click();
}

test('an empty list, and the form cannot save nothing', async ({ page }) => {
  await open(page);
  await expect(page.getByRole('heading', { name: 'Notizen' })).toBeVisible();
  await expect(page.getByText('Notizen insgesamt: 0')).toBeVisible();
  await expect(list(page)).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Speichern' })).toBeDisabled();
});

test('write a note: it is listed on top, survives a reload, the count follows', async ({
  page,
}) => {
  await open(page);
  await write(page, 'Milch kaufen');
  await expect(page.getByPlaceholder('Neue Notiz')).toHaveValue('');
  await write(page, 'Brot kaufen');
  await expect(list(page)).toHaveCount(2);
  await expect(list(page).first()).toContainText('Brot kaufen');
  await expect(page.getByText('Notizen insgesamt: 2')).toBeVisible();

  // The notes are stored, not only held by the page.
  await page.reload();
  await expect(list(page)).toHaveCount(2);
  await expect(list(page).first()).toContainText('Brot kaufen');
  await expect(list(page).last()).toContainText('Milch kaufen');
  await expect(page.getByText('Notizen insgesamt: 2')).toBeVisible();
});

test('a text that is too long cannot be saved', async ({ page }) => {
  await open(page);
  await page.getByPlaceholder('Neue Notiz').fill('x'.repeat(281));
  await expect(page.getByText('Die Notiz ist zu lang.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Speichern' })).toBeDisabled();
  await page.reload();
  await expect(list(page)).toHaveCount(0);
});

test('a write without the CSRF token is refused by the server', async ({ page, context }) => {
  await open(page);
  await expect(page.getByText('Notizen insgesamt: 0')).toBeVisible();
  expect((await context.cookies()).map((c) => c.name)).toContain('XSRF-TOKEN');
  await context.clearCookies({ name: 'XSRF-TOKEN' });

  await write(page, 'Brot kaufen');
  await expect(page.getByText('Notiz konnte nicht gespeichert werden.')).toBeVisible();
  await expect(page.getByPlaceholder('Neue Notiz')).toHaveValue('Brot kaufen');
  await expect(list(page)).toHaveCount(0);
});

test('delete a note: it is gone for good, the count follows', async ({ page }) => {
  await open(page);
  await write(page, 'Milch kaufen');
  await expect(list(page)).toHaveCount(1);
  await page.getByRole('button', { name: 'Löschen' }).click();
  await expect(list(page)).toHaveCount(0);
  await expect(page.getByText('Notizen insgesamt: 0')).toBeVisible();
  await page.reload();
  await expect(list(page)).toHaveCount(0);
});

test('plan a reminder: it is listed at the note and after a reload', async ({ page }) => {
  await open(page);
  await write(page, 'Milch kaufen');
  await expect(list(page)).toHaveCount(1);
  const remind = page.getByRole('button', { name: 'Erinnern' });
  await expect(remind).toBeDisabled();
  await page.getByLabel('Zeitpunkt der Erinnerung').fill('2999-01-01T09:00');
  await remind.click();
  await expect(
    list(page)
      .first()
      .getByText(/^Erinnerung:/),
  ).toBeVisible();
  await expect(page.getByLabel('Zeitpunkt der Erinnerung')).toHaveValue('');
  await page.reload();
  await expect(
    list(page)
      .first()
      .getByText(/^Erinnerung:/),
  ).toBeVisible();
  // A reminder in the future is not overdue.
  await expect(page.getByRole('heading', { name: 'Abgelaufene Erinnerungen' })).toHaveCount(0);
});

test('a reminder in the past is refused by the domain', async ({ page }) => {
  await open(page);
  await write(page, 'Milch kaufen');
  await expect(list(page)).toHaveCount(1);
  await page.getByLabel('Zeitpunkt der Erinnerung').fill('2020-01-01T09:00');
  await page.getByRole('button', { name: 'Erinnern' }).click();
  await expect(page.getByText('Erinnerung konnte nicht geplant werden.')).toBeVisible();
  await expect(page.getByText(/^Erinnerung:/)).toHaveCount(0);
});

test('deleting a note discards its reminders', async ({ page, request }) => {
  await open(page);
  await write(page, 'Milch kaufen');
  await expect(list(page)).toHaveCount(1);
  await page.getByLabel('Zeitpunkt der Erinnerung').fill('2999-01-01T09:00');
  await page.getByRole('button', { name: 'Erinnern' }).click();
  await expect(page.getByText(/^Erinnerung:/)).toBeVisible();
  await page.getByRole('button', { name: 'Löschen' }).click();
  await expect(list(page)).toHaveCount(0);
  await expectEmpty(request);
});
