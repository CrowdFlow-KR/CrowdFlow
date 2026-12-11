import { ApiError, type AccessTokenSource, type HttpClient } from './http';
import type { CurrentUser, Tokens } from './types';

/**
 * Where each platform keeps the refresh token between launches: localStorage on the web,
 * the OS keychain (Electron safeStorage) on desktop, Capacitor Preferences on mobile.
 */
export interface TokenStorage {
  load(): Promise<string | null>;
  save(refreshToken: string): Promise<void>;
  clear(): Promise<void>;
}

export class MemoryTokenStorage implements TokenStorage {
  private value: string | null = null;
  async load() {
    return this.value;
  }
  async save(refreshToken: string) {
    this.value = refreshToken;
  }
  async clear() {
    this.value = null;
  }
}

/**
 * Login, logout and session renewal (RF-01, RF-05). The access token stays in memory only;
 * the refresh token is persisted so the user stays signed in after a restart.
 */
export class SessionService implements AccessTokenSource {
  private access: string | null = null;
  private refresh: string | null = null;
  private pendingRefresh: Promise<boolean> | null = null;
  private onExpired: (() => void) | null = null;

  constructor(
    private readonly auth: HttpClient,
    private readonly storage: TokenStorage,
  ) {}

  /** Called when the session can no longer be renewed (expired, revoked or reused token). */
  onSessionExpired(listener: () => void): void {
    this.onExpired = listener;
  }

  accessToken(): string | null {
    return this.access;
  }

  async login(email: string, password: string): Promise<CurrentUser> {
    const tokens = await this.auth.request<Tokens>('/api/auth/login', {
      method: 'POST',
      body: { email, password },
      auth: false,
    });
    await this.keep(tokens);
    return this.currentUser();
  }

  /** Resumes the previous session from the stored refresh token, if it is still valid. */
  async restore(): Promise<CurrentUser | null> {
    this.refresh = await this.storage.load();
    if (!this.refresh) return null;
    if (!(await this.refreshAccessToken())) return null;
    return this.currentUser();
  }

  currentUser(): Promise<CurrentUser> {
    return this.auth.request<CurrentUser>('/api/auth/me');
  }

  /** Single flight: parallel 401s share one refresh, because each refresh token works only once. */
  refreshAccessToken(): Promise<boolean> {
    if (!this.pendingRefresh) {
      this.pendingRefresh = this.doRefresh().finally(() => {
        this.pendingRefresh = null;
      });
    }
    return this.pendingRefresh;
  }

  async logout(): Promise<void> {
    const token = this.refresh;
    await this.forget();
    if (token) {
      // Best effort: the local session is already gone even if the server is unreachable.
      await this.auth
        .request<void>('/api/auth/logout', { method: 'POST', body: { refreshToken: token }, auth: false })
        .catch(() => undefined);
    }
  }

  private async doRefresh(): Promise<boolean> {
    if (!this.refresh) return false;
    try {
      const tokens = await this.auth.request<Tokens>('/api/auth/refresh', {
        method: 'POST',
        body: { refreshToken: this.refresh },
        auth: false,
      });
      await this.keep(tokens);
      return true;
    } catch (error) {
      if (error instanceof ApiError && error.status === 0) throw error; // offline: keep the session
      await this.forget();
      this.onExpired?.();
      return false;
    }
  }

  private async keep(tokens: Tokens): Promise<void> {
    this.access = tokens.accessToken;
    this.refresh = tokens.refreshToken;
    await this.storage.save(tokens.refreshToken);
  }

  private async forget(): Promise<void> {
    this.access = null;
    this.refresh = null;
    await this.storage.clear();
  }
}
