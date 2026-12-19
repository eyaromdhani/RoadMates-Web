import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Le navigateur appelle /api/... et Vite relaie vers le Gateway (8888) : pas de souci CORS.
// Port 5174 pour pouvoir lancer ce front en même temps que celui de Reservation (5173).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5174,
    proxy: {
      '/api': {
        target: 'http://localhost:8888',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
});
