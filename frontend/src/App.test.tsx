import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';

const note = { id: 1, text: 'Milch kaufen', createdAt: '2026-12-15T10:00:00Z' };
type Routes = Record<string, { status?: number; body?: unknown }>;

// Routes by "METHOD /path"; unknown routes answer 404.
function routes(table: Routes) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const answer = table[`${init?.method ?? 'GET'} ${url}`] ?? { status: 404 };
    return new Response(JSON.stringify(answer.body ?? {}), { status: answer.status ?? 200 });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

const base: Routes = {
  'GET /api/notes': { body: [note] },
  'GET /api/notes/count': { body: { count: 1 } },
  'GET /api/reminders': { body: [] },
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('App', () => {
  it('shows the notes and their count', async () => {
    routes(base);
    render(<App />);
    expect(await screen.findByText('Milch kaufen')).toBeDefined();
    await screen.findByText('Notizen insgesamt: 1');
  });

  it('reports notes that cannot be loaded', async () => {
    routes({ ...base, 'GET /api/notes': { status: 500 } });
    render(<App />);
    expect(await screen.findByText('Notizen konnten nicht geladen werden.')).toBeDefined();
  });

  it('locks Speichern for an empty and for a too long note', () => {
    routes(base);
    render(<App />);
    const save = screen.getByRole('button', { name: 'Speichern' }) as HTMLButtonElement;
    const text = screen.getByPlaceholderText('Neue Notiz');
    expect(save.disabled).toBe(true);
    fireEvent.change(text, { target: { value: '   ' } });
    expect(save.disabled).toBe(true);
    fireEvent.change(text, { target: { value: 'a'.repeat(280) } });
    expect(save.disabled).toBe(false);
    fireEvent.change(text, { target: { value: 'a'.repeat(281) } });
    expect(save.disabled).toBe(true);
    expect(screen.getByText(/Die Notiz ist zu lang/)).toBeDefined();
  });

  it('saves a note, puts it on top and clears the input', async () => {
    const created = { id: 2, text: 'Brot', createdAt: '2026-12-15T11:00:00Z' };
    routes({ ...base, 'POST /api/notes': { status: 201, body: created } });
    render(<App />);
    await screen.findByText('Milch kaufen');
    const text = screen.getByPlaceholderText('Neue Notiz') as HTMLTextAreaElement;
    fireEvent.change(text, { target: { value: 'Brot' } });
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await screen.findByText('Brot');
    await waitFor(() => expect(text.value).toBe(''));
    expect(screen.getAllByRole('listitem')[0]?.textContent).toContain('Brot');
  });

  it('reports a note that cannot be saved and keeps the input', async () => {
    routes({ ...base, 'POST /api/notes': { status: 500 } });
    render(<App />);
    await screen.findByText('Milch kaufen');
    const text = screen.getByPlaceholderText('Neue Notiz') as HTMLTextAreaElement;
    fireEvent.change(text, { target: { value: 'Brot' } });
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    expect(await screen.findByText('Notiz konnte nicht gespeichert werden.')).toBeDefined();
    expect(text.value).toBe('Brot');
  });

  it('deletes a note, also when it is already gone (404)', async () => {
    routes({ ...base, 'DELETE /api/notes/1': { status: 404 } });
    render(<App />);
    await screen.findByText('Milch kaufen');
    fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
    await waitFor(() => expect(screen.queryByText('Milch kaufen')).toBeNull());
  });

  it('reports a note that cannot be deleted and keeps it', async () => {
    routes({ ...base, 'DELETE /api/notes/1': { status: 500 } });
    render(<App />);
    await screen.findByText('Milch kaufen');
    fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
    expect(await screen.findByText('Notiz konnte nicht gelöscht werden.')).toBeDefined();
    expect(screen.getByText('Milch kaufen')).toBeDefined();
  });

  it('lists an overdue reminder above the notes with the text of its note', async () => {
    const overdue = { id: 5, noteId: 1, dueAt: '2020-01-01T08:00:00Z' };
    routes({ ...base, 'GET /api/reminders': { body: [overdue] } });
    render(<App />);
    const section = (await screen.findByRole('heading', { name: 'Abgelaufene Erinnerungen' }))
      .parentElement!;
    expect(section.textContent).toContain('Milch kaufen');
  });

  it('plans a reminder for a note', async () => {
    const fetchMock = routes({
      ...base,
      'POST /api/notes/1/reminders': { status: 201 },
    });
    render(<App />);
    await screen.findByText('Milch kaufen');
    fireEvent.change(screen.getByLabelText('Zeitpunkt der Erinnerung'), {
      target: { value: '2099-01-01T09:00' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Erinnern' }));
    await waitFor(() =>
      expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true),
    );
  });
});
