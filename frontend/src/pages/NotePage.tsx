import { IconArrowLeft, IconPencil, IconTrash } from '@tabler/icons-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { api } from '../api'
import Spinner from '../components/Spinner'
import PrintButton from '../components/PrintButton'
import Text from '../components/Text'
import type { Note, Philosopher } from '../types'
import { Field } from './CardEditPage'

export default function NotePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const [note, setNote] = useState<Note | null>(null)
  const [draft, setDraft] = useState<Note | null>(null)
  const [people, setPeople] = useState<Philosopher[]>([])
  const [error, setError] = useState<string | null>(null)
  const editing = params.has('modifica')
  useEffect(() => {
    api<Note>(`/api/notes/${id}`).then((n) => { setNote(n); setDraft(n) }).catch((e: Error) => setError(e.message))
    api<Philosopher[]>('/api/philosophers').then(setPeople).catch(() => undefined)
  }, [id])
  const run = (f: () => Promise<void>) => void f().catch((e: Error) => setError(e.message))
  return (
    <>
      <Link to="/raccolta" className="btn btn-ghost-secondary btn-sm mb-3 no-print"><IconArrowLeft size={16} className="me-1" />Raccolta</Link>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {!note || !draft ? !error && <Spinner /> : editing ? (
        <form className="card card-body edit" onSubmit={(e) => { e.preventDefault(); run(async () => { const n = await api<Note>(`/api/notes/${id}`, { method: 'PUT', body: draft }); setNote(n); setDraft(n); setError(null); setParams({}, { replace: true }) }) }}>
          <Field label="Titolo" value={draft.title} onChange={(title) => setDraft({ ...draft, title })} />
          <label className="form-field"><span className="form-label">Filosofo collegato</span>
            <select className="form-select" value={draft.philosopher ?? ''} onChange={(e) => setDraft({ ...draft, philosopher: e.target.value || null })}>
              <option value="">Nessuno</option>
              {people.map((p) => <option key={p.slug} value={p.slug}>{p.name}</option>)}
            </select>
          </label>
          <Field label="Testo" rows={18} value={draft.body} onChange={(body) => setDraft({ ...draft, body })} hint="Conserva solo testi che hai il diritto di usare. Restano su questo computer; quando fai una domanda, i brani pertinenti vengono inviati al modello." />
          <div className="edit-bar"><button type="submit" className="btn btn-primary">Salva</button><button type="button" className="btn btn-ghost-secondary" onClick={() => { setDraft(note); setParams({}, { replace: true }) }}>Annulla</button></div>
        </form>
      ) : (
        <article className="card">
          <div className="card-body reading">
            <h1 className="page-title">{note.title}</h1>
            <p className="text-secondary small">{note.origin}, {note.updated}{note.philosopher && <>. Collegato a <Link to={`/filosofi/${note.philosopher}`}>{note.philosopherName}</Link></>}</p>
            <Text>{note.body}</Text>
          </div>
          <div className="card-footer d-flex gap-2 no-print">
            <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setParams({ modifica: '1' }, { replace: true })}><IconPencil size={16} className="me-1" />Modifica</button>
            <PrintButton />
            <button type="button" className="btn btn-sm btn-ghost-danger ms-auto" onClick={() => { if (window.confirm('Eliminare questo appunto?')) run(async () => { await api(`/api/notes/${id}`, { method: 'DELETE' }); navigate('/raccolta') }) }}><IconTrash size={16} className="me-1" />Elimina</button>
          </div>
        </article>
      )}
    </>
  )
}
