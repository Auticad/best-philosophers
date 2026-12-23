import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In sviluppo (npm run dev) le chiamate /api vanno al backend locale; in Docker ci pensa nginx.
// npm run build:demo produce la dimostrazione statica per GitHub Pages: niente backend, niente chat.
export default defineConfig(({ mode }) => ({
  plugins: [react()],
  define: { 'import.meta.env.VITE_DEMO': JSON.stringify(mode === 'demo' ? '1' : '') },
  base: mode === 'demo' ? './' : '/',
  publicDir: mode === 'demo' ? 'demo' : false,
  build: { chunkSizeWarningLimit: 1200 },
  server: {
    port: 5180,
    proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } },
  },
}))
