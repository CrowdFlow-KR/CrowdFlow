import { HttpClient, type Fetch } from './model/http';
import { UserRepository, VenueRepository } from './model/repositories';
import { SessionService, type TokenStorage } from './model/session';
import { SessionViewModel } from './viewmodel/SessionViewModel';

export interface PlatformConfig {
  /** Base URL of the auth service (locally :8081; in AWS the API Gateway, same as venueUrl). */
  authUrl: string;
  /** Base URL of the venue service (locally :8082). */
  venueUrl: string;
  tokenStorage: TokenStorage;
  fetch?: Fetch;
}

export interface Services {
  session: SessionService;
  sessionViewModel: SessionViewModel;
  users: UserRepository;
  venues: VenueRepository;
}

/** Composition root: each app (web, desktop, mobile) only supplies its URLs and token storage. */
export function createServices(config: PlatformConfig): Services {
  const fetchFn: Fetch = config.fetch ?? ((input, init) => globalThis.fetch(input, init));
  const authHttp = new HttpClient(config.authUrl, fetchFn);
  const venueHttp = new HttpClient(config.venueUrl, fetchFn);
  const session = new SessionService(authHttp, config.tokenStorage);
  authHttp.useTokens(session);
  venueHttp.useTokens(session);
  return {
    session,
    sessionViewModel: new SessionViewModel(session),
    users: new UserRepository(authHttp),
    venues: new VenueRepository(venueHttp),
  };
}
