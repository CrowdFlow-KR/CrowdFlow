import { expect, test, type APIRequestContext, type Page } from '@playwright/test';

// One user journey through the four microservices, as a person does it in the browser:
// auth (sign in) -> venue (venue, zones, exit, connection) -> alert (head count over the threshold)
// -> notification + n8n (saga answers "Notified", or "Notification failed" and alert compensates)
// -> alert (acknowledge, resolve) -> sign out.
// The notification channel of the venue is set up through the API: the web has no screen for it yet.

const adminEmail = process.env.ADMIN_EMAIL ?? 'admin@crowdflow.local';
const adminPassword = process.env.ADMIN_PASSWORD ?? '';
const venueName = `E2E Arena ${Date.now()}`;
// Locally each service has its own port; in AWS all of them sit behind API_URL (the API Gateway).
const authUrl = process.env.API_URL ?? 'http://localhost:8081';
const notificationUrl = process.env.API_URL ?? 'http://localhost:8085';

async function addEmailChannel(request: APIRequestContext, venueId: string) {
  const login = await request.post(`${authUrl}/api/auth/login`, { data: { email: adminEmail, password: adminPassword } });
  expect(login.ok()).toBeTruthy();
  const { accessToken } = (await login.json()) as { accessToken: string };
  const channel = await request.post(`${notificationUrl}/api/notifications/channels`, {
    headers: { Authorization: `Bearer ${accessToken}` },
    data: { venueId, type: 'EMAIL', target: 'security@crowdflow.local' },
  });
  expect(channel.status()).toBe(201);
}

async function signIn(page: Page) {
  await page.goto('/');
  await page.getByLabel('Email').fill(adminEmail);
  await page.getByLabel('Password').fill(adminPassword);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Venues' })).toBeVisible();
}

test.beforeAll(() => {
  expect(adminPassword, 'set ADMIN_PASSWORD to the Super Admin password of the stack').not.toBe('');
});

test('a crowd alert goes from the head count to the notification and is resolved', async ({ page, request }) => {
  await signIn(page);

  await test.step('create a venue', async () => {
    const form = page.getByRole('form', { name: 'New venue' });
    await form.getByLabel('Name').fill(venueName);
    await form.getByLabel('Address').fill('Quito');
    await form.getByLabel('Capacity').fill('1000');
    await form.getByRole('button', { name: 'Create venue' }).click();
    await page.getByRole('link', { name: new RegExp(venueName) }).click();
    await expect(page.getByRole('heading', { name: venueName })).toBeVisible();
  });

  await test.step('lay out two zones, an exit and the path between them', async () => {
    const zones = page.getByRole('form', { name: 'New zone' });
    for (const [name, capacity] of [
      ['North stand', '600'],
      ['Hall', '300'],
    ] as const) {
      await zones.getByLabel('Zone name').fill(name);
      await zones.getByLabel('Capacity').fill(capacity);
      await zones.getByLabel('Area (m²)').fill('300');
      await zones.getByLabel('Alert %').fill('80');
      await zones.getByRole('button', { name: 'Add zone' }).click();
      await expect(page.getByRole('cell', { name, exact: true })).toBeVisible();
    }

    const exits = page.getByRole('form', { name: 'New exit' });
    await exits.getByLabel('Zone').selectOption({ label: 'Hall' });
    await exits.getByLabel('Exit name').fill('Main gate');
    await exits.getByLabel('People per minute').fill('120');
    await exits.getByRole('button', { name: 'Add exit' }).click();

    const connection = page.getByRole('form', { name: 'New connection' });
    await connection.getByLabel('From').selectOption({ label: 'North stand' });
    await connection.getByLabel('To').selectOption({ label: 'Hall' });
    await connection.getByLabel('Distance (m)').fill('40');
    await connection.getByLabel('Width (m)').fill('3');
    await connection.getByRole('button', { name: 'Connect' }).click();
    await expect(page.getByText('Every zone reaches an exit')).toBeVisible();
  });

  const counts = page.getByRole('form', { name: 'Head count' });
  const alerts = page.getByRole('list', { name: 'Active alerts' });

  await test.step('a head count under the threshold opens no alert', async () => {
    await counts.getByLabel('Zone').selectOption({ label: 'North stand' });
    await counts.getByLabel('People counted').fill('100');
    await counts.getByRole('button', { name: 'Report' }).click();
    await expect(page.getByText('Under the alert threshold: no alert.')).toBeVisible();
  });

  const refreshUntil = async (text: RegExp) =>
    expect(async () => {
      await page.getByRole('button', { name: 'Refresh alerts' }).click();
      await expect(alerts.getByText(text)).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 45_000 });

  await test.step('without a channel the notification fails and the alert records it (saga compensation)', async () => {
    await counts.getByLabel('People counted').fill('500');
    await counts.getByRole('button', { name: 'Report' }).click();
    await expect(alerts.getByText('WARNING')).toBeVisible();
    await refreshUntil(/Notification failed/);
    await alerts.getByRole('button', { name: 'Resolve' }).click();
    await expect(page.getByText('No active alerts.')).toBeVisible();
  });

  await test.step('with an email channel, over the threshold (480 of 600) a WARNING alert opens', async () => {
    const venueId = new URL(page.url()).pathname.split('/').pop() ?? '';
    await addEmailChannel(request, venueId);
    await counts.getByLabel('People counted').fill('500');
    await counts.getByRole('button', { name: 'Report' }).click();
    await expect(alerts.getByText('WARNING')).toBeVisible();
    await expect(alerts.getByText(/500 of 600 people/)).toBeVisible();
  });

  await test.step('the notification saga answers: sent through n8n', async () => {
    await refreshUntil(/Notified/);
  });

  await test.step('over capacity the same alert becomes CRITICAL', async () => {
    await counts.getByLabel('People counted').fill('650');
    await counts.getByRole('button', { name: 'Report' }).click();
    await expect(alerts.getByText('CRITICAL')).toBeVisible();
    await expect(alerts.getByRole('listitem')).toHaveCount(1);
  });

  await test.step('the operator acknowledges and resolves it', async () => {
    await alerts.getByRole('button', { name: 'Acknowledge' }).click();
    await expect(alerts.getByText(`Acknowledged by ${adminEmail}`, { exact: false })).toBeVisible();
    await alerts.getByRole('button', { name: 'Resolve' }).click();
    await expect(page.getByText('No active alerts.')).toBeVisible();
  });

  await test.step('clean up and sign out', async () => {
    await page.getByRole('link', { name: '← Venues' }).click();
    await page.getByRole('button', { name: `Delete ${venueName}` }).click();
    await expect(page.getByRole('link', { name: new RegExp(venueName) })).toHaveCount(0);
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
  });

});

test('a wrong password is refused in the browser', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Email').fill(adminEmail);
  await page.getByLabel('Password').fill('not-the-password-1');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('alert')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Venues' })).toHaveCount(0);
});
