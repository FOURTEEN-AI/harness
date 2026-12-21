import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { OverdueReminders, ReminderPlanner } from './reminders';

// Snapshot tests: the rendered markup is committed in __snapshots__/ and every change of it shows
// up as a line in the diff of the pull request. An intended change is accepted with
// `pnpm test -- -u` and reviewed there. In CI (CI=true) a missing snapshot fails instead of
// being written.

const note = { id: 1, text: 'Milch kaufen', createdAt: '2026-12-15T10:00:00Z' };
const overdue = { id: 1, noteId: 1, dueAt: '2026-12-14T08:00:00Z' };
const upcoming = { id: 2, noteId: 1, dueAt: '2026-12-16T08:00:00Z' };

beforeAll(() => {
  // toLocaleString of the note time depends on the time zone.
  process.env.TZ = 'Europe/Berlin';
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function stubApi(body: Record<string, unknown>) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => new Response(JSON.stringify(body[url] ?? []), { status: 200 })),
  );
}

describe('markup', () => {
  it('of the empty app', () => {
    stubApi({});
    const { container } = render(<App />);
    expect(container).toMatchSnapshot();
  });

  it('of the app with a note and its reminders', async () => {
    stubApi({
      '/api/notes': [note],
      '/api/notes/count': { count: 1 },
      '/api/reminders': [overdue, upcoming],
    });
    vi.useFakeTimers({ now: new Date('2026-12-15T12:00:00Z'), toFake: ['Date'] });
    const { container } = render(<App />);
    await screen.findByText('Notizen insgesamt: 1');
    await screen.findByText('Abgelaufene Erinnerungen');
    expect(container).toMatchSnapshot();
  });

  it('of the reminder planner', () => {
    vi.useFakeTimers({ now: new Date('2026-12-15T12:00:00Z') });
    const { container } = render(
      <ReminderPlanner reminders={[overdue, upcoming]} onPlan={async () => {}} />,
    );
    expect(container).toMatchSnapshot();
  });

  it('of the overdue reminders', () => {
    vi.useFakeTimers({ now: new Date('2026-12-15T12:00:00Z') });
    const { container } = render(
      <OverdueReminders reminders={[overdue, upcoming]} noteText={() => note.text} />,
    );
    expect(container).toMatchSnapshot();
  });
});
