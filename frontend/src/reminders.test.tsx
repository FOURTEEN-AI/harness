import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { OverdueReminders, ReminderPlanner } from './reminders';

const NOW = new Date('2026-12-15T12:00:00Z');
const overdue = { id: 1, noteId: 7, dueAt: '2026-12-14T08:00:00Z' };
const upcoming = { id: 2, noteId: 7, dueAt: '2026-12-16T08:00:00Z' };

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe('overdue reminders', () => {
  it('stay hidden while nothing is overdue', () => {
    vi.useFakeTimers({ now: NOW });
    const { container } = render(<OverdueReminders reminders={[upcoming]} noteText={() => 'x'} />);
    expect(container.innerHTML).toBe('');
  });

  it('show the note text of every reminder whose time has passed', () => {
    vi.useFakeTimers({ now: NOW });
    render(<OverdueReminders reminders={[overdue, upcoming]} noteText={() => 'Milch kaufen'} />);
    expect(screen.getByRole('heading', { name: 'Abgelaufene Erinnerungen' })).toBeDefined();
    expect(screen.getAllByText('Milch kaufen')).toHaveLength(1);
  });

  it('mark an overdue reminder in the planner, not an upcoming one', () => {
    vi.useFakeTimers({ now: NOW });
    render(<ReminderPlanner reminders={[overdue, upcoming]} onPlan={async () => {}} />);
    expect(screen.getAllByTitle('Abgelaufen')).toHaveLength(1);
  });
});

describe('reminder planner', () => {
  it('plans the chosen time and clears the input', async () => {
    const onPlan = vi.fn(async () => {});
    render(<ReminderPlanner reminders={[]} onPlan={onPlan} />);
    const input = screen.getByLabelText('Zeitpunkt der Erinnerung') as HTMLInputElement;
    const button = screen.getByRole('button', { name: 'Erinnern' }) as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    fireEvent.change(input, { target: { value: '2026-12-16T09:00' } });
    fireEvent.click(button);
    await waitFor(() => expect(input.value).toBe(''));
    expect(onPlan).toHaveBeenCalledWith('2026-12-16T09:00');
  });
});
