import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { AuditLogModal } from '../src/components/AuditLogModal.tsx';
import { ToastProvider } from '../src/context/ToastContext.tsx';

function readSrc(relPath: string): string {
  return fs.readFileSync(path.resolve(process.cwd(), relPath), 'utf8');
}

test('P2 Block 3: KanbanView uses accessible confirmation modal and guards duplicate task deletions', () => {
  const kanban = readSrc('src/components/KanbanView.tsx');
  assert.match(kanban, /const \[deleteTarget, setDeleteTarget\] = useState<TaskItem \| null>\(null\)/);
  assert.match(kanban, /const \[deletingTask, setDeletingTask\] = useState\(false\)/);
  assert.match(kanban, /if \(!deleteTarget \|\| deletingTask\) return;/);
  assert.match(kanban, /title="Confirmar eliminación de tarea"/);
  assert.match(kanban, /onDeleteTask=\{handleRequestDeleteTask\}/);
  assert.match(kanban, /PointerSensor/);
  assert.match(kanban, /KeyboardSensor/);
});

test('P2 Block 3: AuditLogModal and Modal support small screens without horizontal clipping', () => {
  const auditHtml = renderToStaticMarkup(
    React.createElement(
      ToastProvider,
      null,
      React.createElement(AuditLogModal, { open: true, onClose: () => {} })
    )
  );
  assert.match(auditHtml, /overflow-x-auto/);
  assert.match(auditHtml, /aria-label="Filtrar por tipo de evento"/);

  const modalSrc = readSrc('src/components/ui/Modal.tsx');
  assert.match(modalSrc, /px-4 sm:px-6/);
  assert.match(modalSrc, /flex-wrap/);
  assert.match(modalSrc, /max-h-\[72vh\] overflow-y-auto/);
});

test('P2 Block 3: Tables and mobile navigation shell preserve responsive containers', () => {
  const myWork = readSrc('src/components/MyWorkView.tsx');
  const metrics = readSrc('src/components/MetricsView.tsx');
  const shell = readSrc('src/components/AppShell.tsx');

  assert.match(myWork, /<div className="overflow-x-auto">/);
  assert.match(metrics, /<div className="overflow-x-auto">/);
  assert.match(shell, /md:hidden/);
});
