import { test, expect } from '@playwright/test';

// Synthetic token only. Disable traces so recovery credentials never enter artifacts.
test.use({ baseURL: 'http://127.0.0.1:4174', trace: 'off' });

test('email fragment fills reset form, clears URL and submits without credentials in URLs', async ({ page }) => {
  const token = 'a'.repeat(43);
  const requests: string[] = [];
  page.on('request', request => requests.push(request.url()));
  await page.route('**/api/v1/auth/reset-password', async route => {
    const body = route.request().postDataJSON();
    expect(body).toEqual({ token, newPassword: 'NewPassword!456' });
    await route.fulfill({ json: { message: 'Contraseña actualizada' } });
  });
  await page.goto('/login#reset-token=' + token);
  await expect(page.locator('#reset-token')).toHaveValue(token);
  await expect(page).toHaveURL('http://127.0.0.1:4174/login');
  await page.locator('#reset-newpassword').fill('NewPassword!456');
  await page.getByRole('button', { name: 'Actualizar contraseña' }).click();
  await expect(page.locator('#login-email')).toBeVisible();
  expect(requests.some(url => url.includes(token))).toBe(false);
});

test('invalid fragment is removed without enabling password reset', async ({ page }) => {
  await page.goto('/login#reset-token=invalid');
  await expect(page.locator('#login-email')).toBeVisible();
  await expect(page).toHaveURL('http://127.0.0.1:4174/login');
});

test('an existing browser session does not swallow the recovery link', async ({ page }) => {
  const user = { id: 42, email: 'fixture@example.test', fullName: 'Fixture', globalRole: 'USER' };
  await page.addInitScript(value => {
    localStorage.setItem('agile_velocity_jwt', 'synthetic-session');
    localStorage.setItem('agile_velocity_user', JSON.stringify(value));
  }, user);
  await page.route('**/api/v1/auth/me', route => route.fulfill({ json: { user } }));
  await page.goto('/login#reset-token=' + 'b'.repeat(43));
  await expect(page.locator('#reset-token')).toHaveValue('b'.repeat(43));
  await expect(page).toHaveURL('http://127.0.0.1:4174/login');
});
