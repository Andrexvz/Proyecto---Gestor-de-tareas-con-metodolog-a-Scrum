import test from 'node:test';
import assert from 'node:assert/strict';
import { dashboardMetrics, averageVelocity, historicalSprints, tasksForSprint } from '../src/lib/metrics';
import type { ProjectSummary, SprintMetricRow, TaskItem, UserStory } from '../src/types/scrum';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MetricsView } from '../src/components/MetricsView';

const project = { id: 1, code: 'REAL', name: 'Real', description: '', createdAt: '', myRole: 'SCRUM_MASTER',
  activeSprint: null, totalStories: 2, completedStories: 1, totalPoints: 13, completedPoints: 5,
  members: [], taskCounts: { TODO: 1, IN_PROGRESS: 1, TESTING: 1, DONE: 2 } } as ProjectSummary;
const metric = (id: number, points: number, status = 'CLOSED', historicalSnapshot = true) => ({
  sprintId:id, sprintName:'Sprint '+id, status, historicalSnapshot, startDate:'2026-12-01', endDate:'2026-12-07',
  closedAt: '2026-12-0'+id, plannedPoints:13, completedPoints:points, totalStories:2, completedStories:1
} as SprintMetricRow);

test('Dashboard uses exact task counts, current points and actual active sprints', () => {
  const result = dashboardMetrics([project]);
  assert.equal(result.totalTasks, 5); assert.equal(result.taskCompletionRate, 40);
  assert.equal(result.completionRate, 38); assert.equal(result.completedPoints, 5);
  assert.equal(result.activeSprintsCount, 0);
  assert.deepEqual(result.taskCounts, project.taskCounts);
  assert.equal(dashboardMetrics([{...project, activeSprint: {status:'ACTIVE'} as any}]).activeSprintsCount, 1);
});
test('Empty projects and zero estimates do not invent percentages or task distribution', () => {
  const result = dashboardMetrics([]);
  assert.equal(result.totalProjects,0); assert.equal(result.totalTasks,0);
  assert.equal(result.completionRate,null); assert.equal(result.taskCompletionRate,null);
  assert.equal(dashboardMetrics([{...project,totalPoints:0,completedPoints:0}]).completionRate,null);
});
test('Velocity uses only recorded closed sprints including genuine zero delivery, sorted by closure', () => {
  const rows=[metric(3,5),metric(1,0),metric(2,100,'ACTIVE'),metric(4,100,'CLOSED',false)];
  assert.equal(averageVelocity(rows),2.5);
  assert.deepEqual(historicalSprints(rows).map(r=>r.sprintId),[1,3]);
  assert.equal(averageVelocity([metric(2,100,'ACTIVE')]),null);
  assert.equal(averageVelocity([]),null);
});
test('Sprint without stories cannot fall back to every task', () => {
  const tasks=[{id:1,userStoryId:10},{id:2,userStoryId:20}] as TaskItem[];
  assert.deepEqual(tasksForSprint(tasks,[],5),[]);
  assert.deepEqual(tasksForSprint(tasks,[{id:10,sprintId:5}] as UserStory[],5),[tasks[0]]);
});
test('Metrics renders absence of history and hides unverifiable closed sprint values', () => {
  const html=renderToStaticMarkup(React.createElement(MetricsView,{project,metrics:[metric(1,999,'CLOSED',false)],tasks:[]}));
  assert.match(html,/sin histórico verificable/);
  assert.match(html,/Sin datos/);
  assert.doesNotMatch(html,/999/);
  assert.match(html,/Sprint 1/);
  assert.match(html,/Sin histórico verificable/);
  assert.match(html,/Burndown y Burnup diarios: sin datos disponibles/);
});