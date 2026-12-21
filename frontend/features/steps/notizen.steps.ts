import { expect } from '@playwright/test';
import { createBdd } from 'playwright-bdd';

// Steps of features/notizen.feature: the real frontend in a browser against the real application
// (see playwright.config.ts). A note that a scenario saves is removed again by the project's
// cleanup in the same file, so the end-to-end tests that follow start with an empty list.
const { Given, When, Then, After } = createBdd();

const field = (page: import('@playwright/test').Page) => page.getByPlaceholder('Neue Notiz');

Given('die Seite der Notizen ist geöffnet', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByText(/^Notizen insgesamt: \d+$/)).toBeVisible();
});

When('ich die Notiz {string} speichere', async ({ page }, text: string) => {
  await field(page).fill(text);
  await page.getByRole('button', { name: 'Speichern' }).click();
  await expect(page.locator('[data-ui=Notizliste] > li').first()).toContainText(text);
});

When('ich {int} Zeichen in das Eingabefeld tippe', async ({ page }, count: number) => {
  await field(page).fill('x'.repeat(count));
});

Then('ist das Eingabefeld leer', async ({ page }) => {
  await expect(field(page)).toHaveValue('');
});

Then('steht unter dem Textfeld {string}', async ({ page }, text: string) => {
  await expect(page.getByText(text, { exact: false }).first()).toBeVisible();
});

Then('die Meldung sagt, dass die Notiz zu lang ist', async ({ page }) => {
  await expect(page.getByText('Die Notiz ist zu lang.')).toBeVisible();
});

After(async ({ request }) => {
  await request.get('/api/notes'); // Spring hands out the CSRF cookie with the first answer
  const token = (await request.storageState()).cookies.find((c) => c.name === 'XSRF-TOKEN')?.value;
  const notes = (await (await request.get('/api/notes')).json()) as { id: number }[];
  for (const { id } of notes) {
    await request.delete(`/api/notes/${id}`, {
      headers: { 'X-XSRF-TOKEN': decodeURIComponent(token ?? '') },
    });
  }
});
