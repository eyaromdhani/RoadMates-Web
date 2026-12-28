import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Le navigateur appelle /api/... et Vite relaie vers le Gateway (8888) : pas de souci CORS.
export default defineConfig({
  plugins: [react()],
  // Le composant Paiement partage l’instance React de cette application.
  resolve: { dedupe: ['react', 'react-dom'] },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8888',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
});
