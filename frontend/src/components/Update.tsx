import { useEffect, useState } from 'react'

/** Solo nella demo: rende le pagine disponibili senza rete e avvisa quando ne e' stata pubblicata una versione nuova. */
export default function Update() {
  const [waiting, setWaiting] = useState<ServiceWorker | null>(null)
  useEffect(() => {
    if (!('serviceWorker' in navigator)) return
    const ready = (w: ServiceWorker | null) => { if (w && navigator.serviceWorker.controller) setWaiting(w) }
    let reg: ServiceWorkerRegistration | undefined
    navigator.serviceWorker.register('sw.js').then((r) => {
      reg = r
      ready(r.waiting)
      r.addEventListener('updatefound', () => {
        const w = r.installing
        w?.addEventListener('statechange', () => { if (w.state === 'installed') ready(w) })
      })
    }).catch(() => undefined)
    // sul telefono l'app resta aperta per giorni: al ritorno in primo piano si controlla se c'e' una versione nuova
    const check = () => { if (document.visibilityState === 'visible') reg?.update().catch(() => undefined) }
    document.addEventListener('visibilitychange', check)
    return () => document.removeEventListener('visibilitychange', check)
  }, [])
  if (!waiting) return null
  return (
    <div className="update no-print" role="status">
      <span>È disponibile una versione aggiornata.</span>
      <button type="button" className="btn btn-sm btn-primary" onClick={() => {
        navigator.serviceWorker.addEventListener('controllerchange', () => window.location.reload(), { once: true })
        waiting.postMessage('aggiorna')
      }}>Aggiorna</button>
    </div>
  )
}
