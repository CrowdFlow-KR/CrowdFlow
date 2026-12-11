import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';
import { createServices, type Services, type TokenStorage } from '@crowdflow/core';

const KEY = 'crowdflow.refreshToken';

/** Refresh token in the iOS Keychain / Android Keystore, never in plain app storage. */
export const secureTokenStorage: TokenStorage = {
  load: () => SecureStore.getItemAsync(KEY),
  save: (refreshToken) => SecureStore.setItemAsync(KEY, refreshToken),
  clear: () => SecureStore.deleteItemAsync(KEY),
};

/** Expo web build (used to check the native screens in a browser): there is no secure store. */
const webTokenStorage: TokenStorage = {
  load: async () => globalThis.localStorage?.getItem(KEY) ?? null,
  save: async (refreshToken) => globalThis.localStorage?.setItem(KEY, refreshToken),
  clear: async () => globalThis.localStorage?.removeItem(KEY),
};

/**
 * A phone cannot reach the laptop's "localhost": point EXPO_PUBLIC_AUTH_URL at the API Gateway
 * (AWS QA) or at http://10.0.2.2:8081 in the Android emulator. In AWS both services share one URL.
 */
export function createMobileServices(): Services {
  const authUrl = process.env.EXPO_PUBLIC_AUTH_URL ?? 'http://10.0.2.2:8081';
  return createServices({
    authUrl,
    venueUrl: process.env.EXPO_PUBLIC_VENUE_URL ?? (process.env.EXPO_PUBLIC_AUTH_URL ? authUrl : 'http://10.0.2.2:8082'),
    alertUrl: process.env.EXPO_PUBLIC_ALERT_URL ?? (process.env.EXPO_PUBLIC_AUTH_URL ? authUrl : 'http://10.0.2.2:8084'),
    tokenStorage: Platform.OS === 'web' ? webTokenStorage : secureTokenStorage,
  });
}
