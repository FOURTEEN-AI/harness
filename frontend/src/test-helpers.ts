import { vi } from 'vitest';

type Answer = { status?: number; body?: unknown };

// Answers the calls of fetch in turn, the last answer again and again.
export function mockFetch(...answers: Answer[]) {
  const fetchMock = vi.fn(async () => {
    const { status = 200, body = [] } = answers.length > 1 ? answers.shift()! : answers[0]!;
    return new Response(JSON.stringify(body), { status });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}
