// Meal type presets (PRD F3.1). Weights in hundredths; cutoffs in Dhaka time.

export const PRESETS = ['THREE_MEALS', 'TWO_MEALS', 'RAMADAN'] as const;
export type Preset = (typeof PRESETS)[number];
export type Lang = 'en' | 'bn';

export interface MealTypePreset {
  name: Record<Lang, string>;
  weight: number;
  cutoffDayOffset: number;
  cutoffMinute: number;
}

const BREAKFAST: MealTypePreset = { name: { en: 'Breakfast', bn: 'সকাল' }, weight: 50, cutoffDayOffset: -1, cutoffMinute: 22 * 60 };
const LUNCH: MealTypePreset = { name: { en: 'Lunch', bn: 'দুপুর' }, weight: 100, cutoffDayOffset: 0, cutoffMinute: 9 * 60 };
const DINNER: MealTypePreset = { name: { en: 'Dinner', bn: 'রাত' }, weight: 100, cutoffDayOffset: 0, cutoffMinute: 16 * 60 };
const SEHRI: MealTypePreset = { name: { en: 'Sehri', bn: 'সেহরি' }, weight: 100, cutoffDayOffset: -1, cutoffMinute: 22 * 60 };
const IFTAR: MealTypePreset = { name: { en: 'Iftar', bn: 'ইফতার' }, weight: 50, cutoffDayOffset: 0, cutoffMinute: 14 * 60 };

export const PRESET_TYPES: Record<Preset, readonly MealTypePreset[]> = {
  THREE_MEALS: [BREAKFAST, LUNCH, DINNER],
  TWO_MEALS: [LUNCH, DINNER],
  RAMADAN: [SEHRI, IFTAR, DINNER],
};
