/**
 * "This mess just changed" signals inside the server process. A phone waiting on
 * GET /v1/messes/{id}/sync?wait=N is woken by them, so a change reaches the other phones in
 * about a second without push notifications (ARCHITECTURE section 8.4).
 *
 * One server process is enough for MealBook. With a second process this would move to
 * PostgreSQL LISTEN/NOTIFY; nothing else would change.
 */
export class MessEvents {
  private readonly listeners = new Map<string, Set<() => void>>();

  /** Called after a transaction that wrote to the mess has committed. */
  changed(messId: string): void {
    for (const fn of [...(this.listeners.get(messId) ?? [])]) fn();
  }

  /** Calls `fn` on every change to the mess until the returned function is called. */
  listen(messId: string, fn: () => void): () => void {
    let set = this.listeners.get(messId);
    if (!set) this.listeners.set(messId, (set = new Set()));
    set.add(fn);
    return () => {
      set.delete(fn);
      if (set.size === 0 && this.listeners.get(messId) === set) this.listeners.delete(messId);
    };
  }

  /** How many requests are waiting on the mess (for tests). */
  waiting(messId: string): number {
    return this.listeners.get(messId)?.size ?? 0;
  }
}

export const messEvents = new MessEvents();
