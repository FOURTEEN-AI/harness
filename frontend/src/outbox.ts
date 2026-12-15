const ATTEMPTS = 10;
const DELAY_MS = 300;

// A read model is filled from the outbox, a moment after the request has been answered: load until
// the answer says what the write did, or give up after a few attempts.
export async function untilCaughtUp(load: () => Promise<boolean>): Promise<void> {
  for (let attempt = 0; attempt < ATTEMPTS; attempt++) {
    if (await load()) return;
    await new Promise((resolve) => setTimeout(resolve, DELAY_MS));
  }
}
