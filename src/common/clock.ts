import { Injectable } from '@nestjs/common';

/** The current time. Tests swap in a fixed clock instead of mocking Date. */
@Injectable()
export class Clock {
  now(): number {
    return Date.now();
  }
}
