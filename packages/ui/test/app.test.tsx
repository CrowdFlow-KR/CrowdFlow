import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryTokenStorage, createServices } from '@crowdflow/core';
import { CrowdFlowApp } from '../src';
import { FakeFetch, tokens } from '../../core/test/fakeFetch';

const venue = { id: 'v-1', name: 'Stadium', address: 'Quito', capacity: 1000, createdAt: '2026-11-30T00:00:00Z' };
const zone = { id: 'z-a', venueId: 'v-1', name: 'North stand', capacity: 600, areaSquareMeters: 300, alertThresholdPercent: 80, alertOccupancy: 480, maxDensity: 2 };

function userWith(role: string) {
  return { id: 'u-1', email: 'me@crowdflow.dev', name: 'Me', roles: [role] };
}

function backendFor(role: string) {
  return new FakeFetch()
    .on('POST /api/auth/login', { status: 200, body: tokens(1) })
    .on('POST /api/auth/refresh', { status: 200, body: tokens(2) })
    .on('POST /api/auth/logout', { status: 204 })
    .on('GET /api/auth/me', { status: 200, body: userWith(role) })
    .on('GET /api/venues', { status: 200, body: [venue] })
    .on('GET /api/venues/v-1', { status: 200, body: venue })
    .on('GET /api/venues/v-1/zones', { status: 200, body: [zone] })
    .on('GET /api/venues/v-1/exits', { status: 200, body: [] })
    .on('GET /api/venues/v-1/connections', { status: 200, body: [] })
    .on('GET /api/venues/v-1/route-check', { status: 200, body: { valid: false, zonesWithoutExit: ['z-a'] } })
    .on('GET /api/alerts', { status: 200, body: [] })
    .on('GET /api/auth/users', {
      status: 200,
      body: [
        { id: 'u-1', email: 'me@crowdflow.dev', fullName: 'Me', roles: ['SUPER_ADMIN'], active: true, createdAt: '' },
        { id: 'u-2', email: 'op@crowdflow.dev', fullName: 'Operator', roles: ['EMERGENCY_OPERATOR'], active: true, createdAt: '' },
      ],
    });
}

async function renderSignedIn(role: string, path = '/venues', backend = backendFor(role)) {
  const storage = new MemoryTokenStorage();
  await storage.save('refresh-1');
  const services = createServices({ authUrl: 'http://auth.test', venueUrl: 'http://venue.test', tokenStorage: storage, fetch: backend.fetch });
  render(<CrowdFlowApp services={services} router="memory" initialPath={path} />);
  return { backend, storage };
}

