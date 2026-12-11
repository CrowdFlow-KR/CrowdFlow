import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { MemoryTokenStorage, createServices } from '@crowdflow/core';
import App from '../src/App';
import { secureTokenStorage } from '../src/services';
import { FakeFetch, tokens } from '../../../packages/core/test/fakeFetch';

const venue = { id: 'v-1', name: 'Stadium', address: 'Quito', capacity: 1000, createdAt: '2026-11-30T00:00:00Z' };
const zone = { id: 'z-a', venueId: 'v-1', name: 'North stand', capacity: 600, areaSquareMeters: 300, alertThresholdPercent: 80, alertOccupancy: 480, maxDensity: 2 };

function backendFor(role: string) {
  return new FakeFetch()
    .on('POST /api/auth/login', { status: 200, body: tokens(1) })
    .on('POST /api/auth/refresh', { status: 200, body: tokens(2) })
    .on('POST /api/auth/logout', { status: 204 })
    .on('GET /api/auth/me', { status: 200, body: { id: 'u-1', email: 'me@crowdflow.dev', name: 'Me', roles: [role] } })
    .on('GET /api/venues', { status: 200, body: [venue] })
    .on('GET /api/venues/v-1', { status: 200, body: venue })
    .on('GET /api/venues/v-1/zones', { status: 200, body: [zone] })
    .on('GET /api/venues/v-1/exits', { status: 200, body: [] })
    .on('GET /api/venues/v-1/connections', { status: 200, body: [] })
    .on('GET /api/venues/v-1/route-check', { status: 200, body: { valid: false, zonesWithoutExit: ['z-a'] } })
    .on('GET /api/auth/users', {
      status: 200,
      body: [
        { id: 'u-1', email: 'me@crowdflow.dev', fullName: 'Me', roles: ['SUPER_ADMIN'], active: true, createdAt: '' },
        { id: 'u-2', email: 'op@crowdflow.dev', fullName: 'Operator', roles: ['EMERGENCY_OPERATOR'], active: true, createdAt: '' },
      ],
    });
}

async function renderSignedIn(role: string, backend = backendFor(role)) {
  const storage = new MemoryTokenStorage();
  await storage.save('refresh-1');
  const services = createServices({ authUrl: 'http://auth.test', venueUrl: 'http://venue.test', tokenStorage: storage, fetch: backend.fetch });
  render(<App services={services} />);
  await screen.findByText('Stadium');
  return { backend, storage };
}

