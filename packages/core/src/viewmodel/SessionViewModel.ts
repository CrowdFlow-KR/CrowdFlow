import { canConfigureVenues, canManageUsers } from '../model/permissions';
import type { SessionService } from '../model/session';
import type { CurrentUser } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface SessionState {
  status: 'loading' | 'signedOut' | 'signedIn';
  user: CurrentUser | null;
  notice: string | null;
}

/** Who is signed in and what they may do. Shared by every screen. */
export class SessionViewModel extends ViewModel<SessionState> {
  constructor(private readonly session: SessionService) {
    super({ status: 'loading', user: null, notice: null });
    session.onSessionExpired(() =>
      this.setState({ status: 'signedOut', user: null, notice: 'Your session expired. Sign in again.' }),
    );
  }

  async start(): Promise<void> {
    try {
      const user = await this.session.restore();
      this.setState(user ? { status: 'signedIn', user } : { status: 'signedOut', user: null });
    } catch (error) {
      this.setState({ status: 'signedOut', user: null, notice: messageOf(error) });
    }
  }

  signedIn(user: CurrentUser): void {
    this.setState({ status: 'signedIn', user, notice: null });
  }

  async logout(): Promise<void> {
    await this.session.logout();
    this.setState({ status: 'signedOut', user: null, notice: null });
  }

  get canManageUsers(): boolean {
    return canManageUsers(this.getState().user?.roles ?? []);
  }

  get canConfigureVenues(): boolean {
    return canConfigureVenues(this.getState().user?.roles ?? []);
  }
}
