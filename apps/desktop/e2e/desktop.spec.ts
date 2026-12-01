import { _electron as electron, expect, test, type ElectronApplication } from '@playwright/test';
import path from 'node:path';

let app: ElectronApplication;

test.beforeAll(async () => {
  app = await electron.launch({
    args: [path.join(__dirname, '..', 'dist-electron', 'main.js')],
    env: { ...process.env, ELECTRON_ENABLE_LOGGING: '1' },
  });
});

test.afterAll(async () => {
  await app?.close();
});

test('opens one window with the login screen, served from app://crowdflow', async () => {
  const window = await app.firstWindow();
  await expect(window.getByRole('button', { name: 'Sign in' })).toBeVisible();
  expect(window.url()).toMatch(/^app:\/\/crowdflow\//);
  expect(app.windows()).toHaveLength(1);
  await window.screenshot({ path: path.join(__dirname, '..', 'e2e-results', 'desktop-login.png') });
});

test('the page cannot reach Node, only the token bridge', async () => {
  const window = await app.firstWindow();
  const exposed = await window.evaluate(() => ({
    require: typeof (window as unknown as { require?: unknown }).require,
    process: typeof (window as unknown as { process?: unknown }).process,
    bridge: Object.keys((window as unknown as { crowdflow: { tokenStorage: object } }).crowdflow.tokenStorage).sort(),
  }));
  expect(exposed).toEqual({ require: 'undefined', process: 'undefined', bridge: ['clear', 'load', 'save'] });
});

test('has a native menu with the navigation shortcuts', async () => {
  const items = await app.evaluate(({ Menu }) =>
    (Menu.getApplicationMenu()?.items ?? []).flatMap((top) =>
      (top.submenu?.items ?? []).map((item) => `${top.label.replace('&', '')}/${item.label}/${item.accelerator ?? ''}`),
    ),
  );
  expect(items).toEqual(expect.arrayContaining(['Go/Venues/CmdOrCtrl+1', 'Go/Users/CmdOrCtrl+2']));
});

// Against a real backend: build with VITE_AUTH_URL and set E2E_EMAIL / E2E_PASSWORD.
test('signs in against the real backend and lists the venues', async () => {
  test.skip(!process.env.E2E_EMAIL || !process.env.E2E_PASSWORD, 'set E2E_EMAIL and E2E_PASSWORD');
  const window = await app.firstWindow();
  await window.getByLabel('Email').fill(process.env.E2E_EMAIL!);
  await window.getByLabel('Password').fill(process.env.E2E_PASSWORD!);
  await window.getByRole('button', { name: 'Sign in' }).click();
  await expect(window.getByRole('heading', { name: 'Venues' })).toBeVisible({ timeout: 20_000 });
  await window.screenshot({ path: path.join(__dirname, '..', 'e2e-results', 'desktop-venues.png') });
  await window.getByRole('button', { name: 'Sign out' }).click();
  await expect(window.getByRole('button', { name: 'Sign in' })).toBeVisible();
});

// Last: it leaves the page in the middle of a blocked navigation.
test('a link to another site never navigates inside the app', async () => {
  const window = await app.firstWindow();
  const before = window.url();
  await window.evaluate(() => {
    window.location.href = 'https://example.com/';
  });
  await window.waitForTimeout(500);
  expect(window.url()).toBe(before);
});
