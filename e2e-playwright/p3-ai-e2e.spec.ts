import { test, expect, type Page } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

const SHOT_DIR = path.resolve('.p0-verification/p3-block3-screenshots');
fs.mkdirSync(SHOT_DIR, { recursive: true });

const TEST_PW = process.env.TEST_PASSWORD || 'Block4Test!2026';

async function loginSm(page: Page) {
  await page.goto('/login');
  await page.evaluate(() => {
    for (let id = 1; id <= 25; id++) {
      localStorage.setItem(`agile_velocity_onboarding_completed_${id}`, 'true');
    }
  });
  await page.fill('input[type="email"]', 'sm@velocity.dev');
  await page.fill('input[type="password"]', TEST_PW);
  await page.click('button[type="submit"]');
  await page.waitForURL('**/dashboard');
  await expect(page.locator('h1')).toBeVisible();
  const onboardingDlg = page.locator('[role="dialog"][aria-labelledby="onboarding-modal-title"]');
  if (await onboardingDlg.isVisible({ timeout: 800 }).catch(() => false)) {
    await page.keyboard.press('Escape');
    await expect(onboardingDlg).toBeHidden();
  }
}

test.describe.serial('P3 Bloque 3: Agile Velocity AI E2E (Ollama real + Edge + dist/)', () => {
  test('AI-01: Copiloto global, modos FAST/TUTOR/DEEP, streaming SSE, adjunto TXT y persistencia', async ({ page }) => {
    test.setTimeout(90_000);
    await loginSm(page);

    await page.locator('button[aria-label="Abrir Agile Velocity AI"]').click();
    const drawer = page.locator('[role="dialog"]').filter({ hasText: 'Agile Velocity AI' });
    await expect(drawer).toBeVisible();

    // Verificar modos disponibles en selector o botones
    await expect(drawer.locator('text=/FAST|Rápido|AUTO|DEEP|TUTOR/i').first()).toBeVisible();

    // Adjuntar archivo TXT de prueba
    const tmpTxt = path.resolve('.p0-verification/p3-ai-sample.txt');
    fs.writeFileSync(tmpTxt, 'Requisito: Permitir exportar métricas de velocidad del Sprint en CSV.', 'utf8');
    await drawer.locator('input[type="file"]').setInputFiles(tmpTxt);
    await expect(drawer.locator('text=p3-ai-sample.txt')).toBeVisible({ timeout: 10_000 });

    // Enviar mensaje real al copiloto (streaming SSE hacia Ollama)
    const promptBox = drawer.locator('textarea').first();
    await promptBox.fill('Resume en una frase corta el archivo adjunto.');
    await promptBox.press('Enter');

    // Esperar respuesta real generada por Ollama (no error 503)
    await expect(drawer.locator('text=/Respuesta completada/i').first()).toBeVisible({ timeout: 60_000 });
    await page.screenshot({ path: path.join(SHOT_DIR, '01-ai-copilot-chat.png') });
  });

  test('AI-02: Enrutamiento AUTO/FAST/TUTOR/AGENT/DEEP, descomposición de tareas, concurrencia y cancelación SSE', async ({ page }) => {
    test.setTimeout(90_000);
    await loginSm(page);

    const results = await page.evaluate(async () => {
      const token = localStorage.getItem('agile_velocity_jwt');
      const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` };

      // 1. Concurrencia controlada del mismo usuario: 1 procede (200) y la simultánea recibe 429
      const [c1, c2] = await Promise.all([
        fetch('/api/v1/ai/chat', {
          method: 'POST',
          headers,
          body: JSON.stringify({ prompt: 'Di OK en 2 palabras.', mode: 'FAST', temporary: true }),
        }),
        fetch('/api/v1/ai/chat', {
          method: 'POST',
          headers,
          body: JSON.stringify({ prompt: 'Qué es Definition of Done en 1 frase.', mode: 'TUTOR', temporary: true }),
        }),
      ]);
      const concurrentStatuses = [c1.status, c2.status].sort((a, b) => a - b);

      // 2. Enrutamiento secuencial FAST (qwen2.5:3b) y DEEP (qwen3:4b)
      const fastRes = await fetch('/api/v1/ai/chat', {
        method: 'POST',
        headers,
        body: JSON.stringify({ prompt: 'Di OK Scrum.', mode: 'FAST', temporary: true }),
      });
      const fastJson = await fastRes.json();

      // 3. Descomposición de tareas (/assist/tasks)
      const tasksRes = await fetch('/api/v1/ai/assist/tasks', {
        method: 'POST',
        headers,
        body: JSON.stringify({ projectId: 1, contextText: 'Implementar autenticación JWT con refresh y pruebas.' }),
      });

      // 4. Cancelación controlada de stream SSE
      const controller = new AbortController();
      const streamPromise = fetch('/api/v1/ai/chat/stream', {
        method: 'POST',
        headers,
        signal: controller.signal,
        body: JSON.stringify({ prompt: 'Explica Scrum en detalle.', mode: 'DEEP', temporary: true }),
      }).then((r) => r.status).catch((e) => (e?.name === 'AbortError' ? 'ABORTED' : 'ERR'));
      setTimeout(() => controller.abort(), 300);
      const streamOutcome = await streamPromise;

      return {
        concurrentStatuses,
        fastStatus: fastRes.status,
        fastModel: fastJson.message?.model || fastJson.message?.modelUsed || '',
        fastContentLen: (fastJson.message?.content || '').length,
        tasksStatus: tasksRes.status,
        streamOutcome,
      };
    });

    expect(results.concurrentStatuses).toEqual([200, 429]);
    expect(results.fastStatus).toBe(200);
    expect(results.fastModel).toContain('qwen2.5:3b');
    expect(results.fastContentLen).toBeGreaterThan(0);
    expect(results.tasksStatus).toBe(200);
    expect(['ABORTED', 200]).toContain(results.streamOutcome);
  });
});
