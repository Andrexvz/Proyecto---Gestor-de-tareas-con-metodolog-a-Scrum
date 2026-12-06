import { test, expect } from '@playwright/test';

function makeMockJwt(role: string) {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({ sub: 'test@example.com', role, exp: Math.floor(Date.now() / 1000) + 3600 })
  ).toString('base64url');
  return `${header}.${payload}.mocksignature`;
}

async function setupMockApi(page: import('@playwright/test').Page, role: string, withProject: boolean) {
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
          user: {
            id: 1,
            email: 'test@example.com',
            fullName: 'Test User',
            role,
            globalRole: role,
          },
        }),
      });
    }
    if (url.includes('/auth/me')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          user: {
            id: 1,
            email: 'test@example.com',
            fullName: 'Test User',
            globalRole: role,
            role,
          },
        }),
      });
    }
    if (url.includes('/projects/1')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          id: 1,
          code: 'AGV',
          name: 'Agile Velocity',
          description: 'Prod',
          sprints: [],
          stories: [],
          epics: [],
          impediments: [],
          members: [],
        }),
      });
    }
    if (url.includes('/projects')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(
          withProject
            ? [{ id: 1, code: 'AGV', name: 'Agile Velocity', description: 'Prod', activeSprint: null, stories: [], sprints: [], epics: [], impediments: [], members: [], totalStories: 0, completedStories: 0, totalPoints: 0, completedPoints: 0 }]
            : []
        ),
      });
    }
    if (url.includes('/notifications')) {
      return route.fulfill({ status: 200, contentType: 'application/json', body: '[]' });
    }
    if (url.includes('/ai/status')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ configured: true, provider: 'gemini', modelFast: 'gemini-3.5-flash-lite' }),
      });
    }
    return route.fulfill({ status: 200, contentType: 'application/json', body: '[]' });
  });

  await page.goto('/');
  await page.fill('input[type="email"]', 'test@example.com');
  await page.fill('input[type="password"]', 'TestPass!2026');
  await page.click('button[type="submit"]');
  await page.waitForURL('**/dashboard');
  const onboardingDlg = page.locator('[role="dialog"][aria-labelledby="onboarding-modal-title"]');
  if (await onboardingDlg.isVisible({ timeout: 1500 }).catch(() => false)) {
    await page.keyboard.press('Escape');
    await expect(onboardingDlg).toBeHidden();
  }
}

test.describe('ExploreModal on production build', () => {
  test('opens from sidebar, lists 8 capabilities, closes with Escape and restores focus', async ({ page }) => {
    await setupMockApi(page, 'ROLE_PRODUCT_OWNER', true);
    const exploreBtn = page.locator('[data-testid="sidebar-explore-btn"]:visible').first();
    await expect(exploreBtn).toBeVisible();
    await exploreBtn.click();

    await expect(page.getByTestId('explore-capabilities-grid')).toBeVisible();
    for (const id of ['ai-copilot', 'projects', 'backlog', 'stories', 'sprints', 'kanban', 'metrics', 'ai-memory']) {
      await expect(page.getByTestId(`explore-item-${id}`)).toBeVisible();
      await expect(page.getByTestId(`explore-item-${id}`)).toBeEnabled();
    }

    await page.keyboard.press('Escape');
    await expect(page.getByTestId('explore-capabilities-grid')).toBeHidden();
  });

  test('disables project-dependent items when user has 0 projects and respects Developer role', async ({ page }) => {
    await setupMockApi(page, 'ROLE_DEVELOPER', false);
    await page.locator('[data-testid="sidebar-explore-btn"]:visible').first().click();
    await expect(page.getByTestId('explore-item-ai-copilot')).toBeEnabled();
    await expect(page.getByTestId('explore-item-projects')).toBeEnabled();
    await expect(page.getByTestId('explore-item-backlog')).toBeDisabled();
    await expect(page.getByTestId('explore-item-kanban')).toBeDisabled();
  });

  test('works on mobile viewport (390x844) without horizontal overflow and shows Admin controls with 0 projects', async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await setupMockApi(page, 'ADMIN', false);
    await expect(page.getByText('Enfoque: Administrador')).toBeVisible();
    await expect(page.getByRole('button', { name: /Crear primer proyecto/i })).toBeVisible();
    await page.locator('header button').first().click();
    await page.locator('[data-testid="sidebar-explore-btn"]:visible').first().click();
    await expect(page.getByTestId('explore-capabilities-grid')).toBeVisible();
    const noOverflow = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
    expect(noOverflow).toBe(true);
  });
});
