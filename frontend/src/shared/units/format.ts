import type { LengthUnit, WeightUnit } from './units';
import { lengthFromCm, weightFromKg } from './units';

/**
 * Weights and lengths as text, in the reader's locale and their chosen unit.
 *
 * Separate from the conversion itself because formatting needs a locale and conversion does not:
 * a chart axis wants the number, a label wants "82.5 kg", and the German reader wants "82,5 kg".
 */

export interface UnitPreferences {
  readonly weightUnit: WeightUnit;
  readonly lengthUnit: LengthUnit;
}

const WEIGHT_SUFFIX: Record<WeightUnit, string> = { KG: 'kg', LB: 'lb' };
const LENGTH_SUFFIX: Record<LengthUnit, string> = { CM: 'cm', IN: 'in' };

export function formatWeightFromKg(
  kilograms: number,
  preferences: UnitPreferences,
  locale: string,
): string {
  const shown = weightFromKg(kilograms, preferences.weightUnit);
  return `${decimal(shown, locale, 1)} ${WEIGHT_SUFFIX[preferences.weightUnit]}`;
}

export function formatLengthFromCm(
  centimetres: number,
  preferences: UnitPreferences,
  locale: string,
): string {
  const shown = lengthFromCm(centimetres, preferences.lengthUnit);
  return `${decimal(shown, locale, 0)} ${LENGTH_SUFFIX[preferences.lengthUnit]}`;
}

/**
 * A signed change, with the sign always shown.
 *
 * "+1.2 kg" and "-1.2 kg" read as movement; "1.2 kg" reads as a measurement. The weight trend on
 * the trainer's client card is the difference, not the weight, and the sign is the whole point.
 */
export function formatWeightDeltaFromKg(
  kilograms: number,
  preferences: UnitPreferences,
  locale: string,
): string {
  const shown = weightFromKg(kilograms, preferences.weightUnit);
  const sign = shown > 0 ? '+' : '';
  return `${sign}${decimal(shown, locale, 1)} ${WEIGHT_SUFFIX[preferences.weightUnit]}`;
}

function decimal(value: number, locale: string, maximumFractionDigits: number): string {
  return new Intl.NumberFormat(locale, {
    maximumFractionDigits,
    minimumFractionDigits: 0,
  }).format(value);
}
