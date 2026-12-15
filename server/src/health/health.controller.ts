import { Controller, Get } from '@nestjs/common';
import { Clock } from '../common/clock.js';
import { dhakaDay } from '../rules/cutoff.js';

export interface Health {
  ok: true;
  time: string;
  dhakaToday: number;
}

@Controller('health')
export class HealthController {
  constructor(private readonly clock: Clock) {}

  @Get()
  get(): Health {
    const now = this.clock.now();
    return { ok: true, time: new Date(now).toISOString(), dhakaToday: dhakaDay(now) };
  }
}
