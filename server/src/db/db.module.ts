import { Global, Inject, Injectable, Module, type OnApplicationShutdown } from '@nestjs/common';
import type pg from 'pg';
import { Config } from '../config.js';
import { type Db, makeDb, makePool } from './db.js';

export const DB = Symbol('DB');
export const PG_POOL = Symbol('PG_POOL');

/** Inject the database: `constructor(@InjectDb() private readonly db: Db)`. */
export const InjectDb = () => Inject(DB);

@Injectable()
class PoolCloser implements OnApplicationShutdown {
  constructor(@Inject(PG_POOL) private readonly pool: pg.Pool) {}
  async onApplicationShutdown(): Promise<void> {
    await this.pool.end();
  }
}

@Global()
@Module({
  providers: [
    { provide: PG_POOL, inject: [Config], useFactory: (config: Config) => makePool(config.databaseUrl) },
    { provide: DB, inject: [PG_POOL], useFactory: (pool: pg.Pool) => makeDb(pool) },
    PoolCloser,
  ],
  exports: [DB, PG_POOL],
})
export class DbModule {}
