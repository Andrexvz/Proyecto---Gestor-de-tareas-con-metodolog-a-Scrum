// Real browser acceptance only. No mocks, API keys, stored sessions or traces.
// Sign in manually in the temporary Edge window; never supply credentials here.
import { chromium } from '@playwright/test';
import { mkdir, writeFile } from 'node:fs/promises';
import { randomUUID } from 'node:crypto';

const frontend = 'https://agile-velocity-frontend.onrender.com';
const backend = 'https://agile-velocity-backend.onrender.com';
const directory = new URL('../.p0-verification/gemini-production/', import.meta.url);
const report = { timestampUtc: new Date().toISOString(), frontend, backend, checks: [], status: 'INCOMPLETE' };
let browser;
try {
  browser = await chromium.launch({ channel: 'msedge', headless: false });
  const context = await browser.newContext(); // Memory only; no persistent browser profile.
  const page = await context.newPage();
  await page.goto(frontend, { waitUntil: 'domcontentloaded', timeout: 90000 });
  console.log('Inicia sesion manualmente en Edge. No compartas credenciales. Espera maxima: 10 minutos.');
  await page.getByRole('button', { name: 'Abrir Agile Velocity AI', exact: true }).waitFor({ timeout: 600000 });
  await page.getByRole('button', { name: 'Abrir Agile Velocity AI', exact: true }).click();
  const drawer = page.getByRole('dialog', { name: 'Agile Velocity AI Copiloto' });
  await drawer.getByRole('button', { name: 'Guardado', exact: true }).click();
  for (const [mode, label] of [['FAST', 'Rápido'], ['AUTO', 'Auto'], ['DEEP', 'Profundo'], ['AGENT', 'Agente'], ['TUTOR', 'Tutor'], ['DOCUMENTS', 'Documentos']]) {
    await drawer.getByRole('button', { name: label, exact: true }).click();
    const marker = `AV_OK_${randomUUID().replaceAll('-', '')}`;
    await drawer.getByRole('textbox', { name: 'Mensaje para Agile Velocity AI' }).fill(
      `Explica Scrum en una frase breve y termina con ${marker}. No propongas ni ejecutes acciones. Es una prueba de conectividad.`);
    const responsePromise = page.waitForResponse(response => response.url() === `${backend}/api/v1/ai/chat/stream`
      && response.request().method() === 'POST', { timeout: 90000 });
    await drawer.getByRole('button', { name: 'Enviar mensaje', exact: true }).click();
    const response = await responsePromise;
    const raw = await response.text();
    const events = raw.split(/\r?\n/).filter(line => line.startsWith('data:'))
      .map(line => JSON.parse(line.slice(5).trim()));
    const meta = events.find(event => event.type === 'meta');
    const done = events.find(event => event.type === 'done');
    const deltas = events.filter(event => event.type === 'delta');
    const answer = done?.message?.content ?? '';
    const check = {
      mode, httpStatus: response.status(), deltaEvents: deltas.length,
      providerMatched: meta?.provider === 'gemini', modelMatched: meta?.model === 'gemini-3.5-flash-lite',
      markerMatched: answer.includes(marker), completed: Boolean(done),
      noError: !events.some(event => event.type === 'error'),
      uncached: done?.metrics?.cached === false && done?.metrics?.deterministic === false,
      visibleInAssistantBubble: false,
    };
    if (check.markerMatched) {
      const assistant = drawer.locator('div.items-start').filter({ has: page.getByRole('button', { name: 'Copiar respuesta', exact: true }) }).last();
      await assistant.getByText(marker, { exact: false }).waitFor({ timeout: 10000 });
      check.visibleInAssistantBubble = true;
    }
    report.checks.push(check);
    check.passed = check.httpStatus === 200 && check.deltaEvents > 0 && check.providerMatched && check.modelMatched
      && check.markerMatched && check.completed && check.noError && check.uncached && check.visibleInAssistantBubble;
    console.log(`${mode}: ${check.passed ? 'PASS' : 'FAIL'} (sin datos privados)`);
    if (!check.passed) throw new Error('Acceptance check failed');
  }
  report.status = 'PRODUCTION_AI_RESPONSE_VERIFIED';
} catch {
  report.status = 'FAILED_OR_INCOMPLETE';
  console.log('Verificacion incompleta o fallida. Consulta el informe sanitizado.');
  process.exitCode = 1;
} finally {
  await mkdir(directory, { recursive: true });
  await writeFile(new URL('report.json', directory), JSON.stringify(report, null, 2));
  await browser?.close();
}
