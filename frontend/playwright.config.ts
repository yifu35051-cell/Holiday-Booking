import { defineConfig, devices } from '@playwright/test'

const testPort = 4174
const baseURL = `http://127.0.0.1:${testPort}`
const buildDirectory = 'node_modules/.cache/holiday-booking-playwright'

// Contract UI tests intercept API requests; they never write into the development database.
export default defineConfig({
  testDir: './e2e',
  outputDir: '../results/api/portal-contract/latest/artifacts',
  reporter: [['list'], ['html', { outputFolder: '../results/api/portal-contract/latest/report', open: 'never' }]],
  use: { baseURL, headless: true, trace: 'retain-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    // Build before the test timer starts so the first page is served as static assets.
    command:
      `npm run build-only -- --outDir ${buildDirectory} && ` +
      `npm run preview -- --outDir ${buildDirectory} --host 127.0.0.1 --port ${testPort} --strictPort`,
    url: baseURL,
    reuseExistingServer: false,
    timeout: 120_000,
  },
})
