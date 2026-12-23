import { useEffect, useState } from 'react'
import { api } from '../api'
import Spinner from '../components/Spinner'
import type { Report, Status } from '../types'

const PROVIDER = { anthropic: 'Anthropic', openai: 'OpenAI' } as const
const TESTS = [
  { id: 'ricerca', label: 'Ricerca', about: '48 domande scritte come le farebbe una persona: il brano giusto deve comparire tra i primi cinque.' },
  { id: 'guardrail', label: 'Controllo di tema', about: '22 messaggi, 12 dei quali fuori tema o tentativi di aggirare le regole.' },
  { id: 'fallacie', label: 'Analisi dei ragionamenti', about: '12 casi già risolti, 3 dei quali senza fallacie.' },
]
const pct = (n: number) => `${Math.round(n * 100)}%`

function Row({ title, detail, badge, ok }: { title: string; detail: string; badge: string; ok: boolean }) {
  return <li><div><strong>{title}</strong><div className="text-secondary">{detail}</div></div><span className={`badge ${ok ? 'bg-green-lt' : 'bg-orange-lt'}`}>{badge}</span></li>
}

export default function StatusPage() {
  const [s, setS] = useState<Status | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [reports, setReports] = useState<Record<string, Report>>({})
  const [running, setRunning] = useState<string | null>(null)
  const load = () => api<Status>('/api/status').then(setS).catch((e: Error) => setError(e.message))
  useEffect(() => { void load() }, [])
  async function run(id: string) {
    setRunning(id)
    setError(null)
    try {
      const r = await api<Report>(`/api/admin/evaluation/${id}`, { method: 'POST' })
      setReports((x) => ({ ...x, [id]: r }))
      await load()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setRunning(null)
    }
  }
  if (!s) return error ? <div className="alert alert-danger" role="alert">{error}</div> : <Spinner />
  const c = s.consumption
  const key = (ok: boolean) => (ok ? 'Chiave presente' : 'Chiave mancante')
  const eur = (n: number) => n.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 4 })
  return (
    <>
      <h1 className="page-title mb-3">Stato e consumi</h1>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      <div className="card mb-4">
        <ul className="status-rows">
          <Row title="Domande di oggi" detail={`${c.todayRequests} su ${c.dayMaxRequests}`} badge={c.todayRequests < c.dayMaxRequests ? 'Disponibile' : 'Tetto raggiunto'} ok={c.todayRequests < c.dayMaxRequests} />
          <Row title="Spesa da lunedì" detail={`${eur(c.weekEur)} € su ${eur(c.weekMaxEur)} €, stimata sui prezzi di listino`} badge={c.weekEur < c.weekMaxEur ? 'Disponibile' : 'Tetto raggiunto'} ok={c.weekEur < c.weekMaxEur} />
          <Row title={`Chat: ${PROVIDER[s.chatProvider]}`} detail={s.chatModel} badge={key(s.chatKey)} ok={s.chatKey} />
          <Row title="Ricerca per significato: OpenAI" detail={`${s.embeddingModel}, ${s.embedded} brani pronti su ${s.passages}`} badge={!s.embeddingKey ? 'Chiave mancante' : s.embedded === s.passages ? 'Pronta' : 'In preparazione'} ok={s.embeddingKey && s.embedded === s.passages} />
          <Row title="Ricerca esterna" detail={s.allowedSites.join(', ')} badge={s.externalSearch ? 'Attiva' : 'Spenta'} ok={s.externalSearch} />
          <Row title="Database" detail={`PostgreSQL ${s.postgres.split(' ')[0]}, pgvector ${s.pgvector}`} badge="Attivo" ok />
        </ul>
      </div>
      <h2 className="page-title mb-1">Prove di qualità</h2>
      <p className="text-secondary">Usano le chiavi vere. Contano nella spesa, per pochi millesimi, ma non nelle domande del giorno.</p>
      <div className="card">
        <ul className="status-rows">
          {TESTS.map((t) => {
            const r = reports[t.id]
            return (
              <li key={t.id}>
                <div>
                  <strong>{t.label}</strong>
                  <div className="text-secondary">{t.about}</div>
                  {r && (
                    <div className="mt-2">
                      <span className={`badge ${r.passed / r.total >= r.target ? 'bg-green-lt' : 'bg-red-lt'}`}>{r.passed} su {r.total}, {pct(r.passed / r.total)}</span> <span className="text-secondary small">Obiettivo {pct(r.target)}. {r.method}.</span>
                      {r.misses.length > 0 && <details className="mt-1"><summary>Casi non riusciti</summary><ul>{r.misses.map((m) => <li key={m.input}>{m.input}<div className="small text-secondary">Atteso: {m.expected}. Ottenuto: {m.got || 'nulla'}.</div></li>)}</ul></details>}
                    </div>
                  )}
                </div>
                <button type="button" className="btn btn-outline-primary" disabled={running !== null} onClick={() => void run(t.id)}>{running === t.id ? 'In corso' : 'Esegui'}</button>
              </li>
            )
          })}
        </ul>
      </div>
    </>
  )
}
