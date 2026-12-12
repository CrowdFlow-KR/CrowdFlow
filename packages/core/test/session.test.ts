import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createServices, MemoryTokenStorage, LoginViewModel, ApiError, HttpClient } from '../src';
import { FakeFetch, admin, tokens } from './fakeFetch';

const AUTH = 'http://auth.test';
const VENUE = 'http://venue.test';

describe('session', () => {
  let backend: FakeFetch;
  let storage: MemoryTokenStorage;

  beforeEach(() => {
    backend = new FakeFetch()
      .on('POST /api/auth/login', { status: 200, body: tokens(1) })
      .on('GET /api/auth/me', { status: 200, body: admin })
      .on('POST /api/auth/logout', { status: 204 });
    storage = new MemoryTokenStorage();
  });

  const services = () => createServices({ authUrl: AUTH, venueUrl: VENUE, tokenStorage: storage, fetch: backend.fetch });

  it('logs in, keeps only the refresh token and sends the access token as Bearer', async () => {
    const { session } = services();

    const user = await session.login('admin@crowdflow.dev', 'secret');

    expect(user.email).toBe('admin@crowdflow.dev');
    expect(await storage.load()).toBe('refresh-1');
    expect(backend.callsTo('POST /api/auth/login')[0]?.authorization).toBeNull();
    expect(backend.callsTo('GET /api/auth/me')[0]?.authorization).toBe('Bearer access-1');
  });

  it('renews the access token once on a 401 and repeats the call', async () => {
    let refreshes = 0;
    backend
      .on('POST /api/auth/refresh', () => ({ status: 200, body: tokens(++refreshes + 1) }))
      .on('GET /api/venues', (call) =>
        call.authorization === 'Bearer access-2' ? { status: 200, body: [] } : { status: 401, body: { detail: 'expired' } },
      );
    const { session, venues } = services();
    await session.login('admin@crowdflow.dev', 'secret');

    // Two calls fail at the same time: they must share a single refresh (refresh tokens work once).
    await Promise.all([venues.list(), venues.list()]);

    expect(refreshes).toBe(1);
    expect(backend.callsTo('POST /api/auth/refresh')[0]?.body).toEqual({ refreshToken: 'refresh-1' });
    expect(await storage.load()).toBe('refresh-2');
  });

  it('ends the session when the refresh token is rejected', async () => {
    backend
      .on('POST /api/auth/refresh', { status: 401, body: { detail: 'Refresh token reused' } })
      .on('GET /api/venues', { status: 401 });
    const { session, venues, sessionViewModel } = services();
    await session.login('admin@crowdflow.dev', 'secret');
    sessionViewModel.signedIn(admin as never);

    await expect(venues.list()).rejects.toBeInstanceOf(ApiError);

    expect(await storage.load()).toBeNull();
    expect(sessionViewModel.getState().status).toBe('signedOut');
    expect(sessionViewModel.getState().notice).toMatch(/expired/);
  });

  it('restores a stored session at start', async () => {
    await storage.save('refresh-1');
    backend.on('POST /api/auth/refresh', { status: 200, body: tokens(2) });
    const { sessionViewModel } = services();

    await sessionViewModel.start();

    expect(sessionViewModel.getState()).toMatchObject({ status: 'signedIn', user: { email: admin.email } });
    expect(sessionViewModel.canManageUsers).toBe(true);
  });

  it('starts signed out without a stored session', async () => {
    const { sessionViewModel } = services();
    await sessionViewModel.start();
    expect(sessionViewModel.getState().status).toBe('signedOut');
    expect(sessionViewModel.canConfigureVenues).toBe(false);
  });

  it('keeps the stored session when the server is unreachable at start', async () => {
    await storage.save('refresh-1');
    const offline = createServices({
      authUrl: AUTH,
      venueUrl: VENUE,
      tokenStorage: storage,
      fetch: () => Promise.reject(new TypeError('Failed to fetch')),
    });

    await offline.sessionViewModel.start();

    expect(offline.sessionViewModel.getState()).toMatchObject({ status: 'signedOut', notice: expect.stringMatching(/cannot be reached/) });
    expect(await storage.load()).toBe('refresh-1');
  });

  it('logs out locally and on the server', async () => {
    const { session, sessionViewModel } = services();
    await session.login('admin@crowdflow.dev', 'secret');

    await sessionViewModel.logout();

    expect(backend.callsTo('POST /api/auth/logout')[0]?.body).toEqual({ refreshToken: 'refresh-1' });
    expect(session.accessToken()).toBeNull();
    expect(await storage.load()).toBeNull();
  });
});

describe('LoginViewModel', () => {
  it('signs in with trimmed email and clears the password', async () => {
    const backend = new FakeFetch()
      .on('POST /api/auth/login', { status: 200, body: tokens(1) })
      .on('GET /api/auth/me', { status: 200, body: admin });
    const { session } = createServices({ authUrl: AUTH, venueUrl: VENUE, tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    const onSignedIn = vi.fn();
    const vm = new LoginViewModel(session, onSignedIn);

    expect(vm.canSubmit).toBe(false);
    vm.setEmail('  admin@crowdflow.dev ');
    vm.setPassword('secret');
    await vm.submit();

    expect(backend.callsTo('POST /api/auth/login')[0]?.body).toEqual({ email: 'admin@crowdflow.dev', password: 'secret' });
    expect(onSignedIn).toHaveBeenCalledWith(admin);
    expect(vm.getState()).toMatchObject({ password: '', submitting: false, error: null });
  });

  it('shows a clear message for wrong credentials', async () => {
    const backend = new FakeFetch().on('POST /api/auth/login', { status: 401, body: { detail: 'Bad credentials' } });
    const { session } = createServices({ authUrl: AUTH, venueUrl: VENUE, tokenStorage: new MemoryTokenStorage(), fetch: backend.fetch });
    const vm = new LoginViewModel(session, vi.fn());
    vm.setEmail('a@b.co');
    vm.setPassword('wrong');

    await vm.submit();

    expect(vm.getState().error).toBe('Wrong email or password.');
  });
});

describe('HttpClient', () => {
  it('uses the ProblemDetail title or the status text when there is no detail', async () => {
    const backend = new FakeFetch()
      .on('GET /a', { status: 409, body: { title: 'Conflict' } })
      .on('GET /b', { status: 500 });
    const http = new HttpClient('http://x.test/', backend.fetch);

    await expect(http.request('/a')).rejects.toThrow('Conflict');
    await expect(http.request('/b')).rejects.toMatchObject({ status: 500 });
  });
});
