/**
 * The one place kilograms become pounds and centimetres become inches.
 *
 * docs/24 §24.4 item 9 is blunt about this: **no conversion may live anywhere else.** The reason
 * is not tidiness. The server stores kilograms and centimetres and nothing else (docs/31 §23), so
 * every screen that shows a weight has to convert, and a second implementation means two rounding
 * rules. A person whose bodyweight reads 180.4 lb on one screen and 180.5 lb on another stops
 * trusting the numbers, and they are right to.
 *
 * The eslint config forbids importing anything in this folder except through its index, so a copy
 * of `* 2.20462` somewhere else is a lint failure rather than a bug found in a year.
 */

export const WEIGHT_UNITS = ['KG', 'LB'] as const;
export const LENGTH_UNITS = ['CM', 'IN'] as const;

export type WeightUnit = (typeof WEIGHT_UNITS)[number];
export type LengthUnit = (typeof LENGTH_UNITS)[number];

const POUNDS_PER_KILOGRAM = 2.20462262185;
const INCHES_PER_CENTIMETRE = 0.393700787402;

/**
 * How many decimals each unit is shown with.
 *
 * A gym plate is 1.25 kg, so a tenth is the smallest difference worth displaying; in pounds the
 * same step is about a quarter, so a tenth again. Lengths are whole units — nobody measures their
 * height to a tenth of an inch.
 */
const WEIGHT_DECIMALS = 1;
const LENGTH_DECIMALS = 0;

/** Server value (kilograms) to what the person reads. */
export function weightFromKg(kilograms: number, unit: WeightUnit): number {
  return round(unit === 'KG' ? kilograms : kilograms * POUNDS_PER_KILOGRAM, WEIGHT_DECIMALS);
}

/**
 * What the person typed to the value the server stores.
 *
 * Deliberately **not** rounded. Rounding on the way in throws away what they typed, and a value
 * that survives a round trip only by luck is a value that drifts every time the screen is opened.
 */
export function weightToKg(value: number, unit: WeightUnit): number {
  return unit === 'KG' ? value : value / POUNDS_PER_KILOGRAM;
}

export function lengthFromCm(centimetres: number, unit: LengthUnit): number {
  return round(unit === 'CM' ? centimetres : centimetres * INCHES_PER_CENTIMETRE, LENGTH_DECIMALS);
}

export function lengthToCm(value: number, unit: LengthUnit): number {
  return unit === 'CM' ? value : value / INCHES_PER_CENTIMETRE;
}

/**
 * Half away from zero, not JavaScript's half-up.
 *
 * `Math.round(-0.5)` is `-0`, which is a different rule for negative numbers than for positive
 * ones. Weight deltas are the one place this shows: a trend of -0.05 kg would round to 0.0 while
 * +0.05 rounds to 0.1, and the trainer reading the two would see a bias that is not in the data.
 */
function round(value: number, decimals: number): number {
  const factor = 10 ** decimals;
  const scaled = value * factor;
  const rounded = scaled < 0 ? -Math.round(-scaled) : Math.round(scaled);
  return rounded / factor;
}
