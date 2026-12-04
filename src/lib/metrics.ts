import type { ProjectSummary, TaskStatus, TaskItem, UserStory, SprintMetricRow } from '../types/scrum';
export function dashboardMetrics(projects: ProjectSummary[]) {
  const taskCounts: Record<TaskStatus, number> = { TODO: 0, IN_PROGRESS: 0, TESTING: 0, DONE: 0 };
  for (const project of projects) for (const status of Object.keys(taskCounts) as TaskStatus[])
    taskCounts[status] += project.taskCounts?.[status] ?? 0;
  const sum = (key: 'totalStories' | 'completedStories' | 'totalPoints' | 'completedPoints') =>
    projects.reduce((total, project) => total + (project[key] ?? 0), 0);
  const totalPoints = sum('totalPoints'), completedPoints = sum('completedPoints');
  const totalTasks = Object.values(taskCounts).reduce((a, b) => a + b, 0);
  return {
    totalProjects: projects.length,
    activeSprintsCount: projects.filter(p => p.activeSprint?.status === 'ACTIVE').length,
    totalStories: sum('totalStories'), completedStories: sum('completedStories'),
    totalPoints, completedPoints, taskCounts, totalTasks,
    completionRate: totalPoints ? Math.round(completedPoints / totalPoints * 100) : null,
    taskCompletionRate: totalTasks ? Math.round(taskCounts.DONE / totalTasks * 100) : null,
  };
}
export function tasksForSprint(tasks: TaskItem[], stories: UserStory[], sprint: 'ALL' | number) {
  if (sprint === 'ALL') return tasks;
  const ids = new Set(stories.filter(s => s.sprintId === sprint).map(s => s.id));
  return tasks.filter(task => ids.has(task.userStoryId));
}
export function historicalSprints(metrics: SprintMetricRow[]) {
  return metrics.filter(m => (m.status === 'CLOSED' || m.status === 'COMPLETED') && m.historicalSnapshot === true)
    .sort((a, b) => (a.closedAt ?? a.endDate).localeCompare(b.closedAt ?? b.endDate) || a.sprintId - b.sprintId);
}
export function averageVelocity(metrics: SprintMetricRow[]) {
  const history = historicalSprints(metrics);
  return history.length ? history.reduce((sum, row) => sum + row.completedPoints, 0) / history.length : null;
}