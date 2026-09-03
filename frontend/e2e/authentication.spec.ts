import { expect, test } from '@playwright/test';

/**
 * Registration, sign-in, reload and sign-out, in a real browser against a real server.
 *
 * The reload is the assertion that matters. docs/24 §24.8 forbids keeping a token in storage, so a
 * refresh of the page starts with nothing — and the session has to come back from the `HttpOnly`
 * cookie alone, through the dev proxy, or the ban is unaffordable rather than merely strict. No
 * unit test can check that: jsdom has no cookie jar the server ever sees.
 */

const PASSWORD = 'a-very-long-password-1';

function newAddress(): string {
  return `e2e-${Date.now()}-${Math.floor(Math.random() * 1000)}@fitness.test`;
}

test('a person can register, sign in, reload and sign out', async ({ page }) => {
  const email = newAddress();

  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();

  await page.goto('/sign-up');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Create account' }).click();
  // Registration issues no tokens: the account exists and a confirmation link is on its way.
  await expect(page.getByText('Check your email')).toBeVisible();

  await page.goto('/sign-in');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();

  // docs/02 §2.5: inside, and told why most of it is closed.
  await expect(page.getByText('Confirm your email address')).toBeVisible();

  await page.reload();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();
  expect(await page.evaluate(() => localStorage.length)).toBe(0);
  expect(await page.evaluate(() => sessionStorage.length)).toBe(0);

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();

  // The cookie is gone with the session: a reload must not walk back in.
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
});

test('the refresh token is never visible to script', async ({ page }) => {
  const email = newAddress();

  await page.goto('/sign-up');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText('Check your email')).toBeVisible();

  await page.goto('/sign-in');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();

  // The whole point of HttpOnly: one successful injection must not walk away with thirty days of
  // session. `document.cookie` sees nothing, and neither would an attacker's script.
  expect(await page.evaluate(() => document.cookie)).not.toContain('fitness_refresh_token');
});
