import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// Le navigateur appelle VITE_API_BASE_URL (/api/avis par défaut) et Vite relaie vers le Gateway : pas de souci CORS.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const gatewayUrl = env.VITE_GATEWAY_URL || 'http://localhost:8888';
  const port = Number(env.VITE_PORT || 5175);

  return {
    plugins: [react()],
    server: {
      port,
      proxy: {
        '/api': {
          target: gatewayUrl,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, ''),
        },
      },
    },
  };
});
