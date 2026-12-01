import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { Preferences } from '@capacitor/preferences';
import { createServices, type TokenStorage } from '@crowdflow/core';
import { CrowdFlowApp } from '@crowdflow/ui';
import '@crowdflow/ui/styles.css';

const KEY = 'crowdflow.refreshToken';

/** App-private storage (Android SharedPreferences / iOS UserDefaults), not shared with other apps. */
const tokenStorage: TokenStorage = {
  load: async () => (await Preferences.get({ key: KEY })).value,
  save: (refreshToken) => Preferences.set({ key: KEY, value: refreshToken }),
  clear: () => Preferences.remove({ key: KEY }),
};

// A phone cannot reach "localhost" of the laptop: build with VITE_AUTH_URL set to the API Gateway
// (or http://10.0.2.2:8081 in the Android emulator).
const services = createServices({
  authUrl: import.meta.env.VITE_AUTH_URL ?? 'http://10.0.2.2:8081',
  venueUrl: import.meta.env.VITE_VENUE_URL ?? import.meta.env.VITE_AUTH_URL ?? 'http://10.0.2.2:8082',
  tokenStorage,
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CrowdFlowApp services={services} router="hash" />
  </StrictMode>,
);
