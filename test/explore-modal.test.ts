import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();

test('AppShell wires both expanded and compact Explore buttons to onOpenExploreModal', () => {
  const appShell = fs.readFileSync(path.join(root, 'src/components/AppShell.tsx'), 'utf8');
  assert.match(appShell, /onOpenExploreModal\?: \(\) => void;/);
  assert.match(appShell, /data-testid="sidebar-explore-btn"/);
  assert.match(appShell, /data-testid="sidebar-explore-compact-btn"/);
  assert.match(appShell, /if \(onOpenExploreModal\) onOpenExploreModal\(\);/);
});

test('App lazy-loads ExploreModal and passes RBAC and navigation handlers', () => {
  const app = fs.readFileSync(path.join(root, 'src/App.tsx'), 'utf8');
  assert.match(app, /const ExploreModal = lazy\(\(\) => import\('\.\/components\/ExploreModal'\)/);
  assert.match(app, /onOpenExploreModal=\{\(\) => setExploreModalOpen\(true\)\}/);
  assert.match(app, /<ExploreModal/);
  assert.match(app, /userRole=\{user\?\.globalRole\}/);
});

test('ExploreModal exposes all 8 real capabilities with role-based permissions and no fake billing', () => {
  const modal = fs.readFileSync(path.join(root, 'src/components/ExploreModal.tsx'), 'utf8');
  const expectedIds = [
    'ai-copilot',
    'projects',
    'backlog',
    'stories',
    'sprints',
    'kanban',
    'metrics',
    'ai-memory',
  ];
  for (const id of expectedIds) {
    assert.ok(modal.includes(`id: '${id}'`), `Missing capability ${id}`);
  }
  assert.match(modal, /ROLE_ADMINISTRADOR/);
  assert.match(modal, /ROLE_PRODUCT_OWNER/);
  assert.match(modal, /ROLE_SCRUM_MASTER/);
  assert.match(modal, /ROLE_DEVELOPER/);
  assert.doesNotMatch(modal, /stripe|checkout|suscripci[oó]n|tarjeta|pago/i);
});
