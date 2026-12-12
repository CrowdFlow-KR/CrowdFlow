import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createServices } from '@crowdflow/core';
import { CrowdFlowApp } from '@crowdflow/ui';
import '@crowdflow/ui/styles.css';
import { LocalTokenStorage } from './LocalTokenStorage';

// In AWS the web and the services sit behind the same API Gateway, so a production build calls
// its own origin ("" = relative URLs, no CORS). In development each service has its own port.
const fallbackAuth = import.meta.env.PROD ? '' : 'http://localhost:8081';
const fallbackVenue = import.meta.env.PROD ? '' : 'http://localhost:8082';
const fallbackAlert = import.meta.env.PROD ? '' : 'http://localhost:8084';
const authUrl = import.meta.env.VITE_AUTH_URL ?? fallbackAuth;

const services = createServices({
  authUrl,
  venueUrl: import.meta.env.VITE_VENUE_URL ?? (import.meta.env.VITE_AUTH_URL ? authUrl : fallbackVenue),
  alertUrl: import.meta.env.VITE_ALERT_URL ?? (import.meta.env.VITE_AUTH_URL ? authUrl : fallbackAlert),
  tokenStorage: new LocalTokenStorage(),
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CrowdFlowApp services={services} router="browser" />
  </StrictMode>,
);
