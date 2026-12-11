import type { VenueRepository } from '../model/repositories';
import type { Connection, Exit, NewConnection, NewExit, NewZone, RouteCheck, Venue, Zone } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface VenueDetailState {
  venue: Venue | null;
  zones: Zone[];
  exits: Exit[];
  connections: Connection[];
  routeCheck: RouteCheck | null;
  loading: boolean;
  saving: boolean;
  error: string | null;
}

/** Layout of one venue: zones (RF-08), exits (RF-09) and the zone graph with its check (RF-10). */
export class VenueDetailViewModel extends ViewModel<VenueDetailState> {
  constructor(
    private readonly venues: VenueRepository,
    private readonly venueId: string,
  ) {
    super({
      venue: null,
      zones: [],
      exits: [],
      connections: [],
      routeCheck: null,
      loading: false,
      saving: false,
      error: null,
    });
  }

  async load(): Promise<void> {
    this.setState({ loading: true, error: null });
    try {
      const [venue, zones, exits, connections, routeCheck] = await Promise.all([
        this.venues.get(this.venueId),
        this.venues.zones(this.venueId),
        this.venues.exits(this.venueId),
        this.venues.connections(this.venueId),
        this.venues.routeCheck(this.venueId),
      ]);
      this.setState({ venue, zones, exits, connections, routeCheck, loading: false });
    } catch (error) {
      this.setState({ loading: false, error: messageOf(error) });
    }
  }

  /** People that can still be assigned to new zones (the API rejects more with 422). */
  get remainingCapacity(): number {
    const { venue, zones } = this.getState();
    if (!venue) return 0;
    return venue.capacity - zones.reduce((sum, zone) => sum + zone.capacity, 0);
  }

  /** One line for the evacuation route check (RF-10). */
  get routeSummary(): string {
    const check = this.getState().routeCheck;
    if (!check) return 'Route check pending';
    if (check.valid) return 'Every zone reaches an exit';
    const count = check.zonesWithoutExit.length;
    return `${count} ${count === 1 ? 'zone' : 'zones'} without a path to an exit`;
  }

  zoneName(zoneId: string): string {
    return this.getState().zones.find((zone) => zone.id === zoneId)?.name ?? 'Unknown zone';
  }

  isZoneWithoutExit(zoneId: string): boolean {
    return this.getState().routeCheck?.zonesWithoutExit.includes(zoneId) ?? false;
  }

  addZone(zone: NewZone): Promise<boolean> {
    const problem = this.validateZone(zone);
    return this.save(problem, async () => {
      const created = await this.venues.addZone(this.venueId, { ...zone, name: zone.name.trim() });
      this.setState({ zones: [...this.getState().zones, created] });
    });
  }

  addExit(exit: NewExit): Promise<boolean> {
    let problem: string | null = null;
    if (!exit.zoneId) problem = 'Choose the zone the exit belongs to.';
    else if (!exit.name.trim()) problem = 'The exit needs a name.';
    else if (!isPositiveInteger(exit.capacityPerMinute)) problem = 'People per minute must be above 0.';
    return this.save(problem, async () => {
      const created = await this.venues.addExit(this.venueId, { ...exit, name: exit.name.trim() });
      this.setState({ exits: [...this.getState().exits, created] });
    });
  }

  addConnection(connection: NewConnection): Promise<boolean> {
    let problem: string | null = null;
    if (!connection.fromZoneId || !connection.toZoneId) problem = 'Choose both zones.';
    else if (connection.fromZoneId === connection.toZoneId) problem = 'A zone cannot connect to itself.';
    else if (!(connection.distanceMeters > 0) || !(connection.widthMeters > 0))
      problem = 'Distance and width must be above 0.';
    else if (this.isConnected(connection.fromZoneId, connection.toZoneId)) problem = 'These zones are already connected.';
    return this.save(problem, async () => {
      const created = await this.venues.addConnection(this.venueId, connection);
      this.setState({ connections: [...this.getState().connections, created] });
    });
  }

  private validateZone(zone: NewZone): string | null {
    if (!zone.name.trim()) return 'The zone needs a name.';
    if (!isPositiveInteger(zone.capacity)) return 'Capacity must be a whole number above 0.';
    if (zone.capacity > this.remainingCapacity)
      return `Only ${this.remainingCapacity} people of the venue capacity are left for new zones.`;
    if (!(zone.areaSquareMeters > 0)) return 'Area must be above 0 m².';
    if (!isPositiveInteger(zone.alertThresholdPercent) || zone.alertThresholdPercent > 100)
      return 'The alert threshold is a percentage from 1 to 100.';
    return null;
  }

  private isConnected(a: string, b: string): boolean {
    return this.getState().connections.some(
      (c) => (c.fromZoneId === a && c.toZoneId === b) || (c.fromZoneId === b && c.toZoneId === a),
    );
  }

  /** Runs a change, then refreshes the route check, which depends on zones, exits and connections. */
  private async save(problem: string | null, change: () => Promise<void>): Promise<boolean> {
    if (problem) {
      this.setState({ error: problem });
      return false;
    }
    this.setState({ saving: true, error: null });
    try {
      await change();
      const routeCheck = await this.venues.routeCheck(this.venueId);
      this.setState({ routeCheck, saving: false });
      return true;
    } catch (error) {
      this.setState({ saving: false, error: messageOf(error) });
      return false;
    }
  }
}

function isPositiveInteger(value: number): boolean {
  return Number.isInteger(value) && value > 0;
}
