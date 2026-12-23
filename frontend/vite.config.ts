import react from '@vitejs/plugin-react'
import { createHash } from 'node:crypto'
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join, relative, resolve } from 'node:path'
import { defineConfig, type Plugin } from 'vite'

/** Rende la demo una PWA: manifesto, icone e service worker con l'elenco esatto dei file di questa versione. */
function pwa(): Plugin {
  let out = ''
  return {
    name: 'demo-pwa',
    configResolved: (c) => { out = resolve(c.root, c.build.outDir) },
    transformIndexHtml: (html) => html
      .replace('initial-scale=1.0', 'initial-scale=1.0, viewport-fit=cover')
      .replace('</head>', `  <meta name="description" content="42 filosofi, 40 fallacie, quiz e mappa delle idee per allenare il pensiero critico." />
    <meta name="theme-color" content="#ffffff" />
    <meta name="apple-mobile-web-app-title" content="Filosofi" />
    <link rel="manifest" href="./manifest.webmanifest" />
    <link rel="apple-touch-icon" href="./icona-180.png" />
  </head>`),
    closeBundle() {
      const files = readdirSync(out, { recursive: true, withFileTypes: true })
        .filter((f) => f.isFile() && f.name !== 'sw.js')
        .map((f) => relative(out, join(f.parentPath, f.name)).replaceAll('\\', '/')).sort()
      const hash = createHash('sha256')
      files.forEach((f) => hash.update(f).update(readFileSync(join(out, f))))
      const sw = readFileSync(resolve(import.meta.dirname, 'sw-demo.js'), 'utf8')
        .replace('__VERSIONE__', hash.digest('hex').slice(0, 12))
        .replace('__FILE__', JSON.stringify(files))
      writeFileSync(join(out, 'sw.js'), sw)
    },
  }
}

// In sviluppo (npm run dev) le chiamate /api vanno al backend locale; in Docker ci pensa nginx.
// npm run build:demo produce la dimostrazione statica per GitHub Pages: niente backend, niente chat.
export default defineConfig(({ mode }) => ({
  plugins: [react(), ...(mode === 'demo' ? [pwa()] : [])],
  define: { 'import.meta.env.VITE_DEMO': JSON.stringify(mode === 'demo' ? '1' : '') },
  base: mode === 'demo' ? './' : '/',
  publicDir: mode === 'demo' ? 'demo' : false,
  build: { chunkSizeWarningLimit: 1200 },
  server: {
    port: 5180,
    proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } },
  },
}))
