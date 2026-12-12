import type { TokenStorage } from '@crowdflow/core';

const KEY = 'crowdflow.refreshToken';

/**
 * Browser storage for the refresh token. localStorage is readable by any script on the page,
 * so the app must not load third-party scripts; the token rotates on every use and a reused
 * token closes every session of the user (auth ADR-8).
 */
export class LocalTokenStorage implements TokenStorage {
  async load() {
    try {
      return localStorage.getItem(KEY);
    } catch {
      return null; // private mode or storage disabled: the user signs in again
    }
  }
  async save(refreshToken: string) {
    try {
      localStorage.setItem(KEY, refreshToken);
    } catch {
      // ignore: the session still works until the tab is closed
    }
  }
  async clear() {
    try {
      localStorage.removeItem(KEY);
    } catch {
      // ignore
    }
  }
}
