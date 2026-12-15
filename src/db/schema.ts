// The server's tables (ARCHITECTURE.md section 6). Column names are snake_case in
// PostgreSQL; drizzle maps them from these camelCase keys (casing: 'snake_case').
//
// Tables that phones copy carry `version` (from one server-wide sequence), `updated_at`,
// `updated_by` (a member id; null = the server itself) and `deleted` (soft delete).
// Money is whole paisa (bigint), days are epoch days (integer).
import { sql } from 'drizzle-orm';
import {
  bigint,
  boolean,
  index,
  integer,
  jsonb,
  pgSequence,
  pgTable,
  text,
  timestamp,
  uniqueIndex,
  uuid,
} from 'drizzle-orm/pg-core';

export const versionSeq = pgSequence('version_seq', { startWith: 1 });

const at = () => timestamp({ withTimezone: true, mode: 'date' });
const money = () => bigint({ mode: 'number' });
/** Every insert takes the next number; every update sets it again with NEXT_VERSION. */
const version = () =>
  bigint({ mode: 'number' })
    .notNull()
    .default(sql`nextval('version_seq')`);

/** The columns every copied table has. A function, so each table gets its own builders. */
const synced = () => ({
  version: version(),
  updatedAt: at().notNull().defaultNow(),
  updatedBy: uuid(),
  deleted: boolean().notNull().default(false),
});

// ---- server only ----

export const users = pgTable('users', {
  id: uuid().primaryKey(),
  /** Google's stable id for the account. Null once the account is deleted. */
  googleSub: text().unique(),
  email: text(),
  name: text().notNull(),
  photoUrl: text(),
  createdAt: at().notNull().defaultNow(),
  deletedAt: at(),
});

export const sessions = pgTable(
  'sessions',
  {
    /** SHA-256 of the token, hex. The token itself is never stored. */
    tokenHash: text().primaryKey(),
    userId: uuid().notNull().references(() => users.id),
    device: text(),
    createdAt: at().notNull().defaultNow(),
    lastUsedAt: at().notNull().defaultNow(),
    expiresAt: at().notNull(),
  },
  (t) => [index().on(t.userId)],
);

export const invites = pgTable('invites', {
  code: text().primaryKey(),
  messId: uuid().notNull().references(() => messes.id),
  /** Set when the invite is for claiming one member without the app. */
  claimMemberId: uuid().references(() => members.id),
  createdBy: uuid().notNull().references(() => members.id),
  createdAt: at().notNull().defaultNow(),
  expiresAt: at().notNull(),
  usesLeft: integer().notNull(),
});

export const appliedOps = pgTable(
  'applied_ops',
  {
    opId: uuid().primaryKey(),
    userId: uuid().notNull().references(() => users.id),
    messId: uuid().notNull(),
    /** The result sent back the first time, sent again if the op comes again. */
    result: jsonb().notNull(),
    at: at().notNull().defaultNow(),
  },
  (t) => [index().on(t.at)],
);

// ---- copied to phones ----

export const messes = pgTable(
  'messes',
  {
    id: uuid().primaryKey(),
    name: text().notNull(),
    /** EQUAL | BY_DAYS */
    sharedSplit: text().notNull().default('EQUAL'),
    /** 1..28: the day each billing month starts. */
    monthStartDay: integer().notNull().default(1),
    createdAt: at().notNull().defaultNow(),
    createdByUser: uuid().notNull().references(() => users.id),
    ...synced(),
  },
  (t) => [index().on(t.id, t.version)],
);

export const members = pgTable(
  'members',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    /** Null = a member without the app. */
    userId: uuid().references(() => users.id),
    name: text().notNull(),
    /** OWNER | MANAGER | MEMBER */
    role: text().notNull(),
    joinedDay: integer().notNull(),
    leftDay: integer(),
    ...synced(),
  },
  (t) => [
    index().on(t.messId, t.version),
    uniqueIndex('members_one_owner').on(t.messId).where(sql`role = 'OWNER'`),
    uniqueIndex('members_one_manager').on(t.messId).where(sql`role = 'MANAGER'`),
    uniqueIndex('members_one_current_row_per_user')
      .on(t.messId, t.userId)
      .where(sql`user_id is not null and left_day is null`),
    index().on(t.userId),
  ],
);

export const mealTypes = pgTable(
  'meal_types',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    name: text().notNull(),
    /** Hundredths: 50 = half a meal. */
    weight: integer().notNull(),
    /** 0 = same day, -1 = the day before. */
    cutoffDayOffset: integer().notNull(),
    /** Minutes after midnight, Dhaka time. */
    cutoffMinute: integer().notNull(),
    sort: integer().notNull(),
    active: boolean().notNull().default(true),
    /** The lock job never locks days before this (the day the type was added or switched back on). */
    lockFromDay: integer().notNull(),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version)],
);

