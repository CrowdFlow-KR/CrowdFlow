import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The renderer is served from app://crowdflow/ by the main process (see electron/main.ts).
export default defineConfig({
  plugins: [react()],
  base: './',
  build: { outDir: 'dist/renderer', emptyOutDir: true },
});
