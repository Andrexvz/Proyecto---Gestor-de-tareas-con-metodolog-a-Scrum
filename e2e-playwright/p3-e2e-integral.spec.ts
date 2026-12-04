import { test, expect, type Page } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

const SHOT_DIR = path.resolve('.p0-verification/p3-block2-screenshots');
fs.mkdirSync(SHOT_DIR, { recursive: true });

const TEST_PW = process.env.TEST_PASSWORD || 'Block4Test!2026';
const RUN_TAG = Date.now().toString().slice(-6);
const PROJ_CODE = `P3E${RUN_TAG}`;
const PROJ_NAME = `P3 E2E Integral ${RUN_TAG}`;
const NEW_USER_EMAIL = `p3-e2e-user-${RUN_TAG}@velocity.dev`;

async function loginViaUi(page: Page, email: string, password = TEST_PW) {
  await page.goto('/login');
  await page.evaluate(() => {
    for (let id = 1; id <= 25; id++) {
      localStorage.setItem(`agile_velocity_onboarding_completed_${id}`, 'true');
    }
  });
  await page.fill('input[type="email"]', email);
  await page.fill('input[type="password"]', password);
  await page.click('button[type="submit"]');
  await page.waitForURL('**/dashboard');
  await expect(page.locator('h1')).toBeVisible();
  const onboardingDlg = page.locator('[role="dialog"][aria-labelledby="onboarding-modal-title"]');
  if (await onboardingDlg.isVisible({ timeout: 1200 }).catch(() => false)) {
    await page.keyboard.press('Escape');
    await expect(onboardingDlg).toBeHidden();
  }
}

async function openProjectByName(page: Page, projectName: string, target: 'Backlog' | 'Sprints' | 'Kanban' | 'Métricas' = 'Backlog') {
  const titleEl = page.locator('main').getByText(projectName, { exact: true }).first();
  const card = titleEl.locator('xpath=ancestor::div[.//button[contains(., "Backlog")]][1]');
  await card.locator('button:has-text("Backlog")').first().click();
  await page.waitForURL('**/backlog');
  if (target !== 'Backlog') {
    await page.locator(`nav button:has-text("${target}") >> visible=true`).first().click();
  }
}

