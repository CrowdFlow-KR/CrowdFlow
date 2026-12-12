import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createServices, type TokenStorage } from '@crowdflow/core';
import { CrowdFlowApp } from '@crowdflow/ui';
import '@crowdflow/ui/styles.css';

declare global {
  interface Window {
    /** Exposed by electron/preload.ts; the token is encrypted with the OS keychain. */
    crowdflow: { tokenStorage: TokenStorage };
  }
}

const services = createServices({
  authUrl: import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8081',
  venueUrl: import.meta.env.VITE_VENUE_URL ?? import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8082',
  alertUrl: import.meta.env.VITE_ALERT_URL ?? import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8084',
  tokenStorage: window.crowdflow.tokenStorage,
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CrowdFlowApp services={services} router="hash" />
  </StrictMode>,
);
