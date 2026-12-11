import { beforeEach, describe, expect, it } from 'vitest';
import {
  HttpClient,
  UserAdminViewModel,
  UserRepository,
  VenueDetailViewModel,
  VenueListViewModel,
  VenueRepository,
  canConfigureVenues,
  canManageUsers,
} from '../src';
import { FakeFetch } from './fakeFetch';

const venue = { id: 'v-1', name: 'Stadium', address: 'Quito', capacity: 1000, createdAt: '2026-11-30T00:00:00Z' };
const zoneA = { id: 'z-a', venueId: 'v-1', name: 'North stand', capacity: 600, areaSquareMeters: 300, alertThresholdPercent: 80, alertOccupancy: 480, maxDensity: 2 };
const zoneB = { ...zoneA, id: 'z-b', name: 'Hall', capacity: 300 };

function repo(backend: FakeFetch) {
  return new VenueRepository(new HttpClient('http://venue.test', backend.fetch));
}

describe('permissions (ADR-10)', () => {
  it('only the Super Admin manages users; both admins configure venues', () => {
    expect(canManageUsers(['SUPER_ADMIN'])).toBe(true);
    expect(canManageUsers(['VENUE_ADMIN'])).toBe(false);
    expect(canConfigureVenues(['VENUE_ADMIN'])).toBe(true);
    expect(canConfigureVenues(['EMERGENCY_OPERATOR'])).toBe(false);
  });
});

describe('VenueListViewModel', () => {
  it('loads venues sorted by name and adds a new one', async () => {
    const backend = new FakeFetch()
      .on('GET /api/venues', { status: 200, body: [venue, { ...venue, id: 'v-0', name: 'Arena' }] })
      .on('POST /api/venues', (call) => ({ status: 201, body: { ...venue, id: 'v-2', ...(call.body as object) } }));
    const vm = new VenueListViewModel(repo(backend));

    await vm.load();
    expect(vm.getState().venues.map((v) => v.name)).toEqual(['Arena', 'Stadium']);

    expect(await vm.create({ name: ' Library ', address: ' Campus ', capacity: 200 })).toBe(true);
    expect(backend.callsTo('POST /api/venues')[0]?.body).toEqual({ name: 'Library', address: 'Campus', capacity: 200 });
    expect(vm.getState().venues.map((v) => v.name)).toEqual(['Arena', 'Library', 'Stadium']);
  });

  it('validates before calling the API', async () => {
    const backend = new FakeFetch();
    const vm = new VenueListViewModel(repo(backend));

    expect(await vm.create({ name: ' ', address: '', capacity: 10 })).toBe(false);
    expect(vm.getState().error).toMatch(/name/);
    expect(await vm.create({ name: 'Hall', address: '', capacity: 0 })).toBe(false);
    expect(vm.getState().error).toMatch(/Capacity/);
    expect(backend.calls).toHaveLength(0);
  });

  it('removes a venue and reports a forbidden action', async () => {
    const backend = new FakeFetch()
      .on('GET /api/venues', { status: 200, body: [venue] })
      .on('DELETE /api/venues/v-1', { status: 204 });
    const vm = new VenueListViewModel(repo(backend));
    await vm.load();

    await vm.remove('v-1');
    expect(vm.getState().venues).toEqual([]);

    backend.on('DELETE /api/venues/v-1', { status: 403 });
    await vm.remove('v-1');
    expect(vm.getState().error).toBe('Your role does not allow this action.');
  });

  it('shows the load error', async () => {
    const vm = new VenueListViewModel(repo(new FakeFetch().on('GET /api/venues', { status: 500, body: { detail: 'down' } })));
    await vm.load();
    expect(vm.getState()).toMatchObject({ loading: false, error: 'down' });
  });
});

