import { readdirSync, readFileSync } from 'node:fs';

const root = new URL('../../shared/fixtures/', import.meta.url);

export function fixture<T>(path: string): T {
  return JSON.parse(readFileSync(new URL(path, root), 'utf8')) as T;
}

export function fixtureFiles(dir: string): string[] {
  return readdirSync(new URL(`${dir}/`, root))
    .filter((f) => f.endsWith('.json'))
    .sort()
    .map((f) => `${dir}/${f}`);
}