describe('CrowdFlow app', () => {
  it('signs in and opens the venue list', async () => {
    const backend = backendFor('VENUE_ADMIN');
    const services = createServices({ authUrl: 'http://auth.test', venueUrl: 'http://venue.test', tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    render(<CrowdFlowApp services={services} router="memory" />);
    const user = userEvent.setup();

    const signIn = await screen.findByRole('button', { name: 'Sign in' });
    expect(signIn).toBeDisabled();
    await user.type(screen.getByLabelText('Email'), 'me@crowdflow.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(signIn);

    expect(await screen.findByRole('heading', { name: 'Venues' })).toBeInTheDocument();
    expect(await screen.findByText('Stadium')).toBeInTheDocument();
  });

  it('shows the login error', async () => {
    const backend = new FakeFetch().on('POST /api/auth/login', { status: 401, body: { detail: 'Bad credentials' } });
    const services = createServices({ authUrl: 'http://a.test', venueUrl: 'http://v.test', tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    render(<CrowdFlowApp services={services} router="memory" />);
    const user = userEvent.setup();

    await user.type(await screen.findByLabelText('Email'), 'x@y.co');
    await user.type(screen.getByLabelText('Password'), 'nope');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password.');
  });

  it('gives the Super Admin the Users screen and the venue form', async () => {
    await renderSignedIn('SUPER_ADMIN');

    expect(await screen.findByRole('link', { name: 'Users' })).toBeInTheDocument();
    expect(await screen.findByRole('form', { name: 'New venue' })).toBeInTheDocument();
  });

  it('lets an Emergency Operator read venues but not change them', async () => {
    await renderSignedIn('EMERGENCY_OPERATOR');

    expect(await screen.findByText('Stadium')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Users' })).not.toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'New venue' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Delete/ })).not.toBeInTheDocument();
  });

  it('creates a venue', async () => {
    const backend = backendFor('VENUE_ADMIN').on('POST /api/venues', { status: 201, body: { ...venue, id: 'v-2', name: 'Library' } });
    await renderSignedIn('VENUE_ADMIN', '/venues', backend);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'New venue' });

    await user.type(within(form).getByLabelText('Name'), 'Library');
    await user.type(within(form).getByLabelText(/Capacity/), '200');
    await user.click(within(form).getByRole('button', { name: 'Create venue' }));

    expect(await screen.findByText('Library')).toBeInTheDocument();
    expect(backend.callsTo('POST /api/venues')[0]?.body).toEqual({ name: 'Library', address: '', capacity: 200 });
  });

  it('shows zones without a path to an exit and validates new zones', async () => {
    await renderSignedIn('VENUE_ADMIN', '/venues/v-1');
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { name: 'Stadium' })).toBeInTheDocument();
    expect(screen.getByText('1 zone without a path to an exit')).toBeInTheDocument();
    expect(screen.getByText('No path to an exit')).toBeInTheDocument();

    const form = screen.getByRole('form', { name: 'New zone' });
    await user.type(within(form).getByLabelText('Zone name'), 'Hall');
    await user.type(within(form).getByLabelText('Capacity'), '500');
    await user.type(within(form).getByLabelText('Area (m²)'), '100');
    await user.click(within(form).getByRole('button', { name: 'Add zone' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Only 400 people');
  });

  it('lets the Super Admin disable a user and protects their own account', async () => {
    const backend = backendFor('SUPER_ADMIN').on('PATCH /api/auth/users/u-2', {
      status: 200,
      body: { id: 'u-2', email: 'op@crowdflow.dev', fullName: 'Operator', roles: ['EMERGENCY_OPERATOR'], active: false, createdAt: '' },
    });
    await renderSignedIn('SUPER_ADMIN', '/users', backend);
    const user = userEvent.setup();

    expect(await screen.findByText('op@crowdflow.dev')).toBeInTheDocument();
    expect(screen.getByLabelText('Super Admin for me@crowdflow.dev')).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Disable' }));

    expect(await screen.findByRole('button', { name: 'Enable' })).toBeInTheDocument();
    expect(backend.callsTo('PATCH /api/auth/users/u-2')[0]?.body).toEqual({ active: false });
  });

  it('signs out', async () => {
    const { storage } = await renderSignedIn('VENUE_ADMIN');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Sign out' }));

    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
    expect(await storage.load()).toBeNull();
  });
});

describe('venue layout forms', () => {
  it('adds an exit and connects two zones', async () => {
    const hall = { ...zone, id: 'z-b', name: 'Hall', capacity: 300 };
    const backend = backendFor('VENUE_ADMIN')
      .on('GET /api/venues/v-1/zones', { status: 200, body: [zone, hall] })
      .on('POST /api/venues/v-1/exits', { status: 201, body: { id: 'e-1', venueId: 'v-1', zoneId: 'z-b', name: 'Gate 1', capacityPerMinute: 60 } })
      .on('POST /api/venues/v-1/connections', { status: 201, body: { id: 'c-1', venueId: 'v-1', fromZoneId: 'z-a', toZoneId: 'z-b', distanceMeters: 20, widthMeters: 3 } });
    await renderSignedIn('VENUE_ADMIN', '/venues/v-1', backend);
    const user = userEvent.setup();

    const exitForm = await screen.findByRole('form', { name: 'New exit' });
    await user.selectOptions(within(exitForm).getByLabelText('Zone'), 'z-b');
    await user.type(within(exitForm).getByLabelText('Exit name'), 'Gate 1');
    await user.type(within(exitForm).getByLabelText('People per minute'), '60');
    await user.click(within(exitForm).getByRole('button', { name: 'Add exit' }));
    expect(await screen.findByText('60 people/min')).toBeInTheDocument();

    backend.on('GET /api/venues/v-1/route-check', { status: 200, body: { valid: true, zonesWithoutExit: [] } });
    const linkForm = screen.getByRole('form', { name: 'New connection' });
    await user.selectOptions(within(linkForm).getByLabelText('From'), 'z-a');
    await user.selectOptions(within(linkForm).getByLabelText('To'), 'z-b');
    await user.type(within(linkForm).getByLabelText('Distance (m)'), '20');
    await user.type(within(linkForm).getByLabelText('Width (m)'), '3');
    await user.click(within(linkForm).getByRole('button', { name: 'Connect' }));

    expect(await screen.findByText('North stand ↔ Hall')).toBeInTheDocument();
    expect(screen.getByText('Every zone reaches an exit')).toBeInTheDocument();
  });

  it('adds a zone that fits', async () => {
    const backend = backendFor('VENUE_ADMIN').on('POST /api/venues/v-1/zones', {
      status: 201,
      body: { ...zone, id: 'z-b', name: 'Hall', capacity: 300 },
    });
    await renderSignedIn('VENUE_ADMIN', '/venues/v-1', backend);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'New zone' });

    await user.type(within(form).getByLabelText('Zone name'), 'Hall');
    await user.type(within(form).getByLabelText('Capacity'), '300');
    await user.type(within(form).getByLabelText('Area (m²)'), '150');
    await user.click(within(form).getByRole('button', { name: 'Add zone' }));

    expect(await screen.findByRole('cell', { name: 'Hall' })).toBeInTheDocument();
    expect(screen.getByText('100')).toBeInTheDocument(); // left for new zones
    await waitFor(() => expect(within(form).getByLabelText('Zone name')).toHaveValue('')); // ready for the next one
  });

  it('keeps what the user types while the route check of the last zone is still loading', async () => {
    let added = false;
    let release: () => void = () => {};
    const routeCheckDone = new Promise<void>((resolve) => (release = resolve));
    const backend = backendFor('VENUE_ADMIN')
      .on('POST /api/venues/v-1/zones', () => {
        added = true;
        return { status: 201, body: { ...zone, id: 'z-b', name: 'Hall', capacity: 300 } };
      })
      .on('GET /api/venues/v-1/route-check', async () => {
        if (added) await routeCheckDone; // a slow network: the check answers after the user moved on
        return { status: 200, body: { valid: false, zonesWithoutExit: ['z-a'] } };
      });
    await renderSignedIn('VENUE_ADMIN', '/venues/v-1', backend);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'New zone' });
    const zoneName = within(form).getByLabelText('Zone name');

    await user.type(zoneName, 'Hall');
    await user.type(within(form).getByLabelText('Capacity'), '300');
    await user.type(within(form).getByLabelText('Area (m²)'), '150');
    await user.click(within(form).getByRole('button', { name: 'Add zone' }));
    expect(await screen.findByRole('cell', { name: 'Hall' })).toBeInTheDocument();

    await user.clear(zoneName);
    await user.type(zoneName, 'Gate');
    release();

    // Once the add finishes the form is left as the user has it: nothing they typed is wiped.
    await waitFor(() => expect(within(form).getByRole('button', { name: 'Add zone' })).toBeEnabled());
    expect(zoneName).toHaveValue('Gate');
    expect(within(form).getByLabelText('Capacity')).toHaveValue('300');
  });
});

describe('crowd alerts', () => {
  it('an operator reports a head count, sees the alert and the saga answer, then resolves it', async () => {
    const alert = {
      id: 'a-1', venueId: 'v-1', zoneId: 'z-a', zoneName: 'North stand', severity: 'WARNING', occupancy: 500, capacity: 600,
      message: '', status: 'OPEN', notificationStatus: 'SENT', openedAt: '', acknowledgedBy: null, acknowledgedAt: null, resolvedAt: null,
    };
    const backend = backendFor('EMERGENCY_OPERATOR')
      .on('POST /api/alerts/occupancy', { status: 201, body: alert })
      .on('POST /api/alerts/a-1/acknowledge', { status: 200, body: { ...alert, status: 'ACKNOWLEDGED', acknowledgedBy: 'me@crowdflow.dev' } })
      .on('POST /api/alerts/a-1/resolve', { status: 200, body: { ...alert, status: 'RESOLVED' } });
    await renderSignedIn('EMERGENCY_OPERATOR', '/venues/v-1', backend);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Head count' });
    expect(screen.getByText('No active alerts.')).toBeInTheDocument();

    await user.selectOptions(within(form).getByLabelText('Zone'), 'z-a');
    await user.type(within(form).getByLabelText('People counted'), '500');
    await user.click(within(form).getByRole('button', { name: 'Report' }));

    const list = await screen.findByRole('list', { name: 'Active alerts' });
    expect(within(list).getByText('WARNING')).toBeInTheDocument();
    expect(within(list).getByText(/Notified/)).toBeInTheDocument();
    expect(backend.callsTo('POST /api/alerts/occupancy')[0]?.body).toEqual({ venueId: 'v-1', zoneId: 'z-a', occupancy: 500 });

    await user.click(within(list).getByRole('button', { name: 'Acknowledge' }));
    expect(await within(list).findByText(/Acknowledged by me@crowdflow.dev/)).toBeInTheDocument();

    await user.click(within(list).getByRole('button', { name: 'Resolve' }));
    expect(await screen.findByText('No active alerts.')).toBeInTheDocument();
  });
});

describe('user management', () => {
  it('creates a user with the chosen roles and changes roles from the table', async () => {
    const backend = backendFor('SUPER_ADMIN')
      .on('POST /api/auth/users', (call) => ({ status: 201, body: { id: 'u-3', active: true, createdAt: '', ...(call.body as object) } }))
      .on('PATCH /api/auth/users/u-2', (call) => ({
        status: 200,
        body: { id: 'u-2', email: 'op@crowdflow.dev', fullName: 'Operator', active: true, createdAt: '', ...(call.body as object) },
      }));
    await renderSignedIn('SUPER_ADMIN', '/users', backend);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'New user' });

    await user.type(within(form).getByLabelText('Full name'), 'Vera Admin');
    await user.type(within(form).getByLabelText('Email'), 'vera@crowdflow.dev');
    await user.type(within(form).getByLabelText(/Temporary password/), 'longenough');
    await user.click(within(form).getByLabelText('Venue Administrator'));
    await user.click(within(form).getByLabelText('Emergency Operator'));
    await user.click(within(form).getByRole('button', { name: 'Create user' }));

    expect(await screen.findByText('vera@crowdflow.dev')).toBeInTheDocument();
    expect(backend.callsTo('POST /api/auth/users')[0]?.body).toMatchObject({ roles: ['VENUE_ADMIN'] });

    await user.click(screen.getByLabelText('Venue Administrator for op@crowdflow.dev'));
    expect(backend.callsTo('PATCH /api/auth/users/u-2')[0]?.body).toEqual({ roles: ['EMERGENCY_OPERATOR', 'VENUE_ADMIN'] });
  });
});
