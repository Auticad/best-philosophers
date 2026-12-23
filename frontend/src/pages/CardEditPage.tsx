import { IconArrowLeft, IconRestore } from '@tabler/icons-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api'
import Spinner from '../components/Spinner'
import type { Card, Detail } from '../types'

export function Field({ label, value, onChange, rows = 0, hint }: { label: string; value: string; onChange: (v: string) => void; rows?: number; hint?: string }) {
  return (
    <label className="form-field">
      <span className="form-label">{label}</span>
      {rows ? <textarea className="form-control" rows={rows} value={value} onChange={(e) => onChange(e.target.value)} /> : <input className="form-control" value={value} onChange={(e) => onChange(e.target.value)} />}
      {hint && <span className="form-hint">{hint}</span>}
    </label>
  )
}

/** Si cambiano i testi. Fonti, opere, testo originale degli estratti e collegamenti restano quelli della scheda. */
export default function CardEditPage() {
  const { slug } = useParams()
  const navigate = useNavigate()
  const [d, setD] = useState<Detail | null>(null)
  const [card, setCard] = useState<Card | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<Detail>(`/api/philosophers/${slug}`).then((r) => { setD(r); setCard(r.card) }).catch((e: Error) => setError(e.message))
  }, [slug])

  if (!d || !card) return error ? <div className="alert alert-danger" role="alert">{error}</div> : <Spinner />

  function at<K extends 'sections' | 'works' | 'excerpts' | 'relations' | 'exercises'>(list: K, i: number, change: Partial<Card[K][number]>) {
    setCard((c) => c && { ...c, [list]: c[list].map((x, j) => (j === i ? { ...x, ...change } : x)) })
  }
  async function send(method: string, body?: Card) {
    setBusy(true)
    setError(null)
    try {
      await api(`/api/admin/edits/philosophers/${slug}`, { method, body })
      navigate(`/filosofi/${slug}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
      window.scrollTo({ top: 0 })
    }
  }

  return (
    <form className="edit" onSubmit={(e) => { e.preventDefault(); void send('PUT', card) }}>
      <Link to={`/filosofi/${slug}`} className="btn btn-ghost-secondary btn-sm mb-3"><IconArrowLeft size={16} className="me-1" />Torna alla scheda</Link>
      <h1 className="page-title mb-2">Modifica {d.philosopher.name}</h1>
      <p className="text-secondary">L'originale resta conservato e puoi ripristinarlo. I testi che cambi vengono segnati come tuoi tra le fonti. Per il grassetto usa **due asterischi**, per il corsivo *uno*.</p>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}

      <fieldset><Field label="Idea in una frase" value={card.thesis} onChange={(thesis) => setCard({ ...card, thesis })} /></fieldset>
      {card.sections.map((s, i) => (
        <fieldset key={s.kind + i}>
          <legend>{{ VITA: 'Vita', LOGICA: 'Logica', PENSIERO: 'Pensiero' }[s.kind]}</legend>
          <Field label="Titolo" value={s.title} onChange={(title) => at('sections', i, { title })} />
          <Field label="Testo" rows={12} value={s.body} onChange={(body) => at('sections', i, { body })} />
        </fieldset>
      ))}
      <fieldset>
        <legend>Opere</legend>
        {card.works.map((w, i) => <Field key={w.title} label={w.title} rows={5} value={w.summary} onChange={(summary) => at('works', i, { summary })} />)}
      </fieldset>
      {card.excerpts.length > 0 && (
        <fieldset>
          <legend>Traduzioni degli estratti</legend>
          {card.excerpts.map((x, i) => <Field key={x.original} label={x.locus} hint={x.original} rows={3} value={x.translation} onChange={(translation) => at('excerpts', i, { translation })} />)}
        </fieldset>
      )}
      {card.relations.length > 0 && (
        <fieldset>
          <legend>Legami</legend>
          {card.relations.map((r, i) => <Field key={r.to + r.kind} label={r.toName} rows={3} value={r.description} onChange={(description) => at('relations', i, { description })} />)}
        </fieldset>
      )}
      {card.exercises.map((x, i) => (
        <fieldset key={i}>
          <legend>Esercizio {i + 1}</legend>
          <Field label="Titolo" value={x.title} onChange={(title) => at('exercises', i, { title })} />
          <Field label="Situazione" rows={3} value={x.situation} onChange={(situation) => at('exercises', i, { situation })} />
          <Field label="Domanda" rows={2} value={x.question} onChange={(question) => at('exercises', i, { question })} />
          <Field label="Risposta" rows={6} value={x.answer} onChange={(answer) => at('exercises', i, { answer })} />
        </fieldset>
      ))}
      <div className="edit-bar">
        <button type="submit" className="btn btn-primary" disabled={busy}>Salva le modifiche</button>
        <Link to={`/filosofi/${slug}`} className="btn btn-ghost-secondary">Annulla</Link>
        {d.edited && <button type="button" className="btn btn-outline-danger ms-auto" disabled={busy} onClick={() => { if (window.confirm('Le tue modifiche a questa scheda andranno perse. Ripristinare l\'originale?')) void send('DELETE') }}><IconRestore size={16} className="me-1" />Ripristina l'originale</button>}
      </div>
    </form>
  )
}
