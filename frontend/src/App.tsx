import { useEffect, useState, type FormEvent } from 'react';
import type { paths } from './api';
import { csrfHeader } from './csrf';
import { untilCaughtUp } from './outbox';
import { OverdueReminders, ReminderPlanner, useReminders } from './reminders';

type ListNotes = paths['/api/notes']['get'];
type Note = ListNotes['responses'][200]['content']['*/*'][number];
type CountNotes = paths['/api/notes/count']['get'];
type NoteCount = CountNotes['responses'][200]['content']['*/*'];
type CreateNote = paths['/api/notes']['post'];
type NewNote = CreateNote['requestBody']['content']['application/json'];
type DeleteNote = paths['/api/notes/{id}']['delete'];

const MAX_LENGTH = 280;
export function App() {
  const [notes, setNotes] = useState<Note[]>([]);
  const [text, setText] = useState('');
  const [noteCount, setNoteCount] = useState<NoteCount['count'] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);
  const { reminders, plan } = useReminders(setError, loaded);

  async function loadCount(expected: number) {
    await untilCaughtUp(async () => {
      const response = await fetch('/api/notes/count');
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const { count } = (await response.json()) as NoteCount;
      setNoteCount(count);
      return count === expected;
    });
  }

  useEffect(() => {
    fetch('/api/notes')
      .then((response) => {
        if (!response.ok) throw new Error(`HTTP ${response.status}`);
        return response.json() as Promise<Note[]>;
      })
      .then((notes) => {
        setNotes(notes);
        setLoaded(true);
        return loadCount(notes.length);
      })
      .catch(() => setError('Notizen konnten nicht geladen werden.'));
  }, []);

  async function save(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const response = await fetch('/api/notes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...csrfHeader() },
      body: JSON.stringify({ text } satisfies NewNote),
    });
    if (!response.ok) {
      setError('Notiz konnte nicht gespeichert werden.');
      return;
    }
    const note = (await response.json()) as Note;
    setNotes([note, ...notes]);
    loadCount(notes.length + 1).catch(() => setError('Notizenzahl konnte nicht geladen werden.'));
    setText('');
  }

  async function remove(id: DeleteNote['parameters']['path']['id']) {
    setError(null);
    const response = await fetch(`/api/notes/${id}`, { method: 'DELETE', headers: csrfHeader() });
    if (!response.ok && response.status !== 404) {
      setError('Notiz konnte nicht gelöscht werden.');
      return;
    }
    setNotes((current) => current.filter((note) => note.id !== id));
    loadCount(notes.length - 1).catch(() => setError('Notizenzahl konnte nicht geladen werden.'));
  }

  return (
    <main>
      <h1>Notizen</h1>
      <form data-ui="Notizformular" onSubmit={save}>
        <textarea
          value={text}
          onChange={(event) => setText(event.target.value)}
          placeholder="Neue Notiz"
          rows={4}
        />
        <p className={text.length > MAX_LENGTH ? 'error' : undefined}>
          {text.length}/{MAX_LENGTH}
          {text.length > MAX_LENGTH && ' – Die Notiz ist zu lang.'}
        </p>
        <button type="submit" disabled={text.trim() === '' || text.length > MAX_LENGTH}>
          Speichern
        </button>
      </form>
      {error && <p className="error">{error}</p>}
      <OverdueReminders
        reminders={reminders}
        noteText={(noteId) => notes.find((note) => note.id === noteId)?.text}
      />
      <p>Notizen insgesamt: {noteCount ?? '…'}</p>
      <ul data-ui="Notizliste">
        {notes.map((note) => (
          <li key={note.id}>
            <time dateTime={note.createdAt}>
              {new Date(note.createdAt).toLocaleString('de-DE')}
            </time>
            <p>{note.text}</p>
            <ReminderPlanner
              reminders={reminders.filter((reminder) => reminder.noteId === note.id)}
              onPlan={(dueAt) => plan(note.id, dueAt)}
            />
            <button type="button" className="icon-button" onClick={() => remove(note.id)}>
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M3 6h18" />
                <path d="M8 6V4h8v2" />
                <path d="M19 6l-1 14H6L5 6" />
                <path d="M10 11v6M14 11v6" />
              </svg>
              Löschen
            </button>
          </li>
        ))}
      </ul>
    </main>
  );
}
