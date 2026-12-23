import { IconArrowLeft, IconPencil, IconRestore } from '@tabler/icons-react'
import { useCallback, useEffect, useState } from 'react'
import Markdown from 'react-markdown'
import { Link, useParams } from 'react-router-dom'
import { api, DEMO } from '../api'
import Spinner from '../components/Spinner'
import PrintButton from '../components/PrintButton'
import SourceList from '../components/SourceList'
import type { Fallacy, FallacyDetail } from '../types'
import { Field } from './CardEditPage'

export default function FallacyPage() {
  const { slug } = useParams()
  const [d, setD] = useState<FallacyDetail | null>(null)
  const [draft, setDraft] = useState<Fallacy | null>(null)
  const [error, setError] = useState<string | null>(null)
  const load = useCallback(() => api<FallacyDetail>(`/api/fallacies/${slug}`).then(setD).catch((e: Error) => setError(e.message)), [slug])
  useEffect(() => {
    setD(null)
    setDraft(null)
    setError(null)
    void load()
  }, [load])

  async function send(method: string, body?: Fallacy) {
    try {
      await api(`/api/admin/edits/fallacies/${slug}`, { method, body })
      setDraft(null)
      setError(null)
      await load()
    } catch (e) {
      setError((e as Error).message)
    }
  }
  const back = <Link to="/fallacie" className="btn btn-ghost-secondary btn-sm mb-3 no-print"><IconArrowLeft size={16} className="me-1" />Tutte le fallacie</Link>
  if (!d) return <>{back}{error ? <div className="alert alert-danger" role="alert">{error}</div> : <Spinner />}</>
  const f = d.fallacy
  return (
    <>
      {back}
      <div className="page-head">
        <div>
          <h1 className="page-title">{f.name}</h1>
          <div className="lead-thesis">{f.definition}</div>
          {d.edited && <span className="badge bg-orange-lt mt-1">Voce modificata da te</span>}
        </div>
        {!draft && (
          <div className="page-actions no-print">
            {!DEMO && <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setDraft(f)}><IconPencil size={16} className="me-1" />Modifica</button>}
            <PrintButton />
          </div>
        )}
      </div>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      <div className="card-layout">
        <div className="card">
          {draft ? (
            <form className="card-body edit" onSubmit={(e) => { e.preventDefault(); void send('PUT', draft) }}>
              <Field label="Definizione" rows={2} value={draft.definition} onChange={(definition) => setDraft({ ...draft, definition })} />
              <Field label="Esempio" rows={3} value={draft.example} onChange={(example) => setDraft({ ...draft, example })} />
              <Field label="Perché inganna" rows={4} value={draft.why} onChange={(why) => setDraft({ ...draft, why })} />
              <Field label="Come rispondere" rows={3} value={draft.reply} onChange={(reply) => setDraft({ ...draft, reply })} />
              <Field label="Quando invece è corretto" rows={4} value={draft.legitimate} onChange={(legitimate) => setDraft({ ...draft, legitimate })} />
              <div className="edit-bar">
                <button type="submit" className="btn btn-primary">Salva le modifiche</button>
                <button type="button" className="btn btn-ghost-secondary" onClick={() => setDraft(null)}>Annulla</button>
                {d.edited && <button type="button" className="btn btn-outline-danger ms-auto" onClick={() => { if (window.confirm('Ripristinare il testo originale?')) void send('DELETE') }}><IconRestore size={16} className="me-1" />Ripristina l'originale</button>}
              </div>
            </form>
          ) : (
            <div className="card-body reading fallacy">
              <section><div className="situation"><Markdown>{f.example}</Markdown></div></section>
              <section><h2>Perché inganna</h2><Markdown>{f.why}</Markdown></section>
              <section><h2>Come rispondere</h2><Markdown>{f.reply}</Markdown></section>
              <section className="legitimate"><h2>Quando invece è corretto</h2><Markdown>{f.legitimate}</Markdown></section>
            </div>
          )}
        </div>
        <aside>
          <div className="card mb-3">
            <div className="card-body">
              <dl className="facts">
                <dt>Famiglia</dt><dd>{f.family}</dd>
                {f.aka && <><dt>Altro nome</dt><dd>{f.aka}</dd></>}
              </dl>
            </div>
          </div>
          <div className="card mb-3">
            <div className="card-header"><h2 className="card-title">Fonti</h2></div>
            <SourceList sources={d.cited} />
          </div>
          <div className="card no-print">
            <div className="card-header"><h2 className="card-title">Della stessa famiglia</h2></div>
            <ul className="plain-links">{d.related.map((r) => <li key={r.slug}><Link to={`/fallacie/${r.slug}`}>{r.name}</Link></li>)}</ul>
          </div>
        </aside>
      </div>
    </>
  )
}
