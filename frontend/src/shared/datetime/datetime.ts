/**
 * The one place an instant becomes text.
 *
 * docs/24 §24.4 item 10: one layer, honouring the timezone from the profile. The rule reads like
 * tidiness and is not. The server sends instants in UTC and every screen shows them; the browser's
 * own zone is the one the device happens to be in, which is the wrong answer for two people who
 * are both looking at the same training week from different countries. A trainer in Lisbon reading
 * their client's Monday must see the client's Monday.
 *
 * So the zone is a parameter, never `undefined`, and it comes from the profile the person set.
 *
 * There is no date library here on purpose. `Intl` does the formatting, the platform does the
 * arithmetic, and docs/24 §24.8 asks not to pull a dependency in for one job.
 */

/** An ISO instant as the server sends it: `2026-09-03T16:29:20.827Z`. */
export type Instant = string;

/** An ISO local date as the server sends it: `2026-09-03`. */
export type IsoDate = string;

/**
 * Either of the two, for the functions that accept both.
 *
 * The three aliases are all `string`, so none of them catches a mistake at compile time — they are
 * here to say which form a parameter expects, which the type system of a JSON API cannot. Writing
 * `Instant | IsoDate` would say the same thing and lint as a duplicated union, so the union has a
 * name instead.
 */
export type InstantOrDate = string;

export interface DateTimePreferences {
  /** IANA zone from the profile, e.g. `Europe/Kyiv`. */
  readonly timeZone: string;
  /** BCP 47 tag from the profile, e.g. `uk`. */
  readonly locale: string;
}

export function formatDate(value: InstantOrDate, preferences: DateTimePreferences): string {
  return format(value, preferences, { dateStyle: 'medium' });
}

export function formatDateTime(value: Instant, preferences: DateTimePreferences): string {
  return format(value, preferences, { dateStyle: 'medium', timeStyle: 'short' });
}

export function formatTime(value: Instant, preferences: DateTimePreferences): string {
  return format(value, preferences, { timeStyle: 'short' });
}

/** "3 – 9 Sept", the label above a training week. */
export function formatDateRange(
  from: IsoDate,
  to: IsoDate,
  preferences: DateTimePreferences,
): string {
  const formatter = new Intl.DateTimeFormat(preferences.locale, {
    timeZone: preferences.timeZone,
    day: 'numeric',
    month: 'short',
  });
  return formatter.formatRange(atNoonUtc(from), atNoonUtc(to));
}

/**
 * "yesterday", "3 days ago" — for how long ago somebody last trained.
 *
 * Counts whole days **in the person's own zone**, not 24-hour periods. A session at 23:00 and one
 * at 01:00 the next morning are two hours apart and are still "yesterday" and "today"; a duration
 * in hours would call them both today and the client list would be quietly wrong at night.
 */
export function formatRelativeDay(
  value: InstantOrDate,
  preferences: DateTimePreferences,
  now: Date = new Date(),
): string {
  const days = calendarDaysBetween(now, new Date(value), preferences.timeZone);
  const formatter = new Intl.RelativeTimeFormat(preferences.locale, { numeric: 'auto' });
  return formatter.format(-days, 'day');
}

/** The Monday of the week a date falls in, in the person's zone. ISO weeks start on Monday. */
export function startOfWeek(value: InstantOrDate, timeZone: string): IsoDate {
  const parts = zonedParts(new Date(value), timeZone);
  const weekday = new Date(Date.UTC(parts.year, parts.month - 1, parts.day)).getUTCDay();
  const backToMonday = weekday === 0 ? 6 : weekday - 1;
  const monday = new Date(Date.UTC(parts.year, parts.month - 1, parts.day - backToMonday));
  return monday.toISOString().slice(0, 10);
}

/** Today's date in the person's zone, as the server writes dates. */
export function today(timeZone: string, now: Date = new Date()): IsoDate {
  const parts = zonedParts(now, timeZone);
  return `${pad(parts.year, 4)}-${pad(parts.month, 2)}-${pad(parts.day, 2)}`;
}

function format(
  value: string,
  preferences: DateTimePreferences,
  options: Intl.DateTimeFormatOptions,
): string {
  const instant = isDateOnly(value) ? atNoonUtc(value) : new Date(value);
  return new Intl.DateTimeFormat(preferences.locale, {
    timeZone: preferences.timeZone,
    ...options,
  }).format(instant);
}

/**
 * A date with no time is anchored at noon UTC rather than midnight.
 *
 * `2026-09-03` parsed as midnight UTC and then shown in `America/Los_Angeles` is the evening of
 * the 2nd — the date moves backwards by a day for everybody west of Greenwich. Noon is far enough
 * from both edges that no real zone crosses it.
 */
function atNoonUtc(date: IsoDate): Date {
  return new Date(`${date}T12:00:00.000Z`);
}

function isDateOnly(value: string): boolean {
  return /^\d{4}-\d{2}-\d{2}$/.test(value);
}

function calendarDaysBetween(from: Date, to: Date, timeZone: string): number {
  const a = midnightUtcOfZonedDay(from, timeZone);
  const b = midnightUtcOfZonedDay(to, timeZone);
  return Math.round((a - b) / 86_400_000);
}

function midnightUtcOfZonedDay(instant: Date, timeZone: string): number {
  const parts = zonedParts(instant, timeZone);
  return Date.UTC(parts.year, parts.month - 1, parts.day);
}

interface ZonedParts {
  readonly year: number;
  readonly month: number;
  readonly day: number;
}

function zonedParts(instant: Date, timeZone: string): ZonedParts {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(instant);
  const read = (type: Intl.DateTimeFormatPartTypes): number =>
    Number(parts.find((part) => part.type === type)?.value ?? '0');
  return { year: read('year'), month: read('month'), day: read('day') };
}

function pad(value: number, width: number): string {
  return String(value).padStart(width, '0');
}
