import { describe, expect, it } from 'vitest';
import { formatDate, formatRelativeDay, startOfWeek, today } from './index';

const KYIV = { timeZone: 'Europe/Kyiv', locale: 'en' };
const UTC = { timeZone: 'UTC', locale: 'en' };
const LOS_ANGELES = { timeZone: 'America/Los_Angeles', locale: 'en' };

/**
 * The zone comes from the profile, not the device. Everything here is a case where using the
 * browser's own zone would give a different and wrong answer.
 */
describe('dates', () => {
  /**
   * The bug this prevents: `new Date('2026-09-03')` is midnight UTC, and shown in Los Angeles that
   * is the evening of the 2nd. Every date-only value would read a day early for half the world.
   */
  it('does not move a date-only value backwards in a western zone', () => {
    expect(formatDate('2026-09-03', LOS_ANGELES)).toBe('Sep 3, 2026');
    expect(formatDate('2026-09-03', KYIV)).toBe('Sep 3, 2026');
  });

  /**
   * docs/49 §7 item 11. A session started at 23:50 on a Sunday in Kyiv is 20:50 UTC on the same
   * Sunday, and Sunday closes an ISO week — so the week it belongs to is the one ending that day,
   * whichever zone the reader is in.
   */
  it('puts a late Sunday session in the week that is ending', () => {
    const lateSunday = '2026-09-06T23:50:00+03:00';
    expect(startOfWeek(lateSunday, 'Europe/Kyiv')).toBe('2026-08-31');
    expect(startOfWeek(lateSunday, 'UTC')).toBe('2026-08-31');
  });

  it('starts weeks on Monday', () => {
    expect(startOfWeek('2026-09-03', 'UTC')).toBe('2026-08-31');
    expect(startOfWeek('2026-08-31', 'UTC')).toBe('2026-08-31');
  });

  /**
   * Whole calendar days in the person's zone, not 24-hour periods. Two hours apart across midnight
   * is "yesterday" and "today"; a duration would call both of them today.
   */
  it('counts calendar days, not elapsed hours', () => {
    const now = new Date('2026-09-03T01:00:00Z');
    expect(formatRelativeDay('2026-09-02T23:00:00Z', UTC, now)).toBe('yesterday');
    expect(formatRelativeDay('2026-09-03T00:30:00Z', UTC, now)).toBe('today');
  });

  it('reads today in the person’s own zone', () => {
    // 22:30 UTC is already the next day in Kyiv.
    const evening = new Date('2026-09-03T22:30:00Z');
    expect(today('UTC', evening)).toBe('2026-09-03');
    expect(today('Europe/Kyiv', evening)).toBe('2026-09-04');
  });
});
