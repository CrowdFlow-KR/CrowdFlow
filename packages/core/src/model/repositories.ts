import type { HttpClient } from './http';
import type {
  Connection,
  Exit,
  NewConnection,
  NewExit,
  NewUser,
  NewVenue,
  NewZone,
  RouteCheck,
  User,
  UserChanges,
  Venue,
  Zone,
} from './types';

/** Users and roles (RF-03, RF-04). Only a Super Admin may call it. */
export class UserRepository {
  constructor(private readonly http: HttpClient) {}

  list(): Promise<User[]> {
    return this.http.request('/api/auth/users');
  }

  create(user: NewUser): Promise<User> {
    return this.http.request('/api/auth/users', { method: 'POST', body: user });
  }

  update(id: string, changes: UserChanges): Promise<User> {
    return this.http.request(`/api/auth/users/${id}`, { method: 'PATCH', body: changes });
  }
}

/** Venues and their layout: zones, exits and the graph between zones (RF-06, RF-08..10). */
export class VenueRepository {
  constructor(private readonly http: HttpClient) {}

  list(): Promise<Venue[]> {
    return this.http.request('/api/venues');
  }

  get(id: string): Promise<Venue> {
    return this.http.request(`/api/venues/${id}`);
  }

  create(venue: NewVenue): Promise<Venue> {
    return this.http.request('/api/venues', { method: 'POST', body: venue });
  }

  remove(id: string): Promise<void> {
    return this.http.request(`/api/venues/${id}`, { method: 'DELETE' });
  }

  zones(venueId: string): Promise<Zone[]> {
    return this.http.request(`/api/venues/${venueId}/zones`);
  }

  addZone(venueId: string, zone: NewZone): Promise<Zone> {
    return this.http.request(`/api/venues/${venueId}/zones`, { method: 'POST', body: zone });
  }

  exits(venueId: string): Promise<Exit[]> {
    return this.http.request(`/api/venues/${venueId}/exits`);
  }

  addExit(venueId: string, exit: NewExit): Promise<Exit> {
    return this.http.request(`/api/venues/${venueId}/exits`, { method: 'POST', body: exit });
  }

  connections(venueId: string): Promise<Connection[]> {
    return this.http.request(`/api/venues/${venueId}/connections`);
  }

  addConnection(venueId: string, connection: NewConnection): Promise<Connection> {
    return this.http.request(`/api/venues/${venueId}/connections`, { method: 'POST', body: connection });
  }

  routeCheck(venueId: string): Promise<RouteCheck> {
    return this.http.request(`/api/venues/${venueId}/route-check`);
  }
}
