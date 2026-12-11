import { describe, expect, it } from 'vitest';
import { AlertRepository, AlertsViewModel, HttpClient, createServices, MemoryTokenStorage } from '../src';
import { FakeFetch } from './fakeFetch';

const alert = {
  id: 'a-1',
  venueId: 'v-1',
  zoneId: 'z-a',
  zoneName: 'North stand',
  severity: 'WARNING',
  occupancy: 500,
  capacity: 600,
  message: 'Zone North stand has 500 of 600 people (WARNING)',
  status: 'OPEN',
  notificationStatus: 'PENDING',
  openedAt: '2026-12-11T10:00:00Z',
  acknowledgedBy: null,
  acknowledgedAt: null,
  resolvedAt: null,
} as const;

function viewModel(backend: FakeFetch) {
  return new AlertsViewModel(new AlertRepository(new HttpClient('http://alert.test', backend.fetch)), 'v-1');
}

describe('AlertsViewModel', () => {
  it('loads the active alerts of the venue', async () => {
    const backend = new FakeFetch().on('GET /api/alerts', { status: 200, body: [alert] });
    const vm = viewModel(backend);

    await vm.load();

    expect(vm.getState().alerts).toHaveLength(1);
    expect(new URL(backend.calls[0]!.url).searchParams.get('venueId')).toBe('v-1');
  });

  it('a head count under the threshold opens nothing', async () => {
    const backend = new FakeFetch().on('POST /api/alerts/occupancy', { status: 204 });
    const vm = viewModel(backend);

    expect(await vm.reportOccupancy('z-a', 100)).toBe(true);

    expect(backend.calls[0]!.body).toEqual({ venueId: 'v-1', zoneId: 'z-a', occupancy: 100 });
    expect(vm.getState().alerts).toEqual([]);
    expect(vm.getState().lastReport).toMatch(/no alert/);
  });

  it('a raised alert replaces the one already listed for the zone', async () => {
    const critical = { ...alert, severity: 'CRITICAL', occupancy: 650 };
    const backend = new FakeFetch()
      .on('GET /api/alerts', { status: 200, body: [alert] })
      .on('POST /api/alerts/occupancy', { status: 201, body: critical });
    const vm = viewModel(backend);
    await vm.load();

    await vm.reportOccupancy('z-a', 650);

    expect(vm.getState().alerts).toEqual([critical]);
    expect(vm.getState().lastReport).toBe('CRITICAL alert in North stand.');
  });

  it('validates the head count before calling the API', async () => {
    const backend = new FakeFetch();
    const vm = viewModel(backend);

    expect(await vm.reportOccupancy('', 10)).toBe(false);
    expect(vm.getState().error).toMatch(/zone/);
    expect(await vm.reportOccupancy('z-a', -1)).toBe(false);
    expect(await vm.reportOccupancy('z-a', 1.5)).toBe(false);
    expect(backend.calls).toHaveLength(0);
  });

  it('acknowledges, then resolving removes the alert from the list', async () => {
    const backend = new FakeFetch()
      .on('GET /api/alerts', { status: 200, body: [alert] })
      .on('POST /api/alerts/a-1/acknowledge', { status: 200, body: { ...alert, status: 'ACKNOWLEDGED' } })
      .on('POST /api/alerts/a-1/resolve', { status: 200, body: { ...alert, status: 'RESOLVED' } });
    const vm = viewModel(backend);
    await vm.load();

    await vm.acknowledge('a-1');
    expect(vm.getState().alerts[0]!.status).toBe('ACKNOWLEDGED');

    await vm.resolve('a-1');
    expect(vm.getState().alerts).toEqual([]);
  });

  it('shows the API problem when the action is refused', async () => {
    const backend = new FakeFetch().on('POST /api/alerts/a-1/acknowledge', {
      status: 409,
      body: { detail: 'Only an open alert can be acknowledged' },
    });
    const vm = viewModel(backend);

    expect(await vm.acknowledge('a-1')).toBe(false);
    expect(vm.getState().error).toBe('Only an open alert can be acknowledged');
  });

  it('labels the answer of the notification saga', () => {
    expect(AlertsViewModel.notificationLabel({ ...alert, notificationStatus: 'SENT' })).toBe('Notified');
    expect(AlertsViewModel.notificationLabel({ ...alert, notificationStatus: 'FAILED' })).toBe('Notification failed');
    expect(AlertsViewModel.notificationLabel(alert)).toBe('Notifying…');
  });
});

describe('createServices', () => {
  it('calls the alert service on its own URL, or on the venue URL when none is given', async () => {
    const backend = new FakeFetch().on('GET /api/alerts', { status: 200, body: [] });
    const base = { authUrl: 'http://auth.test', venueUrl: 'http://venue.test', tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch };

    await createServices({ ...base, alertUrl: 'http://alert.test' }).alerts.active('v-1');
    await createServices(base).alerts.active('v-1');

    expect(backend.calls.map((call) => new URL(call.url).host)).toEqual(['alert.test', 'venue.test']);
  });
});
