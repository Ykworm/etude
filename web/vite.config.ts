import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 本地联调可用 VITE_API_TARGET 指向独立后端（默认仍连共享开发后端 8090）
const nodeEnv = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env
const apiTarget = nodeEnv?.VITE_API_TARGET || 'http://127.0.0.1:8090'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5174,
    host: '127.0.0.1',
    strictPort: true,
    proxy: {
      '/api': {
        target: apiTarget,
        changeOrigin: true,
      },
    },
  },
})
