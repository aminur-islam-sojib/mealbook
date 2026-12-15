// Writes shared/fixtures/random/random-200.json: 200 seeded random months with the answers
// from the TypeScript rules. The Kotlin tests must get the same answers.
// Run: npm run fixtures:random   (only when the hisab rules change on purpose)
import { writeFileSync } from 'node:fs';
import { mealMath } from '../src/rules/meal-math.js';
import { randomMonth, Rng } from './random-month.js';

const SEED = 20261214;
const COUNT = 200;
const r = new Rng(SEED);
const cases: string[] = [];
for (let i = 0; i < COUNT; i++) {
  const input = randomMonth(r);
  cases.push(JSON.stringify({ name: `random-${i + 1}`, input, expected: mealMath(input) }));
}
const out = new URL('../../shared/fixtures/random/random-200.json', import.meta.url);
const body =
  `{"description":"${COUNT} seeded random months (seed ${SEED}); answers from the TypeScript rules.",` +
  `"seed":${SEED},\n"cases":[\n${cases.join(',\n')}\n]}\n`;
writeFileSync(out, body);
console.log(`wrote ${COUNT} cases to ${out.pathname}`);
