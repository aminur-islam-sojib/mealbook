import type { NestExpressApplication } from '@nestjs/platform-express';
import helmet from 'helmet';
import { Config } from './config.js';

/** Settings shared by the real server (main.ts) and the e2e tests. */
export function setupApp(app: NestExpressApplication): void {
  const config = app.get(Config);
  app.use(helmet());
  app.set('trust proxy', config.trustProxy);
  // 200 ops with notes fit well inside this.
  app.useBodyParser('json', { limit: '512kb' });
}
