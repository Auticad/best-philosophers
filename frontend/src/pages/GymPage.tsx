import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api'
import PrintButton from '../components/PrintButton'
import Thread, { Usage } from '../components/Thread'
import type { Analysis } from '../types'

const TABS = [
  { id: 'analisi', label: 'Analizza un ragionamento' },
  { id: 'decisione', label: 'Ragiona su una decisione' },
  { id: 'dibattito', label: 'Allenati al dibattito' },
] as const

function Marked({ text, quotes }: { text: string; quotes: string[] }) {
  // evidenzia le citazioni trovate alla lettera; quelle con punteggiatura diversa restano solo nell'elenco
  const spots = quotes.map((q) => ({ at: text.toLowerCase().indexOf(q.toLowerCase()), len: q.length })).filter((s) => s.at >= 0).sort((a, b) => a.at - b.at)
  const out: React.ReactNode[] = []
  let pos = 0
  for (const s of spots) {
    if (s.at < pos) continue
    out.push(text.slice(pos, s.at), <mark key={s.at}>{text.slice(s.at, s.at + s.len)}</mark>)
    pos = s.at + s.len
  }
  return <p className="analysed">{out}{text.slice(pos)}</p>
}

function Analyser() {
  const [text, setText] = useState('')
  const [done, setDone] = useState<{ text: string; a: Analysis } | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  async function run() {
    setBusy(true)
    setError(null)
    try {
      setDone({ text, a: await api<Analysis>('/api/analysis', { body: { text } }) })
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }
  const items = (l: string[]) => <ul>{l.map((x) => <li key={x}>{x}</li>)}</ul>
  return (
    <>
      <div className="composer no-print">
        <label htmlFor="ragionamento" className="form-label">Incolla un discorso, un post, una mail o un tuo argomento</label>
        <textarea id="ragionamento" className="form-control" rows={6} maxLength={6000} value={text} onChange={(e) => setText(e.target.value)} />
        <div className="composer-bar">
          <Usage u={done?.a.consumption ?? null} />
          <button type="button" className="btn btn-primary" disabled={busy || text.trim().length < 20} onClick={() => void run()}>{busy ? 'Analizzo' : 'Analizza'}</button>
        </div>
      </div>
      {error && <div className="alert alert-danger mt-3" role="alert">{error}</div>}
      {done && (
        <article className="card mt-3">
          <div className="card-body reading">
            <div className="d-flex justify-content-between align-items-start"><h2>Analisi</h2><PrintButton /></div>
            <Marked text={done.text} quotes={done.a.findings.map((f) => f.quote)} />
            <h3>Che cosa vuole far accettare</h3><p>{done.a.thesis}</p>
            {done.a.premises.length > 0 && <><h3>Ragioni date</h3>{items(done.a.premises)}</>}
            {done.a.assumptions.length > 0 && <><h3>Dato per scontato</h3>{items(done.a.assumptions)}</>}
            <h3>Passaggi da contestare</h3>
            {done.a.findings.length === 0 ? <p>Non ho riconosciuto fallacie del catalogo. Non significa che la conclusione sia vera: controlla se le ragioni date sono fatti verificabili.</p> : (
              <ul className="findings">
                {done.a.findings.map((f) => (
                  <li key={f.slug + f.quote}>
                    <Link to={`/fallacie/${f.slug}`}><strong>{f.name}</strong></Link>: «{f.quote}»
                    <div>{f.why}</div>
                    <div className="text-secondary small">Sarebbe corretto se: {f.legitimate}</div>
                  </li>
                ))}
              </ul>
            )}
            {done.a.solid && <><h3>Che cosa regge</h3><p>{done.a.solid}</p></>}
            {done.a.better && <><h3>La stessa tesi, difesa meglio</h3><p>{done.a.better}</p></>}
            {done.a.questions.length > 0 && <><h3>Domande da fare</h3>{items(done.a.questions)}</>}
            <p className="note">Analisi prodotta da un modello: può sbagliare. Le citazioni sono state confrontate con il tuo testo{done.a.discarded > 0 && `, e ${done.a.discarded === 1 ? 'una segnalazione è stata scartata' : `${done.a.discarded} segnalazioni sono state scartate`} perché non corrispondeva`}.</p>
          </div>
        </article>
      )}
    </>
  )
}

export default function GymPage() {
  const [params, setParams] = useSearchParams()
  const navigate = useNavigate()
  const tab = TABS.find((t) => t.id === params.get('esercizio'))?.id ?? 'analisi'
  return (
    <>
      <h1 className="page-title mb-3 no-print">Palestra</h1>
      <ul className="nav nav-tabs mb-3 no-print" role="tablist">
        {TABS.map((t) => (
          <li key={t.id} className="nav-item" role="presentation">
            <button type="button" role="tab" aria-selected={tab === t.id} className={'nav-link' + (tab === t.id ? ' active' : '')} onClick={() => setParams({ esercizio: t.id }, { replace: true })}>{t.label}</button>
          </li>
        ))}
      </ul>
      {tab === 'analisi' && <Analyser />}
      {tab === 'decisione' && (
        <Thread key="decisione" mode="DECISIONE" conversation={null} messages={[]} placeholder="Descrivi la decisione, che cosa ti blocca e entro quando devi scegliere" onReply={(c) => navigate(`/chat/${c}`)}
          empty={<p className="text-secondary">L'app non decide per te. Riformula la domanda, allarga le possibilità, mette in ordine i criteri e ti chiede che cosa ti farebbe cambiare idea.</p>} />
      )}
      {tab === 'dibattito' && (
        <Thread key="dibattito" mode="DIBATTITO" conversation={null} messages={[]} placeholder="Scrivi la tesi che vuoi difendere" onReply={(c) => navigate(`/chat/${c}`)}
          empty={<p className="text-secondary">Scrivi una tesi. L'app difende la posizione contraria nella sua versione più forte, come esercizio. Quando vuoi, chiudi e ricevi un bilancio dei punti deboli di entrambe le parti. Ogni intervento vale una domanda.</p>} />
      )}
    </>
  )
}
