/**
 * Every string the interface shows, in one place per language.
 *
 * docs/24 §24.4 item 8 asks for this from the first screen, and the reason is arithmetic: adding a
 * second language later means opening every file that ever wrote a word. The wrapper is cheap now
 * and unaffordable in a year.
 *
 * Deliberately not a library. A dictionary and a lookup is the whole feature at this size, and
 * docs/24 §24.8 asks not to add a dependency for one job. When plurals and dates inside sentences
 * arrive, that is the moment to reconsider — not before.
 */

export const LANGUAGES = ['en', 'ru'] as const;
export type Language = (typeof LANGUAGES)[number];

/** The dictionary shape. English is the source of truth; every other language must match it. */
const en = {
  'app.name': 'Fitness',
  'app.loading': 'Loading',

  'nav.home': 'Home',
  'nav.signOut': 'Sign out',

  'auth.signIn.title': 'Sign in',
  'auth.signIn.submit': 'Sign in',
  'auth.signIn.noAccount': 'No account yet?',
  'auth.signUp.title': 'Create an account',
  'auth.signUp.submit': 'Create account',
  'auth.signUp.haveAccount': 'Already have an account?',
  'auth.signUp.done.title': 'Check your email',
  'auth.signUp.done.body':
    'We sent a confirmation link to {email}. The link is valid for 24 hours.',
  'auth.forgot.title': 'Reset your password',
  'auth.forgot.submit': 'Send reset link',
  'auth.forgot.done':
    'If that address has an account, a reset link is on its way. Check your email.',
  'auth.reset.title': 'Choose a new password',
  'auth.reset.submit': 'Save password',
  'auth.reset.done': 'Your password has been changed. Sign in with the new one.',
  'auth.verify.title': 'Confirming your address',
  'auth.verify.done': 'Your address is confirmed. You can sign in.',
  'auth.verify.failed': 'That confirmation link is no longer valid. Ask for a new one.',
  'auth.field.email': 'Email',
  'auth.field.password': 'Password',
  'auth.field.newPassword': 'New password',
  'auth.field.confirmPassword': 'Repeat password',
  'auth.link.forgot': 'Forgot your password?',
  'auth.link.signIn': 'Sign in',
  'auth.link.signUp': 'Create one',
  'auth.emailUnverified.title': 'Confirm your email address',
  'auth.emailUnverified.body':
    'Most of the application stays closed until the address is confirmed. Check your inbox, or send the link again.',
  'auth.emailUnverified.resend': 'Send the link again',
  'auth.emailUnverified.resent': 'Sent. Check your inbox.',

  'home.title': 'Home',
  'home.empty': 'Nothing here yet. The screens arrive one step at a time.',
  'home.signedInAs': 'Signed in as {email}',

  'validation.email': 'Enter a valid email address',
  'validation.required': 'This field is required',
  'validation.passwordTooShort': 'At least {min} characters',
  'validation.passwordsDiffer': 'The two passwords are different',

  'error.title': 'Something went wrong',
  'error.retry': 'Try again',
  'error.offline': 'No connection. The last thing you did has not been sent yet.',
  'error.unexpected': 'Something went wrong on our side. Try again in a moment.',
  'error.notFound.title': 'Not found',
  'error.notFound.body': 'There is nothing at this address.',

  'pwa.updateReady': 'A new version is ready.',
  'pwa.reload': 'Reload',
} as const;

export type StringKey = keyof typeof en;

/**
 * Russian. Keys missing here fall back to English rather than showing the key — a half-translated
 * screen is usable and `auth.signIn.title` is not.
 */
const ru: Partial<Record<StringKey, string>> = {
  'app.loading': 'Загрузка',

  'nav.home': 'Главная',
  'nav.signOut': 'Выйти',

  'auth.signIn.title': 'Вход',
  'auth.signIn.submit': 'Войти',
  'auth.signIn.noAccount': 'Ещё нет аккаунта?',
  'auth.signUp.title': 'Регистрация',
  'auth.signUp.submit': 'Создать аккаунт',
  'auth.signUp.haveAccount': 'Уже есть аккаунт?',
  'auth.signUp.done.title': 'Проверьте почту',
  'auth.signUp.done.body': 'Ссылка для подтверждения отправлена на {email}. Она действует сутки.',
  'auth.forgot.title': 'Восстановление пароля',
  'auth.forgot.submit': 'Отправить ссылку',
  'auth.forgot.done': 'Если аккаунт с таким адресом есть, ссылка уже в пути. Проверьте почту.',
  'auth.reset.title': 'Новый пароль',
  'auth.reset.submit': 'Сохранить пароль',
  'auth.reset.done': 'Пароль изменён. Войдите с новым.',
  'auth.verify.title': 'Подтверждаем адрес',
  'auth.verify.done': 'Адрес подтверждён. Можно входить.',
  'auth.verify.failed': 'Эта ссылка больше не действует. Запросите новую.',
  'auth.field.email': 'Почта',
  'auth.field.password': 'Пароль',
  'auth.field.newPassword': 'Новый пароль',
  'auth.field.confirmPassword': 'Повторите пароль',
  'auth.link.forgot': 'Забыли пароль?',
  'auth.link.signIn': 'Войти',
  'auth.link.signUp': 'Создать',
  'auth.emailUnverified.title': 'Подтвердите адрес почты',
  'auth.emailUnverified.body':
    'Пока адрес не подтверждён, почти всё приложение закрыто. Проверьте почту или отправьте ссылку ещё раз.',
  'auth.emailUnverified.resend': 'Отправить ссылку ещё раз',
  'auth.emailUnverified.resent': 'Отправлено. Проверьте почту.',

  'home.title': 'Главная',
  'home.empty': 'Пока пусто. Экраны появляются по одному на шаг.',
  'home.signedInAs': 'Вы вошли как {email}',

  'validation.email': 'Введите корректный адрес почты',
  'validation.required': 'Обязательное поле',
  'validation.passwordTooShort': 'Не короче {min} символов',
  'validation.passwordsDiffer': 'Пароли не совпадают',

  'error.title': 'Что-то пошло не так',
  'error.retry': 'Повторить',
  'error.offline': 'Нет связи. Последнее действие ещё не отправлено.',
  'error.unexpected': 'Ошибка на нашей стороне. Попробуйте через минуту.',
  'error.notFound.title': 'Не найдено',
  'error.notFound.body': 'По этому адресу ничего нет.',

  'pwa.updateReady': 'Готова новая версия.',
  'pwa.reload': 'Обновить',
};

const DICTIONARIES: Record<Language, Partial<Record<StringKey, string>>> = { en, ru };

/** Values interpolated into a string, as `{name}`. */
export type Placeholders = Readonly<Record<string, string | number>>;

export function translate(language: Language, key: StringKey, placeholders?: Placeholders): string {
  const template = DICTIONARIES[language][key] ?? en[key];
  if (placeholders === undefined) {
    return template;
  }
  return template.replace(/\{(\w+)\}/g, (whole, name: string) =>
    name in placeholders ? String(placeholders[name]) : whole,
  );
}

/** The best supported match for what the browser asks for, English when there is none. */
export function resolveLanguage(requested: readonly string[]): Language {
  for (const tag of requested) {
    const base = tag.toLowerCase().split('-')[0];
    const match = LANGUAGES.find((language) => language === base);
    if (match !== undefined) {
      return match;
    }
  }
  return 'en';
}

/** Every key English defines. Used by the test that keeps the dictionaries honest. */
export const STRING_KEYS = Object.keys(en) as readonly StringKey[];
export const ENGLISH = en;
export const DICTIONARY_BY_LANGUAGE = DICTIONARIES;
