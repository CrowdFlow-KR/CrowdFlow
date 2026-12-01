import type { CapacitorConfig } from '@capacitor/cli';

// Android serves the app from https://localhost (iOS: capacitor://localhost); both origins are
// in the CORS allow list of auth and venue.
const config: CapacitorConfig = {
  appId: 'ec.edu.uce.crowdflow',
  appName: 'CrowdFlow',
  webDir: 'dist',
  server: { androidScheme: 'https' },
};

export default config;
