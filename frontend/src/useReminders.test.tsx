import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useReminders } from './reminders';
import { mockFetch } from './test-helpers';

const reminder = { id: 1, noteId: 7, dueAt: '2026-12-16T08:00:00Z' };

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
});

describe('useReminders', () => {
  it('loads the reminders', async () => {
    mockFetch({ body: [reminder] });
    const { result } = renderHook(() => useReminders(vi.fn(), true));
    await waitFor(() => expect(result.current.reminders).toEqual([reminder]));
  });

  it('reports a failed load', async () => {
    mockFetch({ status: 500 });
    const onError = vi.fn();
    renderHook(() => useReminders(onError, true));
    await waitFor(() =>
      expect(onError).toHaveBeenCalledWith('Erinnerungen konnten nicht geladen werden.'),
    );
  });

  it('plans a reminder with the CSRF header and waits until the list shows it', async () => {
    document.cookie = 'XSRF-TOKEN=tok';
    const fetchMock = mockFetch({ body: [] }, { status: 201, body: {} }, { body: [reminder] });
    const { result } = renderHook(() => useReminders(vi.fn(), true));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    await act(() => result.current.plan(7, '2026-12-16T09:00'));
    const [url, init] = fetchMock.mock.calls[1] as unknown as [string, RequestInit];
    expect(url).toBe('/api/notes/7/reminders');
    expect(init.method).toBe('POST');
    expect(init.headers).toMatchObject({ 'X-XSRF-TOKEN': 'tok' });
    expect(JSON.parse(init.body as string)).toEqual({
      dueAt: new Date('2026-12-16T09:00').toISOString(),
    });
    expect(result.current.reminders).toEqual([reminder]);
  });

  it('reports a failed plan and does not load again', async () => {
    const fetchMock = mockFetch({ body: [] }, { status: 400 });
    const onError = vi.fn();
    const { result } = renderHook(() => useReminders(onError, true));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    await act(() => result.current.plan(7, '2026-12-16T09:00'));
    expect(onError).toHaveBeenCalledWith('Erinnerung konnte nicht geplant werden.');
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});
