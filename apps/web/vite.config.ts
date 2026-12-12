import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Port 5173 (dev) and 4173 (preview) are in the CORS allow list of auth and venue.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true },
  preview: { port: 4173, strictPort: true },
});
