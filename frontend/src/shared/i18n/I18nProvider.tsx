import { createContext, useContext, useMemo, type ReactNode } from 'react';
import type { DateTimePreferences } from '@/shared/datetime';
import type { UnitPreferences } from '@/shared/units';
import {
  resolveLanguage,
  translate,
  type Language,
  type Placeholders,
  type StringKey,
} from './strings';

/**
 * Language, timezone and units, together, because every screen needs all three and they come from
 * the same place: the person's settings.
 *
 * Before sign-in — and before the settings have loaded — the values come from the browser. That is
 * the right default for a login form and the wrong one for a training week, which is why the
 * provider takes them as a prop rather than reading the browser deep inside a component.
 */

export interface Localisation extends DateTimePreferences, UnitPreferences {
  readonly language: Language;
}

interface I18nValue extends Localisation {
  readonly t: (key: StringKey, placeholders?: Placeholders) => string;
}

const I18nContext = createContext<I18nValue | null>(null);

export function browserDefaults(): Localisation {
  const language = resolveLanguage(navigator.languages ?? [navigator.language]);
  return {
    language,
    locale: language,
    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    weightUnit: 'KG',
    lengthUnit: 'CM',
  };
}

export function I18nProvider({
  value,
  children,
}: {
  value: Localisation;
  children: ReactNode;
}): React.JSX.Element {
  const contextValue = useMemo<I18nValue>(
    () => ({
      ...value,
      t: (key, placeholders) => translate(value.language, key, placeholders),
    }),
    [value],
  );
  return <I18nContext.Provider value={contextValue}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nValue {
  const value = useContext(I18nContext);
  if (value === null) {
    throw new Error('useI18n must be used inside an I18nProvider');
  }
  return value;
}

/** The common case: just the translate function. */
export function useTranslate(): I18nValue['t'] {
  return useI18n().t;
}
