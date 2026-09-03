import { describe, expect, it } from 'vitest';
import { DICTIONARY_BY_LANGUAGE, ENGLISH, STRING_KEYS } from './strings';
import { resolveLanguage, translate, LANGUAGES } from './index';

describe('the dictionaries', () => {
  /**
   * A key in a translation that English does not define is a string nothing can ever show: it was
   * either renamed or deleted, and the translation was not. TypeScript catches this at the type
   * level; the test catches it for anybody reading a failing suite rather than a compiler.
   */
  it('define no key English does not', () => {
    for (const language of LANGUAGES) {
      const orphans = Object.keys(DICTIONARY_BY_LANGUAGE[language]).filter(
        (key) => !(key in ENGLISH),
      );
      expect(orphans, `${language} has keys English does not`).toEqual([]);
    }
  });

  /** A missing translation must fall back to English, never to the raw key. */
  it('fall back to English rather than showing a key', () => {
    for (const key of STRING_KEYS) {
      for (const language of LANGUAGES) {
        expect(translate(language, key)).not.toBe(key);
      }
    }
  });

  it('interpolate placeholders', () => {
    expect(translate('en', 'home.signedInAs', { email: 'a@b.co' })).toBe('Signed in as a@b.co');
    expect(translate('ru', 'validation.passwordTooShort', { min: 12 })).toContain('12');
  });

  /** An unsupplied placeholder is left visible rather than printed as "undefined". */
  it('leave an unknown placeholder alone', () => {
    expect(translate('en', 'home.signedInAs', {})).toBe('Signed in as {email}');
  });
});

describe('language negotiation', () => {
  it('matches on the base tag', () => {
    expect(resolveLanguage(['ru-UA', 'en-GB'])).toBe('ru');
    expect(resolveLanguage(['en-US'])).toBe('en');
  });

  it('falls back to English for a language we do not have', () => {
    expect(resolveLanguage(['ja', 'ko'])).toBe('en');
    expect(resolveLanguage([])).toBe('en');
  });
});
