import { afterEach, describe, expect, it, vi } from 'vitest';
import { untilCaughtUp } from './outbox';

afterEach(() => vi.useRealTimers());

describe('untilCaughtUp', () => {
  it('loads once when the first answer is already up to date', async () => {
    const load = vi.fn().mockResolvedValue(true);
    await untilCaughtUp(load);
    expect(load).toHaveBeenCalledTimes(1);
  });

  it('loads again until the answer is up to date', async () => {
    vi.useFakeTimers();
    const load = vi
      .fn()
      .mockResolvedValueOnce(false)
      .mockResolvedValueOnce(false)
      .mockResolvedValue(true);
    await vi.runAllTimersAsync().then(() => undefined);
    const done = untilCaughtUp(load);
    await vi.runAllTimersAsync();
    await done;
    expect(load).toHaveBeenCalledTimes(3);
  });

  it('gives up after ten attempts', async () => {
    vi.useFakeTimers();
    const load = vi.fn().mockResolvedValue(false);
    const done = untilCaughtUp(load);
    await vi.runAllTimersAsync();
    await done;
    expect(load).toHaveBeenCalledTimes(10);
  });
});
