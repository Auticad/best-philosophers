// Service worker della demo. vite.config.ts inserisce versione ed elenco dei file durante la build.
const CACHE = 'bp-__VERSIONE__'
const FILES = __FILE__

// Tutto o niente: se manca un file la versione nuova non si installa e resta quella vecchia, completa.
self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES.map((f) => new Request(f, { cache: 'reload' })))))
})

// Si toccano solo le cache di questa app: su auticad.github.io ce ne sono altre.
self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys()
    .then((keys) => Promise.all(keys.filter((k) => k.startsWith('bp-') && k !== CACHE).map((k) => caches.delete(k))))
    .then(() => self.clients.claim()))
})

self.addEventListener('message', (e) => {
  if (e.data === 'aggiorna') self.skipWaiting()
})

self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url)
  if (e.request.method !== 'GET' || !url.href.startsWith(self.registration.scope)) return
  const key = e.request.mode === 'navigate' ? new URL('index.html', self.registration.scope).href : url.href
  e.respondWith(caches.open(CACHE).then((c) => c.match(key)).then((hit) => hit ?? fetch(e.request)))
})
