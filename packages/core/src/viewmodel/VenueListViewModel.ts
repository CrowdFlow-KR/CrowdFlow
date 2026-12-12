import type { VenueRepository } from '../model/repositories';
import type { NewVenue, Venue } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface VenueListState {
  venues: Venue[];
  loading: boolean;
  saving: boolean;
  error: string | null;
}

/** Venue list and creation (RF-06). */
export class VenueListViewModel extends ViewModel<VenueListState> {
  constructor(private readonly venues: VenueRepository) {
    super({ venues: [], loading: false, saving: false, error: null });
  }

  async load(): Promise<void> {
    this.setState({ loading: true, error: null });
    try {
      const venues = await this.venues.list();
      this.setState({ venues: sortByName(venues), loading: false });
    } catch (error) {
      this.setState({ loading: false, error: messageOf(error) });
    }
  }

  /** Returns true when the venue was created, so the view can clear its form. */
  async create(input: NewVenue): Promise<boolean> {
    const problem = validateVenue(input);
    if (problem) {
      this.setState({ error: problem });
      return false;
    }
    this.setState({ saving: true, error: null });
    try {
      const venue = await this.venues.create({ ...input, name: input.name.trim(), address: input.address.trim() });
      this.setState({ venues: sortByName([...this.getState().venues, venue]), saving: false });
      return true;
    } catch (error) {
      this.setState({ saving: false, error: messageOf(error) });
      return false;
    }
  }

  async remove(id: string): Promise<void> {
    this.setState({ error: null });
    try {
      await this.venues.remove(id);
      this.setState({ venues: this.getState().venues.filter((venue) => venue.id !== id) });
    } catch (error) {
      this.setState({ error: messageOf(error) });
    }
  }
}

export function validateVenue(input: NewVenue): string | null {
  if (!input.name.trim()) return 'The venue needs a name.';
  if (!Number.isInteger(input.capacity) || input.capacity <= 0) return 'Capacity must be a whole number above 0.';
  return null;
}

function sortByName(venues: Venue[]): Venue[] {
  return [...venues].sort((a, b) => a.name.localeCompare(b.name));
}
