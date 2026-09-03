import { describe, expect, it } from 'vitest';
import {
  formatWeightDeltaFromKg,
  formatWeightFromKg,
  lengthFromCm,
  lengthToCm,
  weightFromKg,
  weightToKg,
} from './index';

/**
 * docs/24 §24.4 item 9 puts every conversion in one file. These tests are what makes that worth
 * anything: they pin the rounding, so a second implementation elsewhere would have to reproduce
 * them exactly — and the point of the rule is that nobody should have to.
 */
describe('weights', () => {
  it('leaves kilograms alone', () => {
    expect(weightFromKg(82.5, 'KG')).toBe(82.5);
    expect(weightToKg(82.5, 'KG')).toBe(82.5);
  });

  it('converts to pounds', () => {
    expect(weightFromKg(100, 'LB')).toBeCloseTo(220.5, 1);
    expect(weightToKg(220.5, 'LB')).toBeCloseTo(100, 1);
  });

  /**
   * The invariant that protects the person: <strong>what they read never changes on its own.</strong>
   *
   * A stored 100 kg is shown as 220.5 lb, and saving that back stores 100.017 kg — seventeen grams,
   * the cost of a tenth of a pound being coarser than a tenth of a kilogram. That is unavoidable
   * while the server stores kilograms and the person edits pounds. What must not happen is a value
   * that walks: open, save, open, save, and the number creeping every time. It does not, because
   * the second conversion lands on the same displayed value as the first.
   */
  it('shows the same number however many times it is saved and reopened', () => {
    for (let grams = 30_000; grams <= 200_000; grams += 137) {
      const shown = weightFromKg(grams / 1000, 'LB');
      const afterSaving = weightFromKg(weightToKg(shown, 'LB'), 'LB');
      expect(afterSaving, `${grams / 1000} kg drifted on screen`).toBe(shown);
    }
  });

  /** Ten saves in a row move it once, by less than the screen can show, and then never again. */
  it('settles after the first round trip', () => {
    let kilograms = weightToKg(weightFromKg(82.4, 'LB'), 'LB');
    const settled = kilograms;
    for (let index = 0; index < 10; index += 1) {
      kilograms = weightToKg(weightFromKg(kilograms, 'LB'), 'LB');
    }
    expect(kilograms).toBe(settled);
  });

  /**
   * Half away from zero, not JavaScript's half-up. `Math.round(-0.05 * 10) / 10` is `-0`, so a
   * weight trend of -0.05 would show as 0.0 while +0.05 shows as 0.1 — a bias in the direction the
   * trainer is reading for.
   */
  it('rounds negatives the same way it rounds positives', () => {
    expect(weightFromKg(0.05, 'KG')).toBe(0.1);
    expect(weightFromKg(-0.05, 'KG')).toBe(-0.1);
  });
});

describe('lengths', () => {
  it('converts centimetres to inches and back', () => {
    expect(lengthFromCm(180, 'IN')).toBe(71);
    expect(lengthToCm(71, 'IN')).toBeCloseTo(180.3, 1);
    expect(lengthFromCm(180, 'CM')).toBe(180);
  });
});

describe('formatting', () => {
  const kilograms = { weightUnit: 'KG', lengthUnit: 'CM' } as const;

  it('writes the unit the person chose', () => {
    expect(formatWeightFromKg(82.5, kilograms, 'en')).toBe('82.5 kg');
    expect(formatWeightFromKg(100, { weightUnit: 'LB', lengthUnit: 'IN' }, 'en')).toBe('220.5 lb');
  });

  it('uses the locale separator', () => {
    expect(formatWeightFromKg(82.5, kilograms, 'de')).toBe('82,5 kg');
  });

  /** A change reads as a change only with its sign. */
  it('always signs a delta', () => {
    expect(formatWeightDeltaFromKg(1.5, kilograms, 'en')).toBe('+1.5 kg');
    expect(formatWeightDeltaFromKg(-1.5, kilograms, 'en')).toBe('-1.5 kg');
  });
});
