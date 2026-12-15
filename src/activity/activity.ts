import { activity } from '../db/schema.js';
import type { Tx } from '../db/db.js';
import { newId } from '../common/ids.js';

export interface ActivityIn {
  messId: string;
  /** Null when the server did it. */
  actorMemberId: string | null;
  action: string;
  entity: string;
  entityId?: string | null;
  before?: unknown;
  after?: unknown;
  at: Date;
}

/** Adds a line to the mess's activity log (PRD F9.1). Append only; copied to phones. */
export async function logActivity(tx: Tx, a: ActivityIn): Promise<number> {
  const [row] = await tx
    .insert(activity)
    .values({
      id: newId(),
      messId: a.messId,
      actorMemberId: a.actorMemberId,
      action: a.action,
      entity: a.entity,
      entityId: a.entityId ?? null,
      before: a.before ?? null,
      after: a.after ?? null,
      at: a.at,
    })
    .returning({ version: activity.version });
  return row!.version;
}
