import { expect, test, type Page, type Request } from '@playwright/test';

type Note = { id: number; text: string; createdAt: string };
type Reminder = { id: number; noteId: number; dueAt: string };

// A small backend inside the test: the page talks to it as to the real API, and the tests see what
// the page really sent (method, CSRF header, body).
async function backend(page: Page, state: { notes: Note[]; reminders: Reminder[] }) {
  const writes: { method: string; path: string; csrf: string | undefined; body: unknown }[] = [];
  const failing = new Set<string>();
  let nextId = 100;

  await page.route('**/api/**', async (route) => {
    const request: Request = route.request();
    const path = new URL(request.url()).pathname;
    const method = request.method();
    const json = (body: unknown, status = 200) =>
      route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

    if (method !== 'GET') {
      writes.push({
        method,
        path,
        csrf: request.headers()['x-xsrf-token'],
        body: request.postDataJSON(),
      });
      if (failing.has(`${method} ${path}`)) return json({}, 500);
    }
    if (method === 'GET' && path === '/api/notes') return json(state.notes);
    if (method === 'GET' && path === '/api/notes/count') return json({ count: state.notes.length });
    if (method === 'GET' && path === '/api/reminders') return json(state.reminders);
    if (method === 'POST' && path === '/api/notes') {
      const note = {
        id: nextId++,
        text: (request.postDataJSON() as { text: string }).text,
        createdAt: '2026-12-15T10:00:00Z',
      };
      state.notes = [note, ...state.notes];
      return json(note, 201);
    }
    const noteId = /^\/api\/notes\/(\d+)(\/reminders)?$/.exec(path)?.[1];
    if (method === 'DELETE' && noteId) {
      state.notes = state.notes.filter((note) => note.id !== Number(noteId));
      return route.fulfill({ status: 204 });
    }
    if (method === 'POST' && noteId && path.endsWith('/reminders')) {
      const { dueAt } = request.postDataJSON() as { dueAt: string };
      state.reminders = [...state.reminders, { id: nextId++, noteId: Number(noteId), dueAt }];
      return json({}, 201);
    }
    return json({}, 404);
  });
  return { writes, failing };
}

const milk: Note = { id: 1, text: 'Milch kaufen', createdAt: '2026-12-14T08:00:00Z' };

test.beforeEach(async ({ context }) => {
  await context.addCookies([
    { name: 'XSRF-TOKEN', value: 'token%201', url: 'http://localhost:5173' },
  ]);
});

test('the list shows the notes and their number', async ({ page }) => {
  await backend(page, { notes: [milk], reminders: [] });
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Notizen' })).toBeVisible();
  await expect(page.getByRole('list').filter({ hasText: 'Milch kaufen' })).toBeVisible();
  await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();
});

test('write a note: it appears at the top, the form is cleared, the count follows', async ({
  page,
}) => {
  const { writes } = await backend(page, { notes: [milk], reminders: [] });
  await page.goto('/');
  await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();

  const save = page.getByRole('button', { name: 'Speichern' });
  await expect(save).toBeDisabled();
  await page.getByPlaceholder('Neue Notiz').fill('Brot kaufen');
  await expect(page.getByText('11/280')).toBeVisible();
  await save.click();

  await expect(page.getByPlaceholder('Neue Notiz')).toHaveValue('');
  const items = page.locator('[data-ui=Notizliste] > li');
  await expect(items).toHaveCount(2);
  await expect(items.first()).toContainText('Brot kaufen');
  await expect(page.getByText('Notizen insgesamt: 2')).toBeVisible();
  // The write carries the CSRF token of the cookie, decoded.
  expect(writes).toEqual([
    { method: 'POST', path: '/api/notes', csrf: 'token 1', body: { text: 'Brot kaufen' } },
  ]);
});

test('a text that is too long cannot be saved', async ({ page }) => {
  const { writes } = await backend(page, { notes: [], reminders: [] });
  await page.goto('/');
  await page.getByPlaceholder('Neue Notiz').fill('x'.repeat(281));
  await expect(page.getByText('Die Notiz ist zu lang.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Speichern' })).toBeDisabled();
  expect(writes).toEqual([]);
});

test('a refused save shows an error and keeps the text', async ({ page }) => {
  const { failing } = await backend(page, { notes: [], reminders: [] });
  failing.add('POST /api/notes');
  await page.goto('/');
  await page.getByPlaceholder('Neue Notiz').fill('Brot kaufen');
  await page.getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByText('Notiz konnte nicht gespeichert werden.')).toBeVisible();
  await expect(page.getByPlaceholder('Neue Notiz')).toHaveValue('Brot kaufen');
  await expect(page.locator('[data-ui=Notizliste] > li')).toHaveCount(0);
});

test('delete a note: it disappears and the count follows', async ({ page }) => {
  const { writes } = await backend(page, { notes: [milk], reminders: [] });
  await page.goto('/');
  await expect(page.getByText('Notizen insgesamt: 1')).toBeVisible();
  await page.getByRole('button', { name: 'Löschen' }).click();
  await expect(page.locator('[data-ui=Notizliste] > li')).toHaveCount(0);
  await expect(page.getByText('Notizen insgesamt: 0')).toBeVisible();
  expect(writes).toMatchObject([{ method: 'DELETE', path: '/api/notes/1', csrf: 'token 1' }]);
});

test('plan a reminder: it is listed at the note', async ({ page }) => {
  const { writes } = await backend(page, { notes: [milk], reminders: [] });
  await page.goto('/');
  const remind = page.getByRole('button', { name: 'Erinnern' });
  await expect(remind).toBeDisabled();
  await page.getByLabel('Zeitpunkt der Erinnerung').fill('2030-01-01T09:00');
  await remind.click();
  await expect(page.getByText(/^Erinnerung:/)).toBeVisible();
  await expect(page.getByLabel('Zeitpunkt der Erinnerung')).toHaveValue('');
  expect(writes).toMatchObject([
    { method: 'POST', path: '/api/notes/1/reminders', csrf: 'token 1' },
  ]);
  // A reminder in the future is not overdue.
  await expect(page.getByRole('heading', { name: 'Abgelaufene Erinnerungen' })).toHaveCount(0);
});

test('an overdue reminder is shown above the notes with its note', async ({ page }) => {
  await backend(page, {
    notes: [milk],
    reminders: [{ id: 7, noteId: 1, dueAt: '2020-01-01T09:00:00Z' }],
  });
  await page.goto('/');
  const overdue = page.locator('section.overdue');
  await expect(overdue.getByRole('heading', { name: 'Abgelaufene Erinnerungen' })).toBeVisible();
  await expect(overdue).toContainText('Milch kaufen');
});

test('the page says so when the notes cannot be loaded', async ({ page }) => {
  await page.route('**/api/**', (route) => route.fulfill({ status: 500, body: '{}' }));
  await page.goto('/');
  await expect(page.getByText('Notizen konnten nicht geladen werden.')).toBeVisible();
});
