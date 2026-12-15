import { cleanup, render, screen } from '@testing-library/react';
import axe from 'axe-core';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';

const note = { id: 1, text: 'Milch kaufen', createdAt: '2026-12-15T10:00:00Z' };
const overdue = { id: 7, noteId: 1, dueAt: '2026-12-14T09:00:00Z' };

function serve(table: Record<string, { status?: number; body?: unknown }>) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const answer = table[`${init?.method ?? 'GET'} ${url}`] ?? { status: 404 };
      return new Response(JSON.stringify(answer.body ?? {}), { status: answer.status ?? 200 });
    }),
  );
}

// axe-core against the rendered DOM. Colour contrast needs a real layout engine, which jsdom
// does not have, so that rule is switched off here.
async function violations(container: HTMLElement) {
  const { violations } = await axe.run(container, {
    rules: { 'color-contrast': { enabled: false } },
  });
  return violations.map(
    (violation) => `${violation.id}: ${violation.nodes.map((n) => n.target).join(', ')}`,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('Accessibility (axe-core)', () => {
  it('has no violations with notes and an overdue reminder', async () => {
    serve({
      'GET /api/notes': { body: [note] },
      'GET /api/notes/count': { body: { count: 1 } },
      'GET /api/reminders': { body: [overdue] },
    });
    const { container } = render(<App />);
    await screen.findAllByText('Milch kaufen');
    expect(await violations(container)).toEqual([]);
  });

  it('has no violations with an error message', async () => {
    serve({ 'GET /api/notes': { status: 500 }, 'GET /api/reminders': { body: [] } });
    const { container } = render(<App />);
    await screen.findByText('Notizen konnten nicht geladen werden.');
    expect(await violations(container)).toEqual([]);
  });
});
