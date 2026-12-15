import { Injectable } from '@nestjs/common';
import { and, asc, eq, gt } from 'drizzle-orm';
import type { PgColumn, PgTable } from 'drizzle-orm/pg-core';
import { Clock } from '../common/clock.js';
import type { Db } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import {
  activity,
  costs,
  deposits,
  duties,
  mealDefaults,
  mealLocks,
  mealTypes,
  meals,
  members,
  messes,
  periodResults,
  periods,
} from '../db/schema.js';

export const SYNC_PAGE_MAX = 2000;

type Synced = PgTable & { version: PgColumn };

/** The tables phones copy, by the name they have in a sync page. */
const TABLES: ReadonlyArray<readonly [string, Synced, PgColumn]> = [
  ['messes', messes, messes.id],
  ['members', members, members.messId],
  ['mealTypes', mealTypes, mealTypes.messId],
  ['mealDefaults', mealDefaults, mealDefaults.messId],
  ['meals', meals, meals.messId],
  ['mealLocks', mealLocks, mealLocks.messId],
  ['periods', periods, periods.messId],
  ['costs', costs, costs.messId],
  ['deposits', deposits, deposits.messId],
  ['duties', duties, duties.messId],
  ['periodResults', periodResults, periodResults.messId],
  ['activity', activity, activity.messId],
];

export interface SyncPage {
  changes: Record<string, Record<string, unknown>[]>;
  /** Send this as `since` next time. */
  next: number;
  hasMore: boolean;
  serverTime: number;
}

/** A row as phones see it: times as epoch millis, nothing server-only. */
function toWire(table: string, row: Record<string, unknown>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(row)) out[k] = v instanceof Date ? v.getTime() : v;
  if (table === 'members') {
    out.hasApp = out.userId !== null;
    delete out.userId;
  }
  if (table === 'messes') delete out.createdByUser;
  return out;
}

/**
 * Every copied row of the mess with version > since, oldest first, at most `limit`
 * (ARCHITECTURE section 8.3). Writes to a mess hold its lock and take versions in commit order,
 * so one snapshot always holds every version up to the newest one it can see: nothing is skipped.
 */
@Injectable()
export class SyncService {
  constructor(
    @InjectDb() private readonly db: Db,
    private readonly clock: Clock,
  ) {}

  async pull(messId: string, since: number, limit: number): Promise<SyncPage> {
    return this.db.transaction(
      async (tx) => {
        const found: { table: string; row: Record<string, unknown> & { version: number } }[] = [];
        for (const [name, table, messCol] of TABLES) {
          const rows = (await tx
            .select()
            .from(table)
            .where(and(eq(messCol, messId), gt(table.version, since)))
            .orderBy(asc(table.version))
            .limit(limit + 1)) as (Record<string, unknown> & { version: number })[];
          for (const row of rows) found.push({ table: name, row });
        }
        found.sort((a, b) => a.row.version - b.row.version);
        const page = found.slice(0, limit);
        const changes: SyncPage['changes'] = {};
        for (const { table, row } of page) (changes[table] ??= []).push(toWire(table, row));
        return {
          changes,
          next: page.length ? page[page.length - 1]!.row.version : since,
          hasMore: found.length > limit,
          serverTime: this.clock.now(),
        };
      },
      { isolationLevel: 'repeatable read', accessMode: 'read only' },
    );
  }
}
