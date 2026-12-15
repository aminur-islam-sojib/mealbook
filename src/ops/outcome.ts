import type { Skip } from './op-schemas.js';

/** What a handler gives back when the op is applied: the newest version it wrote. */
export interface Outcome {
  version: number;
  skipped?: Skip[];
}