describe('VenueDetailViewModel', () => {
  let backend: FakeFetch;
  let vm: VenueDetailViewModel;

  beforeEach(async () => {
    backend = new FakeFetch()
      .on('GET /api/venues/v-1', { status: 200, body: venue })
      .on('GET /api/venues/v-1/zones', { status: 200, body: [zoneA] })
      .on('GET /api/venues/v-1/exits', { status: 200, body: [] })
      .on('GET /api/venues/v-1/connections', { status: 200, body: [] })
      .on('GET /api/venues/v-1/route-check', { status: 200, body: { valid: false, zonesWithoutExit: ['z-a'] } });
    vm = new VenueDetailViewModel(repo(backend), 'v-1');
    await vm.load();
  });

  it('loads the layout and computes what is left of the capacity', () => {
    expect(vm.getState().zones).toHaveLength(1);
    expect(vm.remainingCapacity).toBe(400);
    expect(vm.isZoneWithoutExit('z-a')).toBe(true);
    expect(vm.zoneName('z-a')).toBe('North stand');
    expect(vm.zoneName('nope')).toBe('Unknown zone');
    expect(vm.routeSummary).toBe('1 zone without a path to an exit');
  });

  it('refuses a zone larger than the remaining capacity without calling the API', async () => {
    const ok = await vm.addZone({ name: 'Hall', capacity: 500, areaSquareMeters: 100, alertThresholdPercent: 80 });
    expect(ok).toBe(false);
    expect(vm.getState().error).toMatch(/Only 400 people/);
    expect(backend.callsTo('POST /api/venues/v-1/zones')).toHaveLength(0);
  });

  it('validates zone fields', async () => {
    expect(await vm.addZone({ name: '', capacity: 1, areaSquareMeters: 1, alertThresholdPercent: 1 })).toBe(false);
    expect(await vm.addZone({ name: 'x', capacity: 1.5, areaSquareMeters: 1, alertThresholdPercent: 1 })).toBe(false);
    expect(await vm.addZone({ name: 'x', capacity: 1, areaSquareMeters: 0, alertThresholdPercent: 1 })).toBe(false);
    expect(await vm.addZone({ name: 'x', capacity: 1, areaSquareMeters: 1, alertThresholdPercent: 101 })).toBe(false);
  });

  it('adds a zone, an exit and a connection and refreshes the route check each time', async () => {
    backend
      .on('POST /api/venues/v-1/zones', { status: 201, body: zoneB })
      .on('POST /api/venues/v-1/exits', { status: 201, body: { id: 'e-1', venueId: 'v-1', zoneId: 'z-b', name: 'Gate 1', capacityPerMinute: 60 } })
      .on('POST /api/venues/v-1/connections', { status: 201, body: { id: 'c-1', venueId: 'v-1', fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 20, widthMeters: 3 } });

    expect(await vm.addZone({ name: 'Hall', capacity: 300, areaSquareMeters: 150, alertThresholdPercent: 80 })).toBe(true);
    expect(await vm.addExit({ zoneId: 'z-b', name: 'Gate 1', capacityPerMinute: 60 })).toBe(true);
    backend.on('GET /api/venues/v-1/route-check', { status: 200, body: { valid: true, zonesWithoutExit: [] } });
    expect(await vm.addConnection({ fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 20, widthMeters: 3 })).toBe(true);

    expect(vm.getState()).toMatchObject({ saving: false, error: null, routeCheck: { valid: true } });
    expect(vm.routeSummary).toBe('Every zone reaches an exit');
    expect(vm.getState().zones).toHaveLength(2);
    expect(vm.getState().exits).toHaveLength(1);
    expect(backend.callsTo('GET /api/venues/v-1/route-check')).toHaveLength(4);
  });

  it('validates exits and connections', async () => {
    expect(await vm.addExit({ zoneId: '', name: 'Gate', capacityPerMinute: 10 })).toBe(false);
    expect(await vm.addExit({ zoneId: 'z-a', name: ' ', capacityPerMinute: 10 })).toBe(false);
    expect(await vm.addExit({ zoneId: 'z-a', name: 'Gate', capacityPerMinute: 0 })).toBe(false);
    expect(await vm.addConnection({ fromZoneId: 'z-a', toZoneId: '', distanceMeters: 1, widthMeters: 1 })).toBe(false);
    expect(await vm.addConnection({ fromZoneId: 'z-a', toZoneId: 'z-a', distanceMeters: 1, widthMeters: 1 })).toBe(false);
    expect(vm.getState().error).toMatch(/itself/);
    expect(await vm.addConnection({ fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 0, widthMeters: 1 })).toBe(false);
    expect(backend.calls.filter((c) => c.method === 'POST')).toHaveLength(0);
  });

  it('refuses a pair of zones that is already connected, in either direction', async () => {
    backend.on('POST /api/venues/v-1/connections', { status: 201, body: { id: 'c-1', venueId: 'v-1', fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 5, widthMeters: 2 } });
    await vm.addConnection({ fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 5, widthMeters: 2 });

    expect(await vm.addConnection({ fromZoneId: 'z-b', toZoneId: 'z-a', distanceMeters: 5, widthMeters: 2 })).toBe(false);
    expect(vm.getState().error).toMatch(/already connected/);
  });

  it('shows the API error when a change is rejected', async () => {
    backend.on('POST /api/venues/v-1/exits', { status: 422, body: { detail: 'Zone belongs to another venue' } });
    expect(await vm.addExit({ zoneId: 'z-a', name: 'Gate', capacityPerMinute: 10 })).toBe(false);
    expect(vm.getState()).toMatchObject({ saving: false, error: 'Zone belongs to another venue' });
  });

  it('shows the load error', async () => {
    const broken = new VenueDetailViewModel(repo(new FakeFetch()), 'v-9');
    await broken.load();
    expect(broken.getState().error).toMatch(/No route/);
    expect(broken.remainingCapacity).toBe(0);
    expect(broken.routeSummary).toBe('Route check pending');
  });
});