describe('CrowdFlow mobile', () => {
  it('signs in and lists the venues', async () => {
    const backend = backendFor('VENUE_ADMIN');
    const services = createServices({ authUrl: 'http://auth.test', venueUrl: 'http://venue.test', tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    render(<App services={services} />);

    fireEvent.changeText(await screen.findByLabelText('Email'), 'me@crowdflow.dev');
    fireEvent.changeText(screen.getByLabelText('Password'), 'secret');
    fireEvent.press(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Stadium')).toBeTruthy();
    expect(screen.getByText('New venue')).toBeTruthy();
  });

  it('shows the login error', async () => {
    const backend = new FakeFetch().on('POST /api/auth/login', { status: 401, body: { detail: 'Bad credentials' } });
    const services = createServices({ authUrl: 'http://a.test', venueUrl: 'http://v.test', tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    render(<App services={services} />);

    fireEvent.changeText(await screen.findByLabelText('Email'), 'x@y.co');
    fireEvent.changeText(screen.getByLabelText('Password'), 'nope');
    fireEvent.press(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Wrong email or password.')).toBeTruthy();
  });

  it('lets an Emergency Operator read but not change', async () => {
    await renderSignedIn('EMERGENCY_OPERATOR');
    expect(screen.queryByText('New venue')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Users' })).toBeNull();
  });

  it('creates a venue', async () => {
    const backend = backendFor('VENUE_ADMIN').on('POST /api/venues', { status: 201, body: { ...venue, id: 'v-2', name: 'Library' } });
    await renderSignedIn('VENUE_ADMIN', backend);

    fireEvent.changeText(screen.getByLabelText('Name'), 'Library');
    fireEvent.changeText(screen.getByLabelText('Capacity'), '200');
    fireEvent.press(screen.getByRole('button', { name: 'Create venue' }));

    expect(await screen.findByText('Library')).toBeTruthy();
    expect(backend.callsTo('POST /api/venues')[0]?.body).toEqual({ name: 'Library', address: '', capacity: 200 });
  });

  it('opens a venue, flags zones without exit and validates a new zone', async () => {
    await renderSignedIn('VENUE_ADMIN');

    fireEvent.press(screen.getByText('Stadium'));
    expect(await screen.findByText('1 zone without a path to an exit')).toBeTruthy();
    expect(screen.getByText('No exit path')).toBeTruthy();

    fireEvent.changeText(screen.getByLabelText('Zone name'), 'Hall');
    fireEvent.changeText(screen.getByLabelText('Zone capacity'), '500');
    fireEvent.changeText(screen.getByLabelText('Area (m²)'), '100');
    fireEvent.press(screen.getByRole('button', { name: 'Add zone' }));

    expect(await screen.findByText(/Only 400 people/)).toBeTruthy();
  });

  it('adds an exit to a zone', async () => {
    const backend = backendFor('VENUE_ADMIN').on('POST /api/venues/v-1/exits', {
      status: 201,
      body: { id: 'e-1', venueId: 'v-1', zoneId: 'z-a', name: 'Gate 1', capacityPerMinute: 60 },
    });
    await renderSignedIn('VENUE_ADMIN', backend);
    fireEvent.press(screen.getByText('Stadium'));
    await screen.findByText('Exits');

    fireEvent.press(screen.getByLabelText('Exit zone: North stand'));
    fireEvent.changeText(screen.getByLabelText('Exit name'), 'Gate 1');
    fireEvent.changeText(screen.getByLabelText('People per minute'), '60');
    fireEvent.press(screen.getByRole('button', { name: 'Add exit' }));

    expect(await screen.findByText('Gate 1')).toBeTruthy();
    expect(backend.callsTo('POST /api/venues/v-1/exits')[0]?.body).toEqual({ zoneId: 'z-a', name: 'Gate 1', capacityPerMinute: 60 });
  });

  it('lets the Super Admin disable a user and protects their own role', async () => {
    const backend = backendFor('SUPER_ADMIN').on('PATCH /api/auth/users/u-2', {
      status: 200,
      body: { id: 'u-2', email: 'op@crowdflow.dev', fullName: 'Operator', roles: ['EMERGENCY_OPERATOR'], active: false, createdAt: '' },
    });
    await renderSignedIn('SUPER_ADMIN', backend);

    fireEvent.press(screen.getByRole('button', { name: 'Users' }));
    expect(await screen.findByText('op@crowdflow.dev')).toBeTruthy();
    expect(screen.getByLabelText('Super Admin for me@crowdflow.dev')).toBeDisabled();

    fireEvent.press(screen.getByRole('button', { name: 'Disable op@crowdflow.dev' }));
    expect(await screen.findByRole('button', { name: 'Enable op@crowdflow.dev' })).toBeTruthy();
  });

  it('signs out', async () => {
    const { storage } = await renderSignedIn('VENUE_ADMIN');
    fireEvent.press(screen.getByRole('button', { name: 'Sign out' }));
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeTruthy();
    await waitFor(async () => expect(await storage.load()).toBeNull());
  });
});

describe('secure token storage', () => {
  it('keeps the refresh token in the secure store', async () => {
    await secureTokenStorage.save('refresh-9');
    expect(await secureTokenStorage.load()).toBe('refresh-9');
    await secureTokenStorage.clear();
    expect(await secureTokenStorage.load()).toBeNull();
  });
});
