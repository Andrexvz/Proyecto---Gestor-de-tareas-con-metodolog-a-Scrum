import { test, expect } from '@playwright/test';

function makeMockJwt(role: string) {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({ sub: 'test@example.com', role, exp: Math.floor(Date.now() / 1000) + 3600 })
  ).toString('base64url');
  return `${header}.${payload}.mocksignature`;
}

async function loginWithMock(
  page: import('@playwright/test').Page,
  globalRole: 'ADMIN' | 'USER',
  projects: Array<{ id: number; code: string; name: string; myRole: string }>
) {
  const role = globalRole === 'ADMIN' ? 'ROLE_ADMINISTRADOR' : 'ROLE_USER';
  const jwt = makeMockJwt(role);
  await page.addInitScript(() => {
    localStorage.setItem('agile_velocity_onboarding_completed_1', 'true');
  });

  await page.route('**/api/**', async (route) => {
    const url = route.request().url();
    if (url.includes('/auth/login')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          token: jwt,
          user: { id: 1, email: 'test@example.com', fullName: 'Test User', role, globalRole },
        }),
      });
    }
    if (url.includes('/auth/me')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          user: { id: 1, email: 'test@example.com', fullName: 'Test User', role, globalRole },
        }),
      });
    }
    if (url.includes('/projects/')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ id: 1, code: 'P1', name: 'P1', description: '', sprints: [], stories: [], epics: [], impediments: [], members: [] }),
      });
    }
    if (url.includes('/projects')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(
          projects.map((p) => ({
            ...p,
            description: 'Eval',
            activeSprint: null,
            stories: [],
            sprints: [],
            epics: [],
            impediments: [],
            members: [],
            totalStories: 0,
            completedStories: 0,
            totalPoints: 0,
            completedPoints: 0,
          }))
        ),
      });
    }
    return route.fulfill({ status: 200, contentType: 'application/json', body: '[]' });
  });

  await page.goto('/');
  await page.fill('input[type="email"]', 'test@example.com');
  await page.fill('input[type="password"]', 'TestPass!2026');
  await page.click('button[type="submit"]');
  await page.waitForURL('**/dashboard');
}

test.describe('Dashboard role perspective restrictions', () => {
  test('Admin sees all 4 perspectives', async ({ page }) => {
    await loginWithMock(page, 'ADMIN', []);
    const options = await page.getByTestId('dashboard-perspective-select').locator('option').allTextContents();
    expect(options.some((t) => t.includes('Administrador'))).toBe(true);
    expect(options.some((t) => t.includes('Product Owner'))).toBe(true);
    expect(options.some((t) => t.includes('Scrum Master'))).toBe(true);
    expect(options.some((t) => t.includes('Developer'))).toBe(true);
  });

  test('Standard user with 0 projects sees Vista General and no role selector', async ({ page }) => {
    await loginWithMock(page, 'USER', []);
    await expect(page.getByTestId('dashboard-effective-role')).toContainText('Vista General');
    await expect(page.getByTestId('dashboard-perspective-general')).toBeVisible();
    await expect(page.getByTestId('dashboard-perspective-select')).toHaveCount(0);
  });

  test('Multi-project standard user sees only their real project roles (PO + Dev)', async ({ page }) => {
    await loginWithMock(page, 'USER', [
      { id: 1, code: 'P1', name: 'Proj 1', myRole: 'PRODUCT_OWNER' },
      { id: 2, code: 'P2', name: 'Proj 2', myRole: 'DEVELOPER' },
    ]);
    const select = page.getByTestId('dashboard-perspective-select');
    const values = await select.locator('option').evaluateAll((opts) => opts.map((o) => (o as HTMLOptionElement).value));
    expect(values).toEqual(['AUTO', 'PRODUCT_OWNER', 'DEVELOPER']);
  });

  test('Individual roles (PO, SM, Dev) see only their own perspective and cannot see Admin controls even if localStorage is tampered', async ({ page }) => {
    for (const r of ['PRODUCT_OWNER', 'SCRUM_MASTER', 'DEVELOPER'] as const) {
      await page.unrouteAll({ behavior: 'ignoreErrors' });
      await page.goto('/');
      await page.evaluate(() => localStorage.clear());
      await loginWithMock(page, 'USER', [{ id: 1, code: 'P1', name: 'Proj 1', myRole: r }]);
      const select = page.getByTestId('dashboard-perspective-select');
      const values = await select.locator('option').evaluateAll((opts) => opts.map((o) => (o as HTMLOptionElement).value));
      expect(values).toEqual(['AUTO', r]);

      // Tamper localStorage to ADMIN and reload -> /auth/me resets to USER
      await page.evaluate(() => {
        const u = JSON.parse(localStorage.getItem('agile_velocity_user') || '{}');
        u.globalRole = 'ADMIN';
        localStorage.setItem('agile_velocity_user', JSON.stringify(u));
      });
      await page.reload();
      await page.waitForURL('**/dashboard');
      await expect(page.getByRole('button', { name: /Registrar usuario/i })).toHaveCount(0);
      await expect(page.getByRole('button', { name: /Crear proyecto/i })).toHaveCount(0);
    }
  });
});
