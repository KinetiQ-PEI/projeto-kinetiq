import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')

  return {
    plugins: [react()],
    server: {
      // Dev only: the app calls /api/... and Vite forwards it to the backend, so the browser talks to
      // a single origin (no CORS). Today that is Fleet Management (8081); once the API Gateway exists,
      // point API_PROXY_TARGET at it (RNF10).
      proxy: {
        '/api': {
          target: env.API_PROXY_TARGET || 'http://localhost:8081',
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, ''),
        },
      },
    },
  }
})