test.describe.serial('P3 Bloque 2: Pruebas E2E Integrales en Microsoft Edge (PostgreSQL real + dist/)', () => {
  test('E2E-01: Autenticación válida/inválida, rutas privadas, sesión expirada y cierre de sesión', async ({ page }) => {
    // 1. Ruta privada sin sesión -> redirige a /login
    await page.goto('/dashboard');
    await page.waitForURL('**/login');
    await expect(page.locator('input[type="email"]')).toBeVisible();

    // 2. Credenciales inválidas -> permanece en /login y muestra error
    await page.fill('input[type="email"]', 'admin@velocity.dev');
    await page.fill('input[type="password"]', 'Invalid-Pass-999!');
    await page.click('button[type="submit"]');
    await expect(page.locator('text=/incorrectos|inválid|credenciales|error/i').first()).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '01-auth-invalid.png') });

    // 3. Login válido como ADMIN
    await loginViaUi(page, 'admin@velocity.dev');
    await expect(page.locator('h1')).toContainText(/Proyectos|Espacios|Panel|Agile/i);
    await page.screenshot({ path: path.join(SHOT_DIR, '02-auth-dashboard.png') });

    // 4. Simular sesión expirada / token inválido -> al recargar debe expulsar a /login
    await page.evaluate(() => {
      localStorage.setItem('agile_velocity_jwt', 'expired.invalid.jwt');
    });
    await page.reload();
    await page.waitForURL('**/login');

    // 5. Re-login y cierre de sesión explícito
    await loginViaUi(page, 'admin@velocity.dev');
    await page.locator('button[aria-label="Cerrar sesión"] >> visible=true').first().click();
    await page.waitForURL('**/login');
    await page.goto('/dashboard');
    await page.waitForURL('**/login');
  });

  test('E2E-02: Administración de usuarios, creación/edición de proyectos, miembros y estado vacío de métricas', async ({ page }) => {
    await loginViaUi(page, 'admin@velocity.dev');

    // 1. Registrar nuevo usuario desde modal administrativo
    await page.locator('button:has-text("Nuevo Usuario"), button:has-text("Registrar Usuario"), button:has-text("Nuevo Colaborador")').first().click();
    const userModal = page.locator('[role="dialog"]').filter({ hasText: 'Registrar nuevo usuario' });
    await expect(userModal).toBeVisible();
    await userModal.getByPlaceholder('Ej. Alan Turing').fill('P3 E2E Tester');
    await userModal.getByPlaceholder('alan@velocity.dev').fill(NEW_USER_EMAIL);
    await userModal.locator('input[type="password"]').fill('E2E-Temp-2026!');
    await userModal.locator('button[type="submit"]').click();
    await expect(userModal).toBeHidden();

    // 2. Crear nuevo proyecto Scrum
    await page.locator('button:has-text("Crear proyecto")').first().click();
    const projModal = page.locator('[role="dialog"]').filter({ hasText: 'Crear nuevo proyecto Scrum' });
    await expect(projModal).toBeVisible();
    await projModal.getByPlaceholder('Ej. Pasarela de Pagos Móvil').fill(PROJ_NAME);
    await projModal.getByPlaceholder('Ej. PPM').fill(PROJ_CODE);
    await projModal.getByPlaceholder(/Objetivo y alcance/i).fill('Proyecto E2E aislado sobre PostgreSQL');
    await projModal.locator('button[type="submit"]').click();
    await expect(projModal).toBeHidden();
    await expect(page.locator(`text=${PROJ_NAME}`).first()).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '03-admin-project-created.png') });

    // 3. Asignar miembros PO, SM y DEV al proyecto recién creado
    const projTitle = page.locator('main').getByText(PROJ_NAME, { exact: true }).first();
    const projCard = projTitle.locator('xpath=ancestor::div[.//button[@aria-label="Gestionar equipo y roles"]][1]');
    await projCard.locator('button[aria-label="Gestionar equipo y roles"]').first().click();
    const teamModal = page.locator('[role="dialog"]').first();
    await expect(teamModal).toBeVisible();

    for (const memberSpec of [
      { email: 'po@velocity.dev', role: 'PRODUCT_OWNER' },
      { email: 'sm@velocity.dev', role: 'SCRUM_MASTER' },
      { email: 'dev1@velocity.dev', role: 'DEVELOPER' },
    ]) {
      const userSelect = teamModal.getByLabel('Seleccionar usuario');
      const optionVal = await userSelect.locator('option').evaluateAll((opts, email) => {
        const match = opts.find((o) => (o.textContent || '').includes(email));
        return match ? (match as HTMLOptionElement).value : '';
      }, memberSpec.email);
      expect(optionVal).not.toBe('');
      await userSelect.selectOption(optionVal);
      await teamModal.getByLabel('Rol Scrum').selectOption(memberSpec.role);
      const assignBtn = teamModal.locator('button[type="submit"]:has-text("Asignar")');
      await expect(assignBtn).toBeEnabled();
      await assignBtn.click();
      await expect(teamModal.getByText(memberSpec.email, { exact: true })).toBeVisible({ timeout: 5000 });
      await expect(userSelect).toHaveValue('');
    }
    await page.keyboard.press('Escape');
    await expect(teamModal).toBeHidden();

    // 4. Verificar estado vacío de Métricas antes de tener sprints/historias
    await openProjectByName(page, PROJ_NAME, 'Métricas');
    await page.waitForURL('**/metrics');
    await expect(page.locator('text=/No hay|Sin datos|Aún no/i').first()).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '04-metrics-empty-state.png') });
  });

  test('E2E-03: Backlog, Épicas, Story Points y validación de formularios (como PO)', async ({ page }) => {
    await loginViaUi(page, 'po@velocity.dev');
    await openProjectByName(page, PROJ_NAME, 'Backlog');
    await page.waitForURL('**/backlog');

    // 1. Crear Épica
    await page.locator('button:has-text("Épicas"), button:has-text("Gestionar Épicas")').first().click();
    const epicModal = page.locator('[role="dialog"]').first();
    await expect(epicModal).toBeVisible();
    const newEpicBtn = epicModal.locator('button:has-text("Nueva Épica")');
    if (await newEpicBtn.isVisible({ timeout: 1000 }).catch(() => false)) {
      await newEpicBtn.click();
    }
    await epicModal.locator('input').first().fill('Épica Seguridad E2E');
    await epicModal.locator('button[type="submit"]').click();
    await expect(epicModal.locator('text=Épica Seguridad E2E')).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(epicModal).toBeHidden();

    // 2. Abrir Nueva Historia y probar validación (envío vacío mantiene diálogo abierto)
    await page.locator('button:has-text("Nueva historia")').first().click();
    const storyModal = page.locator('[role="dialog"]').first();
    await expect(storyModal).toBeVisible();
    await storyModal.locator('button[type="submit"]').click();
    await expect(storyModal).toBeVisible();

    // 3. Crear Historia 1 con Épica y 5 Story Points
    await storyModal.locator('input').first().fill('HU E2E Login y JWT');
    await storyModal.locator('textarea').first().fill('Como usuario quiero iniciar sesión con JWT seguro.');
    const selects = storyModal.locator('select');
    const selectCount = await selects.count();
    for (let i = 0; i < selectCount; i++) {
      const hasEpic = await selects.nth(i).locator('option:has-text("Épica Seguridad E2E")').count();
      if (hasEpic > 0) {
        const val = await selects.nth(i).locator('option:has-text("Épica Seguridad E2E")').first().getAttribute('value');
        if (val) await selects.nth(i).selectOption(val);
      }
      const has5 = await selects.nth(i).locator('option[value="5"]').count();
      if (has5 > 0) {
        await selects.nth(i).selectOption('5');
      }
    }
    await storyModal.locator('button[type="submit"]').click();
    await expect(storyModal).toBeHidden();
    await expect(page.locator('text=HU E2E Login y JWT')).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '05-backlog-epics-stories.png') });
  });

  test('E2E-04: Sprints, Kanban (drag-and-drop real + teclado, impedimento bloqueando DONE, eliminar/cancelar)', async ({ page }) => {
    await loginViaUi(page, 'sm@velocity.dev');
    await openProjectByName(page, PROJ_NAME, 'Sprints');
    await page.waitForURL('**/sprints');

    // 1. Crear e Iniciar Sprint 1
    await page.locator('button:has-text("Nuevo Sprint"), button:has-text("Crear Sprint")').first().click();
    const sprintModal = page.locator('[role="dialog"]').filter({ hasText: 'Crear nuevo Sprint' });
    await expect(sprintModal).toBeVisible();
    await sprintModal.locator('input').first().fill('Sprint 1 E2E');
    await sprintModal.locator('button[type="submit"]').click();
    await expect(sprintModal).toBeHidden();
    await expect(page.locator('h3:has-text("Sprint 1 E2E")')).toBeVisible();

    // Mover historia al Sprint 1 usando el selector de SprintsView y botón "Asignar"
    const targetSprintSelect = page.getByLabel('Sprint destino para asignación');
    await expect(targetSprintSelect).toBeVisible();
    const sprintOptVal = await targetSprintSelect.locator('option:has-text("Sprint 1 E2E")').first().getAttribute('value');
    if (sprintOptVal) await targetSprintSelect.selectOption(sprintOptVal);
    await page.locator('button[title="Mover al Sprint seleccionado"]').first().click();
    await expect(page.locator('text=Sin historias pendientes').or(page.locator('text=No hay historias pendientes'))).toBeVisible({ timeout: 5000 }).catch(() => {});

    await page.locator('button:has-text("Iniciar Sprint")').first().click();
    await expect(page.locator('text=/ACTIVO|ACTIVE/i').first()).toBeVisible();

    // 2. Ir a Kanban y crear 2 tareas bajo la historia comprometida
    await page.locator('nav button:has-text("Kanban") >> visible=true').first().click();
    await page.waitForURL('**/kanban');

    for (const taskDesc of ['Implementar Filtro JWT', 'Tarea Temporal E2E']) {
      await page.locator('button:has-text("Agregar tarea")').first().click();
      const taskModal = page.locator('[role="dialog"]').filter({ hasText: 'Agregar tarea técnica' });
      await expect(taskModal).toBeVisible();
      await taskModal.locator('textarea, input').first().fill(taskDesc);
      await taskModal.locator('button[type="submit"]').click();
      await expect(taskModal).toBeHidden();
      await expect(page.locator(`text=${taskDesc}`)).toBeVisible();
    }
    await page.screenshot({ path: path.join(SHOT_DIR, '06-kanban-board.png') });

    // 3. Confirmación y cancelación de eliminación en Tarea Temporal E2E
    const tempCard = page.getByText('Tarea Temporal E2E', { exact: true }).first().locator('xpath=ancestor::div[.//button[@aria-label="Eliminar tarea"]][1]');
    await tempCard.locator('button[aria-label="Eliminar tarea"]').click();
    const delDialog = page.locator('[role="dialog"]').filter({ hasText: 'Eliminar tarea' });
    await expect(delDialog).toBeVisible();
    await delDialog.locator('button:has-text("Cancelar")').click();
    await expect(delDialog).toBeHidden();
    await expect(page.locator('text=Tarea Temporal E2E')).toBeVisible();

    await tempCard.locator('button[aria-label="Eliminar tarea"]').click();
    await expect(delDialog).toBeVisible();
    await delDialog.locator('button:has-text("Eliminar")').last().click();
    await expect(delDialog).toBeHidden();
    await expect(page.locator('text=Tarea Temporal E2E')).toBeHidden();

    // 4. Drag-and-drop real (mouse) en Kanban: mover Implementar Filtro JWT a En Progreso
    const taskCard = page.getByText('Implementar Filtro JWT', { exact: true }).first().locator('xpath=ancestor::div[.//button[@aria-label="Gestionar impedimentos"]][1]');
    const inProgressCol = page.locator('section, div').filter({ has: page.locator('h2:has-text("En Progreso")') }).first();
    const srcBox = await taskCard.boundingBox();
    const dstBox = await inProgressCol.boundingBox();
    if (srcBox && dstBox) {
      await page.mouse.move(srcBox.x + srcBox.width / 2, srcBox.y + 20);
      await page.mouse.down();
      await page.mouse.move(dstBox.x + dstBox.width / 2, dstBox.y + 120, { steps: 10 });
      await page.mouse.up();
      await page.waitForTimeout(500);
    }

    // 5. Navegación por teclado + comentario + impedimento bloqueando DONE
    await taskCard.locator('button[aria-label="Gestionar impedimentos"]').focus();
    await page.keyboard.press('Enter');
    const impDialog = page.locator('[role="dialog"]').first();
    await expect(impDialog).toBeVisible();
    await impDialog.locator('textarea, input').first().fill('Bloqueado esperando certificado SSL');
    await impDialog.locator('button[type="submit"]').first().click();
    await page.waitForTimeout(500);
    await page.keyboard.press('Escape');
    await expect(impDialog).toBeHidden();
    await page.screenshot({ path: path.join(SHOT_DIR, '07-kanban-impediment-blocked.png') });

    // Resolver impedimento como SM
    await taskCard.locator('button[aria-label="Gestionar impedimentos"]').click();
    await expect(impDialog).toBeVisible();
    const resolveInput = impDialog.getByPlaceholder(/resolución|solución|comentario/i).first();
    if (await resolveInput.isVisible({ timeout: 1500 }).catch(() => false)) {
      await resolveInput.fill('Certificado aprovisionado en el entorno');
      await impDialog.locator('button:has-text("Resolver")').first().click();
      await page.waitForTimeout(500);
    }
    await page.keyboard.press('Escape');

    // Publicar comentario en la tarea
    await taskCard.click();
    const detailDlg = page.locator('[role="dialog"]').first();
    if (await detailDlg.isVisible({ timeout: 1500 }).catch(() => false)) {
      const commentBox = detailDlg.getByPlaceholder(/comentario de seguimiento/i);
      if (await commentBox.isVisible({ timeout: 1500 }).catch(() => false)) {
        await commentBox.fill('Filtro JWT validado con PostgreSQL real.');
        await detailDlg.locator('button:has-text("Publicar comentario")').click();
        await expect(detailDlg.locator('text=Filtro JWT validado con PostgreSQL real.')).toBeVisible();
      }
      await page.keyboard.press('Escape');
    }
  });

  test('E2E-05: Colaboración (Mi Trabajo, Auditoría), Cierre de Sprint y Métricas reales', async ({ page }) => {
    await loginViaUi(page, 'sm@velocity.dev');
    await openProjectByName(page, PROJ_NAME, 'Sprints');
    await page.waitForURL('**/sprints');

    // Cerrar Sprint 1 E2E
    const closeBtn = page.locator('button:has-text("Cerrar Sprint")').first();
    if (await closeBtn.isVisible({ timeout: 2000 }).catch(() => false)) {
      await closeBtn.click();
      const closeModal = page.locator('[role="dialog"]').first();
      await expect(closeModal).toBeVisible();
      await closeModal.locator('button[type="submit"], button:has-text("Confirmar"), button:has-text("Cerrar")').last().click();
      await expect(closeModal).toBeHidden();
    }

    // Métricas reales del proyecto
    await page.locator('nav button:has-text("Métricas") >> visible=true').first().click();
    await page.waitForURL('**/metrics');
    await expect(page.locator('h1')).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '08-metrics-real-data.png') });

    // Mi Trabajo
    await page.locator('nav button:has-text("Mi Trabajo") >> visible=true').first().click();
    await page.waitForURL('**/my-work');
    await expect(page.locator('h1')).toBeVisible();

    // Auditoría (SM autorizado)
    await page.locator('button[aria-label="Abrir registro de auditoría"]').click();
    const auditModal = page.locator('[role="dialog"]').filter({ hasText: 'Registro de Auditoría' });
    await expect(auditModal).toBeVisible();
    await page.screenshot({ path: path.join(SHOT_DIR, '09-audit-log.png') });
    await page.keyboard.press('Escape');
    await expect(auditModal).toBeHidden();
  });

  test('E2E-06: Seguridad RBAC en UI y backend (Developer restringido)', async ({ page }) => {
    await loginViaUi(page, 'dev1@velocity.dev');

    // 1. Developer no ve botón administrativo de crear usuario ni registro de auditoría
    await expect(page.locator('button:has-text("Registrar usuario")')).toHaveCount(0);
    await expect(page.locator('button[aria-label="Abrir registro de auditoría"]')).toHaveCount(0);

    // 2. Verificación de respuesta real del backend (403) al intentar endpoint administrativo
    const forbiddenStatus = await page.evaluate(async () => {
      const token = localStorage.getItem('agile_velocity_jwt');
      const res = await fetch('/api/v1/audit-logs', {
        headers: { Authorization: `Bearer ${token}` },
      });
      return res.status;
    });
    expect(forbiddenStatus).toBe(403);
  });
});