describe('UserAdminViewModel', () => {
  const user = (id: string, email: string) => ({ id, email, fullName: email, roles: ['VENUE_ADMIN'], active: true, createdAt: '2026-11-30T00:00:00Z' });
  let backend: FakeFetch;
  let vm: UserAdminViewModel;

  beforeEach(async () => {
    backend = new FakeFetch()
      .on('GET /api/auth/users', { status: 200, body: [user('u-2', 'zoe@x.co'), user('u-1', 'admin@x.co')] })
      .on('POST /api/auth/users', (call) => ({ status: 201, body: { ...user('u-3', 'b@x.co'), ...(call.body as object) } }))
      .on('PATCH /api/auth/users/u-2', (call) => ({ status: 200, body: { ...user('u-2', 'zoe@x.co'), ...(call.body as object) } }));
    vm = new UserAdminViewModel(new UserRepository(new HttpClient('http://auth.test', backend.fetch)), 'u-1');
    await vm.load();
  });

  it('lists users by email and knows who is signed in', () => {
    expect(vm.getState().users.map((u) => u.email)).toEqual(['admin@x.co', 'zoe@x.co']);
    expect(vm.isSelf('u-1')).toBe(true);
    expect(vm.isSelf('u-2')).toBe(false);
  });

  it('creates a user after validating the form', async () => {
    expect(await vm.create({ email: 'bad', password: 'longenough', fullName: 'B', roles: ['VENUE_ADMIN'] })).toBe(false);
    expect(await vm.create({ email: 'b@x.co', password: 'short', fullName: 'B', roles: ['VENUE_ADMIN'] })).toBe(false);
    expect(await vm.create({ email: 'b@x.co', password: 'longenough', fullName: ' ', roles: ['VENUE_ADMIN'] })).toBe(false);
    expect(await vm.create({ email: 'b@x.co', password: 'longenough', fullName: 'B', roles: [] })).toBe(false);
    expect(backend.callsTo('POST /api/auth/users')).toHaveLength(0);

    expect(await vm.create({ email: ' b@x.co ', password: 'longenough', fullName: ' Bea ', roles: ['EMERGENCY_OPERATOR'] })).toBe(true);
    expect(backend.callsTo('POST /api/auth/users')[0]?.body).toEqual({ email: 'b@x.co', password: 'longenough', fullName: 'Bea', roles: ['EMERGENCY_OPERATOR'] });
    expect(vm.getState().users).toHaveLength(3);
  });

  it('disables a user and changes roles', async () => {
    expect(await vm.setActive('u-2', false)).toBe(true);
    expect(vm.getState().users.find((u) => u.id === 'u-2')?.active).toBe(false);

    expect(await vm.setRoles('u-2', [])).toBe(false);
    expect(await vm.setRoles('u-2', ['SUPER_ADMIN'])).toBe(true);
    expect(backend.callsTo('PATCH /api/auth/users/u-2')[1]?.body).toEqual({ roles: ['SUPER_ADMIN'] });
  });

  it('shows the API error', async () => {
    backend.on('PATCH /api/auth/users/u-2', { status: 422, body: { detail: 'Cannot remove your own role' } });
    expect(await vm.setActive('u-2', false)).toBe(false);
    expect(vm.getState()).toMatchObject({ saving: false, error: 'Cannot remove your own role' });
  });

  it('shows the load error', async () => {
    backend.on('GET /api/auth/users', { status: 403 });
    await vm.load();
    expect(vm.getState().error).toBe('Your role does not allow this action.');
  });
});
