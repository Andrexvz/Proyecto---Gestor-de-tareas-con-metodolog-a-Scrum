import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';
import fs from 'node:fs';
import path from 'node:path';

const SHOT_DIR = path.resolve('.p0-verification/p2-block4-screenshots');
fs.mkdirSync(SHOT_DIR, { recursive: true });

const TEST_PW = process.env.TEST_PASSWORD || 'Block4Test!2026';

async function loginAsSm(page: import('@playwright/test').Page) {
  await page.goto('/login');
  await page.evaluate(() => {
    localStorage.setItem('agile_velocity_onboarding_completed_2', 'true');
  });
  await page.fill('input[type="email"]', 'sm@velocity.dev');
  await page.fill('input[type="password"]', TEST_PW);
  await page.click('button[type="submit"]');
  await page.waitForURL('**/dashboard');
  await page.waitForSelector('h1');
  const onboardingDlg = page.locator('[role="dialog"][aria-labelledby="onboarding-modal-title"]');
  if (await onboardingDlg.isVisible({ timeout: 1000 }).catch(() => false)) {
    await page.keyboard.press('Escape');
    await expect(onboardingDlg).toBeHidden();
  }
}

test.describe('P2 Block 4: Real Edge UX, Responsive & axe-core Accessibility', () => {
  test('1. Responsive 5 viewports (360x800, 390x844, 768x1024, 1366x768, 1920x1080) & mobile menu', async ({ page }) => {
    const viewports = [
      { width: 360, height: 800, name: '360x800' },
      { width: 390, height: 844, name: '390x844' },
      { width: 768, height: 1024, name: '768x1024' },
      { width: 1366, height: 768, name: '1366x768' },
      { width: 1920, height: 1080, name: '1920x1080' },
    ];

    await page.setViewportSize({ width: 360, height: 800 });
    await page.goto('/login');
    await expect(page.locator('input[type="email"]')).toBeVisible();
    const loginNoOverflow = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
    expect(loginNoOverflow).toBe(true);
    await page.screenshot({ path: path.join(SHOT_DIR, '01-login-360x800.png'), fullPage: false });

    await loginAsSm(page);

    // Open project CBA into Backlog
    await page.locator('button:has-text("Backlog")').first().click();
    await page.waitForURL('**/backlog');

    const routes = [
      { label: 'Proyectos', urlPart: '/dashboard' },
      { label: 'Backlog', urlPart: '/backlog' },
      { label: 'Sprints', urlPart: '/sprints' },
      { label: 'Kanban', urlPart: '/kanban' },
      { label: 'Métricas', urlPart: '/metrics' },
      { label: 'Mi Trabajo', urlPart: '/my-work' },
    ];

    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      // Navigate to Dashboard first, then open CBA for project routes
      await page.goto('/dashboard');
      await expect(page.locator('h1')).toBeVisible();
      const dashOk = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
      expect(dashOk, `Dashboard overflow at ${vp.name}`).toBe(true);

      if (vp.width < 768) {
        // Test mobile sidebar open and close
        const menuBtn = page.locator('button[aria-label="Abrir navegación móvil"]');
        if (await menuBtn.isVisible().catch(() => false)) {
          await menuBtn.click();
          await expect(page.locator('button[aria-label="Cerrar menú"]')).toBeVisible();
          await page.locator('button[aria-label="Cerrar menú"]').click();
        }
      }

      // Open project CBA
      await page.locator('button:has-text("Backlog") >> visible=true').first().click();
      await page.waitForURL('**/backlog');

      for (const r of routes.slice(1)) {
        if (vp.width < 768) {
          const menuBtn = page.locator('button[aria-label="Abrir navegación móvil"]');
          if (await menuBtn.isVisible().catch(() => false)) {
            await menuBtn.click();
          }
        }
        await page.locator(`nav button:has-text("${r.label}") >> visible=true`).first().click();
        await page.waitForURL(`**${r.urlPart}`);
        await page.waitForTimeout(250);
        const ok = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
        expect(ok, `Horizontal overflow on ${r.label} at ${vp.name}`).toBe(true);
      }

      if (vp.name === '360x800' || vp.name === '1366x768') {
        await page.screenshot({ path: path.join(SHOT_DIR, `02-mywork-${vp.name}.png`), fullPage: false });
      }
    }
  });

  test('2. Keyboard, Focus Trap, Focus Restoration, Escape, Kanban Delete Cancel, Light/Dark & Reduced Motion', async ({ page }) => {
    await page.setViewportSize({ width: 1366, height: 768 });
    await loginAsSm(page);

    // 1. CommandPalette focus trap + Escape + focus restoration
    const cmdTrigger = page.locator('button[title="Abrir paleta de comandos"]');
    await cmdTrigger.focus();
    await cmdTrigger.click();
    const cmdDialog = page.locator('[role="dialog"][aria-label="Paleta de Comandos de Agile Velocity"]');
    await expect(cmdDialog).toBeVisible();
    for (let i = 0; i < 6; i++) {
      await page.keyboard.press('Tab');
      const inside = await page.evaluate(() => {
        const dlg = document.querySelector('[role="dialog"]');
        return !!dlg && dlg.contains(document.activeElement);
      });
      expect(inside, 'Focus escaped CommandPalette on Tab').toBe(true);
    }
    await page.keyboard.press('Escape');
    await expect(cmdDialog).toBeHidden();
    await page.waitForTimeout(100);
    const restoredToCmd = await page.evaluate(() => document.activeElement?.getAttribute('title') === 'Abrir paleta de comandos');
    expect(restoredToCmd).toBe(true);

    // 2. ThemeModal: switch to Light mode & Reduced Motion + Escape
    await page.locator('button[aria-label="Abrir personalización y tema visual"]').click();
    const themeDlg = page.locator('[role="dialog"]');
    await expect(themeDlg).toBeVisible();
    await themeDlg.locator('button:has-text("Claro")').click();
    await themeDlg.locator('button:has-text("Reducido")').click();
    expect(await page.getAttribute('html', 'data-theme')).toBe('light');
    expect(await page.getAttribute('html', 'data-reduced-motion')).toBe('true');
    await page.screenshot({ path: path.join(SHOT_DIR, '03-light-theme-modal-1366x768.png') });
    await page.keyboard.press('Escape');
    await expect(themeDlg).toBeHidden();

    // 3. AuditLogModal at 360x800
    await page.setViewportSize({ width: 360, height: 800 });
    await page.locator('button[aria-label="Abrir registro de auditoría"]').click();
    await expect(page.locator('[role="dialog"]')).toBeVisible();
    await page.waitForTimeout(400);
    const auditOk = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
    expect(auditOk).toBe(true);
    await page.screenshot({ path: path.join(SHOT_DIR, '04-audit-modal-light-360x800.png') });
    await page.keyboard.press('Escape');

    // 4. Open project CBA -> Kanban: Delete confirmation + cancel + AiCopilotDrawer
    await page.setViewportSize({ width: 1366, height: 768 });
    await page.locator('button:has-text("Backlog")').first().click();
    await page.waitForURL('**/backlog');

    // Open AiCopilotDrawer
    await page.locator('button[aria-label="Abrir Agile Velocity AI"]').click();
    const aiDrawer = page.locator('[role="dialog"][aria-modal="true"][aria-label="Agile Velocity AI Copiloto"]');
    await expect(aiDrawer).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '05-ai-drawer-light-1366x768.png') });
    await page.keyboard.press('Escape');
    await expect(aiDrawer).toBeHidden();

    // Navigate to Kanban and verify delete confirmation + cancel
    await page.locator('nav button:has-text("Kanban")').first().click();
    await page.waitForURL('**/kanban');
    await page.waitForTimeout(400);
    const deleteBtns = page.locator('button[aria-label="Eliminar tarea"]');
    const countBefore = await deleteBtns.count();
    if (countBefore > 0) {
      await deleteBtns.first().click();
      const confirmDlg = page.locator('[role="dialog"]:has-text("Confirmar eliminación de tarea")');
      await expect(confirmDlg).toBeVisible();
      await page.screenshot({ path: path.join(SHOT_DIR, '06-kanban-delete-confirm.png') });
      await page.keyboard.press('Escape');
      await expect(confirmDlg).toBeHidden();
      expect(await deleteBtns.count()).toBe(countBefore);
    }

    // 5. Metrics keyboard navigation
    await page.locator('nav button:has-text("Métricas")').first().click();
    await page.waitForURL('**/metrics');
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(SHOT_DIR, '07-metrics-light-1366x768.png') });
  });

  test('3. axe-core automated accessibility audit (dark & light modes)', async ({ page }) => {
    const summarize = (violations: any[]) =>
      violations.map((v) => ({
        id: v.id,
        impact: v.impact,
        nodes: v.nodes.length,
        sample: v.nodes.slice(0, 2).map((n: any) => ({ target: n.target, summary: n.failureSummary })),
      }));

    await page.setViewportSize({ width: 1366, height: 768 });
    await page.goto('/login');
    const loginAxe = await new AxeBuilder({ page }).analyze();
    console.log('AXE_LOGIN_DARK:', JSON.stringify(summarize(loginAxe.violations)));

    await loginAsSm(page);
    const dashAxe = await new AxeBuilder({ page }).analyze();
    console.log('AXE_DASHBOARD_DARK:', JSON.stringify(summarize(dashAxe.violations)));

    await page.locator('button:has-text("Backlog")').first().click();
    await page.waitForURL('**/backlog');
    for (const [name, navLabel] of [['BACKLOG', 'Backlog'], ['SPRINTS', 'Sprints'], ['KANBAN', 'Kanban'], ['METRICS', 'Métricas'], ['MYWORK', 'Mi Trabajo']]) {
      await page.locator(`nav button:has-text("${navLabel}")`).first().click();
      await page.waitForTimeout(400);
      const res = await new AxeBuilder({ page }).analyze();
      console.log(`AXE_${name}_DARK:`, JSON.stringify(summarize(res.violations)));
    }

    // Switch to Light mode and audit Dashboard + Metrics
    await page.locator('button[aria-label="Abrir personalización y tema visual"]').click();
    await page.locator('[role="dialog"] button:has-text("Claro")').click();
    await page.keyboard.press('Escape');
    await page.locator('nav button:has-text("Proyectos")').first().click();
    await page.waitForURL('**/dashboard');
    await page.waitForTimeout(400);
    const dashLightAxe = await new AxeBuilder({ page }).analyze();
    console.log('AXE_DASHBOARD_LIGHT:', JSON.stringify(summarize(dashLightAxe.violations)));

    expect(loginAxe.violations.filter(v => v.impact === 'critical')).toHaveLength(0);
  });
});
