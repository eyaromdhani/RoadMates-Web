import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Le navigateur appelle /api/... et Vite relaie vers le Gateway (8888) : pas de souci CORS.
// Port 5175 pour pouvoir lancer ce front en même temps que Reservation (5173) et Trajets (5174).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5175,
    proxy: {
      '/api': {
        target: 'http://localhost:8888',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
});
