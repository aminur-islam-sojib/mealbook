import { sql } from 'drizzle-orm';
import { drizzle, type NodePgDatabase } from 'drizzle-orm/node-postgres';
import type { PgTransaction } from 'drizzle-orm/pg-core';
import type { NodePgQueryResultHKT } from 'drizzle-orm/node-postgres';
import type { ExtractTablesWithRelations } from 'drizzle-orm';
import pg from 'pg';
import { messEvents } from './mess-events.js';
import * as schema from './schema.js';

export type Schema = typeof schema;
export type Db = NodePgDatabase<Schema>;
export type Tx = PgTransaction<NodePgQueryResultHKT, Schema, ExtractTablesWithRelations<Schema>>;
/** Either the pool or a transaction: what read helpers take. */
export type Conn = Db | Tx;

// node-postgres gives bigint (int8) columns back as strings; ours always fit in a JS number
// (money up to 9 × 10^15 paisa, versions far below that), so read them as numbers.
pg.types.setTypeParser(pg.types.builtins.INT8, (v) => Number(v));

export function makePool(url: string): pg.Pool {
  return new pg.Pool({ connectionString: url, max: 10 });
}

export function makeDb(pool: pg.Pool): Db {
  return drizzle({ client: pool, schema, casing: 'snake_case' });
}

/** The next number from the server-wide sequence. Use in every update of a copied table. */
export const NEXT_VERSION = sql<number>`nextval('version_seq')`;

/**
 * Runs `fn` in a transaction that holds this mess's lock. Every write to a mess goes through
 * here, so writes to one mess happen one at a time and their versions are given out in the
 * order they commit. That is what lets sync say "everything up to version N" safely.
 * After the commit it signals the mess's waiting sync requests (mess-events.ts).
 */
export async function inMessTx<T>(db: Db, messId: string, fn: (tx: Tx) => Promise<T>): Promise<T> {
  const result = await db.transaction(async (tx) => {
    await lockMess(tx, messId);
    return fn(tx);
  });
  // Committed: wake the phones waiting for this mess's changes.
  messEvents.changed(messId);
  return result;
}

export async function lockMess(tx: Tx, messId: string): Promise<void> {
  await tx.execute(sql`select pg_advisory_xact_lock(1, hashtext(${messId}::text))`);
}

/** Postgres error code for a unique index violation. */
export function isUniqueViolation(e: unknown): boolean {
  const cause = (e as { cause?: { code?: string } })?.cause;
  return (e as { code?: string })?.code === '23505' || cause?.code === '23505';
}
