import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')

  return {
    plugins: [react()],
    server: {
      // Dev only: the app calls /api/... and Vite forwards it to API_PROXY_TARGET, so the browser talks to
      // a single origin (no CORS). By default that is the API Gateway (8080, KIQ-73), which expects the
      // /api prefix. To skip the gateway and call Fleet Management directly, set
      // API_PROXY_TARGET=http://localhost:8081 and API_PROXY_STRIP_API=true (Fleet Management has no /api).
      proxy: {
        '/api': {
          target: env.API_PROXY_TARGET || 'http://localhost:8080',
          changeOrigin: true,
          ...(env.API_PROXY_STRIP_API === 'true' && { rewrite: (path) => path.replace(/^\/api/, '') }),
        },
      },
    },
  }
})
