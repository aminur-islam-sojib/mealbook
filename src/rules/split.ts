/**
 * Splits `total` paisa between weights so the parts add up exactly to `total`.
 *
 * Largest remainder: every part first gets floor(total * w / W); the paisa left over go
 * one each to the parts with the biggest remainders, ties going to the earlier index.
 * Callers sort members by id first, so the same input always gives the same split.
 * Must give exactly what Split.kt gives (checked by shared/fixtures).
 */
export function split(total: number, weights: readonly number[]): number[] {
  if (!Number.isSafeInteger(total) || total < 0) throw new RangeError(`bad total ${total}`);
  for (const w of weights) {
    if (!Number.isSafeInteger(w) || w < 0) throw new RangeError(`bad weight ${w}`);
  }
  if (total === 0) return weights.map(() => 0);
  const sum = weights.reduce((a, b) => a + b, 0);
  if (sum === 0) throw new RangeError('cannot split money over zero weight');

  const t = BigInt(total);
  const W = BigInt(sum);
  const parts: number[] = [];
  const rems: bigint[] = [];
  let given = 0;
  for (const w of weights) {
    const p = t * BigInt(w);
    const q = Number(p / W);
    parts.push(q);
    rems.push(p % W);
    given += q;
  }
  let left = total - given;
  const order = weights
    .map((_, i) => i)
    .sort((a, b) => {
      const ra = rems[a]!;
      const rb = rems[b]!;
      if (ra !== rb) return ra > rb ? -1 : 1;
      return a - b;
    });
  for (const i of order) {
    if (left === 0) break;
    parts[i]! += 1;
    left -= 1;
  }
  return parts;
}
