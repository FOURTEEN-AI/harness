import { useEffect, useState, type FormEvent } from 'react';
import type { paths } from './api';
import { csrfHeader } from './csrf';
import { untilCaughtUp } from './outbox';

type PlanReminder = paths['/api/notes/{id}/reminders']['post'];
type NewReminder = PlanReminder['requestBody']['content']['application/json'];
type ListReminders = paths['/api/reminders']['get'];
type Reminder = ListReminders['responses'][200]['content']['*/*'][number];

const isOverdue = (reminder: Reminder) => new Date(reminder.dueAt).getTime() <= Date.now();

// The first request of the page is answered with the Basic challenge and a fresh XSRF-TOKEN cookie.
// Two of them in parallel give two cookies, and Firefox then sends one and lets the page read the
// other, so a write is refused. The reminders therefore wait (`ready`) for the first answer.
export function useReminders(onError: (message: string | null) => void, ready: boolean) {
  const [reminders, setReminders] = useState<Reminder[]>([]);

  async function load(): Promise<Reminder[]> {
    const response = await fetch('/api/reminders');
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    const loaded = (await response.json()) as Reminder[];
    setReminders(loaded);
    return loaded;
  }

  useEffect(() => {
    if (!ready) return;
    load().catch(() => onError('Erinnerungen konnten nicht geladen werden.'));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ready]);

  async function plan(noteId: number, dueAt: string) {
    onError(null);
    const body: NewReminder = { dueAt: new Date(dueAt).toISOString() };
    const response = await fetch(`/api/notes/${noteId}/reminders`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...csrfHeader() },
      body: JSON.stringify(body),
    });
    if (!response.ok) {
      onError('Erinnerung konnte nicht geplant werden.');
      return;
    }
    const countOf = (list: Reminder[]) =>
      list.filter((reminder) => reminder.noteId === noteId).length;
    const before = countOf(reminders);
    await untilCaughtUp(async () => countOf(await load()) > before);
  }

  return { reminders, plan };
}

export function ReminderPlanner({
  reminders,
  onPlan,
}: {
  reminders: Reminder[];
  onPlan: (dueAt: string) => Promise<void>;
}) {
  const [dueAt, setDueAt] = useState('');

  async function submit(event: FormEvent) {
    event.preventDefault();
    await onPlan(dueAt);
    setDueAt('');
  }

  return (
    <div>
      <ul>
        {reminders.map((reminder) => (
          <li key={reminder.id}>
            {isOverdue(reminder) && <span title="Abgelaufen">❗ </span>}
            Erinnerung:{' '}
            <time dateTime={reminder.dueAt}>
              {new Date(reminder.dueAt).toLocaleString('de-DE')}
            </time>
          </li>
        ))}
      </ul>
      <form onSubmit={submit}>
        <input
          type="datetime-local"
          aria-label="Zeitpunkt der Erinnerung"
          value={dueAt}
          onChange={(event) => setDueAt(event.target.value)}
        />
        <button type="submit" disabled={dueAt === ''}>
          Erinnern
        </button>
      </form>
    </div>
  );
}

// The reminders whose time has passed, above the notes, the oldest first.
export function OverdueReminders({
  reminders,
  noteText,
}: {
  reminders: Reminder[];
  noteText: (noteId: number) => string | undefined;
}) {
  const overdue = reminders.filter(isOverdue);
  if (overdue.length === 0) return null;
  return (
    <section className="overdue">
      <h2>Abgelaufene Erinnerungen</h2>
      <ul>
        {overdue.map((reminder) => (
          <li key={reminder.id}>
            <span title="Abgelaufen">❗ </span>
            <time dateTime={reminder.dueAt}>
              {new Date(reminder.dueAt).toLocaleString('de-DE')}
            </time>
            <p>{noteText(reminder.noteId) ?? 'Notiz nicht gefunden'}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}
