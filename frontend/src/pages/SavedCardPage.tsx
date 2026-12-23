import { IconArrowLeft, IconPencil, IconTrash } from '@tabler/icons-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api'
import Spinner from '../components/Spinner'
import AnswerCard from '../components/AnswerCard'
import PrintButton from '../components/PrintButton'
import type { SavedCard } from '../types'
import { Field } from './CardEditPage'

export default function SavedCardPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [c, setC] = useState<SavedCard | null>(null)
  const [draft, setDraft] = useState<{ title: string; body: string } | null>(null)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => { api<SavedCard>(`/api/cards/${id}`).then(setC).catch((e: Error) => setError(e.message)) }, [id])
  const run = (f: () => Promise<void>) => void f().catch((e: Error) => setError(e.message))
  return (
    <>
      <Link to="/raccolta" className="btn btn-ghost-secondary btn-sm mb-3 no-print"><IconArrowLeft size={16} className="me-1" />Raccolta</Link>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {!c ? !error && <Spinner /> : draft ? (
        <form className="card card-body edit" onSubmit={(e) => { e.preventDefault(); run(async () => { setC(await api<SavedCard>(`/api/cards/${id}`, { method: 'PUT', body: draft })); setDraft(null) }) }}>
          <Field label="Titolo" value={draft.title} onChange={(title) => setDraft({ ...draft, title })} />
          <Field label="Testo" rows={18} value={draft.body} onChange={(body) => setDraft({ ...draft, body })} hint="I numeri tra parentesi quadre, come [1], rimandano alle fonti in fondo." />
          <div className="edit-bar"><button type="submit" className="btn btn-primary">Salva</button><button type="button" className="btn btn-ghost-secondary" onClick={() => setDraft(null)}>Annulla</button></div>
        </form>
      ) : (
        <>
          <p className="text-secondary">{c.question} <span className="small">({c.created}{c.edited && ', modificata da te'})</span></p>
          <AnswerCard id="salvata" title={c.title} body={c.body} refs={c.sources} actions={<>
            <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setDraft({ title: c.title, body: c.body })}><IconPencil size={16} className="me-1" />Modifica</button>
            <PrintButton />
            <button type="button" className="btn btn-sm btn-ghost-danger ms-auto" onClick={() => { if (window.confirm('Eliminare questa scheda?')) run(async () => { await api(`/api/cards/${id}`, { method: 'DELETE' }); navigate('/raccolta') }) }}><IconTrash size={16} className="me-1" />Elimina</button>
          </>} />
        </>
      )}
    </>
  )
}
