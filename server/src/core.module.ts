import { Global, Module } from '@nestjs/common';
import { Config } from './config.js';
import { Clock } from './common/clock.js';

/** Settings and the clock, available everywhere (tests replace both). */
@Global()
@Module({
  providers: [{ provide: Config, useFactory: () => Config.fromEnv(process.env) }, Clock],
  exports: [Config, Clock],
})
export class CoreModule {}
