import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e-playwright',
  timeout: 45_000,
  expect: {
    timeout: 10_000,
  },
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:3000',
    channel: 'msedge',
    headless: true,
    trace: 'retain-on-failure',
  },
});
