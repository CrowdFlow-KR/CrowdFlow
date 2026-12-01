import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createServices } from '@crowdflow/core';
import { CrowdFlowApp } from '@crowdflow/ui';
import '@crowdflow/ui/styles.css';
import { LocalTokenStorage } from './LocalTokenStorage';

// Locally each service has its own port; in AWS both are behind the same API Gateway URL.
const services = createServices({
  authUrl: import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8081',
  venueUrl: import.meta.env.VITE_VENUE_URL ?? import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8082',
  tokenStorage: new LocalTokenStorage(),
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CrowdFlowApp services={services} router="browser" />
  </StrictMode>,
);
