import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MetricsView } from '../src/components/MetricsView.tsx';

function readSrc(relPath: string): string {
  return fs.readFileSync(path.resolve(process.cwd(), relPath), 'utf8');
}

test('P2 Block 2: Dialogs and drawer share useDialogA11y with role=dialog and aria-modal=true', () => {
  const hook = readSrc('src/lib/useDialogA11y.ts');
  assert.match(hook, /dialogStack/);
  assert.match(hook, /isTopmost/);
  assert.match(hook, /e\.key === 'Escape'/);
  assert.match(hook, /e\.key === 'Tab'/);
  assert.match(hook, /focusin/);
  assert.match(hook, /previousFocusRef/);

  for (const file of [
    'src/components/ui/Modal.tsx',
    'src/components/OnboardingModal.tsx',
    'src/components/CommandPalette.tsx',
    'src/components/ai/AiCopilotDrawer.tsx',
  ]) {
    const src = readSrc(file);
    assert.match(src, /useDialogA11y\(/, `${file} must use shared useDialogA11y hook`);
    assert.match(src, /role="dialog"/, `${file} must have role="dialog"`);
    assert.match(src, /aria-modal="true"/, `${file} must have aria-modal="true"`);
    assert.match(src, /tabIndex=\{-1\}/, `${file} must have tabIndex={-1} on dialog container`);
  }
});

test('P2 Block 2: MetricsView renders keyboard-accessible buttons and sr-only table for SVG donut', () => {
  const html = renderToStaticMarkup(
    React.createElement(MetricsView, {
      project: {
        id: 1,
        code: 'AV',
        name: 'Agile Velocity',
        description: '',
        myRole: 'SCRUM_MASTER',
        totalStories: 1,
        completedStories: 1,
        totalPoints: 5,
        completedPoints: 5,
        activeSprint: null,
        members: [],
        createdAt: '2026-11-01T00:00:00Z',
        taskCounts: { TODO: 1, IN_PROGRESS: 1, TESTING: 0, DONE: 2 },
      },
      metrics: [
        {
          sprintId: 10,
          sprintName: 'Sprint 1',
          status: 'CLOSED',
          startDate: '2026-11-01',
          endDate: '2026-11-14',
          plannedPoints: 5,
          completedPoints: 5,
          totalStories: 1,
          completedStories: 1,
          historicalSnapshot: true,
        },
      ],
      tasks: [
        { id: 1, userStoryId: 1, assignedToId: null, createdAt: '2026-11-01T00:00:00Z', code: 'T-1', description: 'A', status: 'TODO' },
        { id: 2, userStoryId: 1, assignedToId: null, createdAt: '2026-11-01T00:00:00Z', code: 'T-2', description: 'B', status: 'IN_PROGRESS' },
        { id: 3, userStoryId: 1, assignedToId: null, createdAt: '2026-11-01T00:00:00Z', code: 'T-3', description: 'C', status: 'DONE' },
        { id: 4, userStoryId: 1, assignedToId: null, createdAt: '2026-11-01T00:00:00Z', code: 'T-4', description: 'D', status: 'DONE' },
      ],
      sprints: [
        {
          id: 10,
          projectId: 1,
          name: 'Sprint 1',
          goal: 'Goal',
          status: 'CLOSED',
          startDate: '2026-11-01',
          endDate: '2026-11-14',
        },
      ],
      stories: [],
    })
  );

  assert.match(html, /<button type="button"[^>]*aria-pressed="false"/);
  assert.match(html, /<table class="sr-only" aria-label="Resumen accesible de distribución de tareas">/);
  assert.match(html, /focus-visible:ring-2/);
});

test('P2 Block 2: AiCopilotDrawer icon buttons and ToastContext live regions are accessible', () => {
  const drawer = readSrc('src/components/ai/AiCopilotDrawer.tsx');
  assert.match(drawer, /aria-label="Copiar respuesta"/);
  assert.match(drawer, /aria-label="Leer respuesta en voz alta"/);
  assert.match(drawer, /aria-label="Regenerar respuesta"/);
  assert.match(drawer, /aria-label="Marcar respuesta como útil"/);
  assert.match(drawer, /aria-label="Marcar respuesta para mejorar"/);
  assert.match(drawer, /aria-label="Mensaje para Agile Velocity AI"/);

  const toast = readSrc('src/context/ToastContext.tsx');
  assert.match(toast, /role=\{toast\.variant === 'error' \? 'alert' : 'status'\}/);
  assert.match(toast, /aria-live=\{toast\.variant === 'error' \? 'assertive' : 'polite'\}/);
});

test('P2 Block 2: No positive tabIndex values exist in src/', () => {
  const walk = (dir: string): string[] => {
    const out: string[] = [];
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) out.push(...walk(full));
      else if (entry.name.endsWith('.tsx')) out.push(full);
    }
    return out;
  };
  for (const file of walk(path.resolve(process.cwd(), 'src'))) {
    const content = fs.readFileSync(file, 'utf8');
    assert.doesNotMatch(content, /tabIndex=\{?[1-9]/, `Positive tabIndex found in ${file}`);
  }
});