export const mealDefaults = pgTable(
  'meal_defaults',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    memberId: uuid().notNull().references(() => members.id),
    mealTypeId: uuid().notNull().references(() => mealTypes.id),
    qty: integer().notNull(),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version), uniqueIndex().on(t.memberId, t.mealTypeId)],
);

export const meals = pgTable(
  'meals',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    memberId: uuid().notNull().references(() => members.id),
    day: integer().notNull(),
    mealTypeId: uuid().notNull().references(() => mealTypes.id),
    qty: integer().notNull(),
    guestQty: integer().notNull().default(0),
    /** The meal type's weight; copied again when the meal locks, then kept. */
    weight: integer().notNull(),
    locked: boolean().notNull().default(false),
    ...synced(),
  },
  (t) => [
    index().on(t.messId, t.version),
    index().on(t.messId, t.day),
    uniqueIndex().on(t.memberId, t.day, t.mealTypeId),
  ],
);

export const mealLocks = pgTable(
  'meal_locks',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    day: integer().notNull(),
    mealTypeId: uuid().notNull().references(() => mealTypes.id),
    lockedAt: at().notNull().defaultNow(),
    ...synced(),
  },
  (t) => [
    index().on(t.messId, t.version),
    uniqueIndex().on(t.messId, t.day, t.mealTypeId),
    // The lock job asks for each meal type's last locked day every minute.
    index().on(t.mealTypeId, t.day),
  ],
);

export const periods = pgTable(
  'periods',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    startDay: integer().notNull(),
    endDay: integer().notNull(),
    /** OPEN | CLOSED */
    status: text().notNull(),
    managerMemberId: uuid().references(() => members.id),
    closedAt: at(),
    closedBy: uuid().references(() => members.id),
    ...synced(),
  },
  (t) => [
    index().on(t.messId, t.version),
    uniqueIndex('periods_one_open').on(t.messId).where(sql`status = 'OPEN'`),
  ],
);

export const costs = pgTable(
  'costs',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    day: integer().notNull(),
    /** BAZAR | SHARED | PERSONAL */
    kind: text().notNull(),
    amount: money().notNull(),
    title: text().notNull(),
    note: text().notNull().default(''),
    /** Null = paid from the fund. */
    paidByMemberId: uuid().references(() => members.id),
    /** PERSONAL only: who is charged. */
    chargedMemberId: uuid().references(() => members.id),
    /** PENDING | APPROVED | REJECTED */
    status: text().notNull(),
    createdBy: uuid().notNull().references(() => members.id),
    createdAt: at().notNull().defaultNow(),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version), index().on(t.messId, t.day)],
);

export const deposits = pgTable(
  'deposits',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    day: integer().notNull(),
    memberId: uuid().notNull().references(() => members.id),
    /** Negative = a refund. */
    amount: money().notNull(),
    /** CASH | BKASH | NAGAD | ROCKET | BANK | OTHER */
    method: text().notNull(),
    note: text().notNull().default(''),
    status: text().notNull(),
    createdBy: uuid().notNull().references(() => members.id),
    createdAt: at().notNull().defaultNow(),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version), index().on(t.messId, t.day)],
);

export const duties = pgTable(
  'duties',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    day: integer().notNull(),
    memberId: uuid().notNull().references(() => members.id),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version), uniqueIndex().on(t.messId, t.day, t.memberId)],
);

export const periodResults = pgTable(
  'period_results',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    periodId: uuid().notNull().references(() => periods.id),
    memberId: uuid().notNull().references(() => members.id),
    mealUnits: bigint({ mode: 'number' }).notNull(),
    mealCost: money().notNull(),
    sharedCost: money().notNull(),
    personalCost: money().notNull(),
    credits: money().notNull(),
    carryIn: money().notNull(),
    balance: money().notNull(),
    ...synced(),
  },
  (t) => [index().on(t.messId, t.version), uniqueIndex().on(t.periodId, t.memberId)],
);

/** Append only. Who changed what, with the values before and after. */
export const activity = pgTable(
  'activity',
  {
    id: uuid().primaryKey(),
    messId: uuid().notNull().references(() => messes.id),
    /** Null = the server (for example the lock job). */
    actorMemberId: uuid().references(() => members.id),
    action: text().notNull(),
    entity: text().notNull(),
    entityId: text(),
    before: jsonb(),
    after: jsonb(),
    at: at().notNull().defaultNow(),
    version: version(),
  },
  (t) => [index().on(t.messId, t.version)],
);
