import { IconPlus, IconTrash } from '@tabler/icons-react'
import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api'
import Thread from '../components/Thread'
import type { ChatMessage, ConversationItem, Mode } from '../types'

const LABEL: Record<Mode, string> = { DOMANDA: 'Domanda', CONFRONTO: 'Confronto', DECISIONE: 'Decisione', DIBATTITO: 'Dibattito' }
const EXAMPLES = ['Che differenza c’è tra un argomento valido e uno vero?', 'Come risponderebbe Popper a chi dice «funziona, l’ho provato»?', 'Seneca e Epicuro sono d’accordo sulla paura della morte?']

interface Open { id: string | null; mode: Mode; messages: ChatMessage[] }

export default function ChatPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [list, setList] = useState<ConversationItem[]>([])
  const [open, setOpen] = useState<Open | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [draft, setDraft] = useState(0)

  const refresh = useCallback(() => api<ConversationItem[]>('/api/conversations').then(setList).catch((e: Error) => setError(e.message)), [])
  useEffect(() => { void refresh() }, [refresh])
  useEffect(() => {
    setError(null)
    if (!id) { setOpen({ id: null, mode: 'DOMANDA', messages: [] }); return }
    let alive = true
    api<{ mode: Mode; messages: ChatMessage[] }>(`/api/conversations/${id}`)
      .then((c) => alive && setOpen({ id, mode: c.mode, messages: c.messages }))
      .catch((e: Error) => alive && setError(e.message))
    return () => { alive = false }
  }, [id])

  async function remove(c: ConversationItem) {
    if (!window.confirm(`Eliminare la conversazione «${c.title}»? Le schede salvate restano.`)) return
    await api(`/api/conversations/${c.id}`, { method: 'DELETE' }).catch((e: Error) => setError(e.message))
    void refresh()
    if (c.id === id) navigate('/chat')
  }
  const fresh = () => { setDraft((d) => d + 1); navigate('/chat') }

  return (
    <div className="chat-layout">
      <aside className="history no-print">
        <button type="button" className="btn btn-outline-primary w-100 mb-2" onClick={fresh}><IconPlus size={18} className="me-1" />Nuova domanda</button>
        <ul>
          {list.map((c) => (
            <li key={c.id} className={c.id === id ? 'active' : ''}>
              <Link to={`/chat/${c.id}`}><span className="history-title">{c.title}</span><span className="text-secondary small">{LABEL[c.mode]}, {c.updated}</span></Link>
              <button type="button" className="btn btn-icon btn-sm btn-ghost-secondary" aria-label={`Elimina ${c.title}`} onClick={() => void remove(c)}><IconTrash size={16} /></button>
            </li>
          ))}
        </ul>
        <select className="form-select history-select" aria-label="Conversazioni" value={id ?? ''} onChange={(e) => navigate(e.target.value ? `/chat/${e.target.value}` : '/chat')}>
          <option value="">Conversazioni precedenti</option>
          {list.map((c) => <option key={c.id} value={c.id}>{c.title}</option>)}
        </select>
      </aside>
      <div>
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {open && (
          <Thread
            key={(open.id ?? 'nuova') + draft}
            mode={open.mode}
            conversation={open.id}
            messages={open.messages}
            attach
            placeholder={open.mode === 'DIBATTITO' ? 'Rispondi alla posizione contraria' : open.mode === 'DECISIONE' ? 'Aggiungi un dettaglio o chiedi di approfondire una strada' : 'Fai una domanda di filosofia, logica o argomentazione'}
            onReply={(c) => { void refresh(); navigate(`/chat/${c}`, { replace: true }) }}
            empty={
              <div className="intro">
                <h1 className="page-title">Che cosa vuoi capire?</h1>
                <p className="text-secondary">Le risposte si basano sulle schede, sulle fallacie e sui tuoi appunti, e indicano sempre la fonte. Puoi allegare un testo in PDF, DOCX, PNG o JPG per confrontarlo con la base o aggiungerlo agli appunti.</p>
                <p className="mb-1">Per esempio:</p>
                <ul>{EXAMPLES.map((x) => <li key={x}>{x}</li>)}</ul>
              </div>
            }
          />
        )}
      </div>
    </div>
  )
}
