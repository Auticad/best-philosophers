import { IconBookmark, IconFileText, IconMicrophone, IconPaperclip, IconPlayerStop, IconPrinter, IconSend, IconX } from '@tabler/icons-react'
import { useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, sse } from '../api'
import { useDictation } from '../useDictation'
import type { Attachment, ChatMessage, Consumption, Mode, Note, Ref, Reply, SavedCard } from '../types'
import AnswerCard from './AnswerCard'

interface Props {
  mode: Mode
  conversation: string | null
  messages: ChatMessage[]
  placeholder: string
  empty?: ReactNode
  attach?: boolean
  onReply: (conversation: string) => void
}

/** Durante la scrittura il titolo arriva come prima riga del testo: qui lo si separa. */
function split(live: string): { title: string | null; body: string } {
  if (!live.startsWith('TITOLO:')) return { title: null, body: 'TITOLO:'.startsWith(live) ? '' : live }
  const nl = live.indexOf('\n')
  return nl < 0 ? { title: live.slice(7).trim(), body: '' } : { title: live.slice(7, nl).trim(), body: live.slice(nl + 1) }
}

/** Il contatore in fondo: domande di oggi e spesa della settimana. */
export function Usage({ u }: { u: Consumption | null }) {
  if (!u) return null
  const eur = (n: number) => n.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
  return <span className="usage">{u.todayRequests} domande su {u.dayMaxRequests} oggi, {eur(u.weekEur)} € su {eur(u.weekMaxEur)} € questa settimana</span>
}

export default function Thread({ mode, conversation, messages, placeholder, empty, attach, onReply }: Props) {
  const navigate = useNavigate()
  const [list, setList] = useState(messages)
  const [text, setText] = useState('')
  const [file, setFile] = useState<Attachment | null>(null)
  const [showFile, setShowFile] = useState(false)
  const [busy, setBusy] = useState<string | null>(null)
  const [live, setLive] = useState('')
  const [refused, setRefused] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [usage, setUsage] = useState<Consumption | null>(null)
  const [saved, setSaved] = useState<Set<number>>(new Set())
  const [printing, setPrinting] = useState<number | null>(null)
  const end = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const voice = useDictation((t) => setText((x) => (x ? x + ' ' : '') + t))

  useEffect(() => setList(messages), [messages])
  useEffect(() => { api<Consumption>('/api/usage').then(setUsage).catch(() => undefined) }, [])
  useEffect(() => { if (busy) end.current?.scrollIntoView({ block: 'end' }) }, [busy, live])
  // si stampa una sola risposta: le altre si nascondono finche' la finestra di stampa e' aperta
  useEffect(() => {
    if (printing === null) return
    window.print()
    setPrinting(null)
  }, [printing])

  async function send(question: string, close = false) {
    if (busy || (!question.trim() && !file && !close)) return
    voice.stop()
    setError(null)
    setRefused(null)
    setLive('')
    setBusy('Invio la domanda')
    const asked = close ? 'Chiudiamo il dibattito: fammi il bilancio.' : question.trim() || 'Confronta questo testo con quello che dice la base.'
    const mine: ChatMessage = { id: -Date.now(), role: 'UTENTE', title: null, body: asked, sources: [], note: file ? `Allegato: ${file.filename}` : null }
    setList((l) => [...l, mine])
    setText('')
    let finished = false
    const undo = () => {
      setList((l) => l.filter((m) => m.id !== mine.id))
      if (!close) setText(question)
    }
    try {
      for await (const e of sse('/api/chat', { body: { conversation, mode, text: question, attachment: file?.id ?? null, close } })) {
        const data = JSON.parse(e.data)
        if (e.event === 'stato') { setBusy(data as string); if (data === 'Scrivo la risposta') setLive('') }
        else if (e.event === 'testo') setLive((x) => x + (data as { t: string }).t)
        else if (e.event === 'errore') { finished = true; undo(); setError((data as { message: string }).message) }
        else if (e.event === 'fine') {
          finished = true
          const r = data as Reply
          setUsage(r.consumption)
          if (r.refused) { undo(); setRefused(r.body) }
          else {
            setList((l) => [...l, { id: r.id, role: 'APP', title: r.title, body: r.body, sources: r.sources, note: r.note }])
            setFile(null)
            setShowFile(false)
            if (!conversation && r.conversation) onReply(r.conversation)
          }
        }
      }
      if (!finished) { undo(); setError('La risposta si è interrotta. Riprova.') }
    } catch (e) {
      undo()
      setError((e as Error).message)
    } finally {
      setBusy(null)
      setLive('')
    }
  }

  async function upload(f: File) {
    setError(null)
    setBusy(f.type.startsWith('image/') ? "Leggo il testo dell'immagine" : 'Leggo il file')
    try {
      const form = new FormData()
      form.append('file', f)
      setFile(await api<Attachment>('/api/attachments', { form }))
      api<Consumption>('/api/usage').then(setUsage).catch(() => undefined)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(null)
    }
  }
  async function toNotes(a: Attachment) {
    try {
      const n = await api<Note>('/api/notes', { body: { title: a.filename.replace(/\.\w+$/, ''), body: a.text, origin: a.filename, philosopher: null } })
      navigate(`/appunti/${n.id}?modifica=1`)
    } catch (e) {
      setError((e as Error).message)
    }
  }
  async function save(id: number) {
    try {
      await api<SavedCard>('/api/cards', { body: { message: id } })
      setSaved((s) => new Set(s).add(id))
    } catch (e) {
      setError((e as Error).message)
    }
  }
  function key(e: KeyboardEvent) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      void send(text)
    }
  }
  const now = split(live)
  const card = (id: string, title: string | null, body: string, refs: Ref[], note?: string | null, actions?: ReactNode) => <AnswerCard id={id} title={title} body={body} refs={refs} note={note} actions={actions} />

  return (
    <div className="thread">
      {list.length === 0 && !busy && empty}
      <div className="messages" aria-live="polite">
        {list.map((m, i) => m.role === 'UTENTE' ? (
          <div key={m.id} className={'mine' + (printing !== null && list[i + 1]?.id !== printing ? ' no-print' : '')}>{m.body}{m.note && <div className="small text-secondary">{m.note}</div>}</div>
        ) : (
          <div key={m.id} className={printing !== null && m.id !== printing ? 'no-print' : ''}>
            {card(String(m.id), m.title, m.body, m.sources, m.note, <>
              <button type="button" className="btn btn-sm btn-outline-primary" disabled={saved.has(m.id)} onClick={() => void save(m.id)}><IconBookmark size={16} className="me-1" />{saved.has(m.id) ? 'Salvata nella raccolta' : 'Salva come scheda'}</button>
              <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setPrinting(m.id)}><IconPrinter size={16} className="me-1" />Stampa</button>
            </>)}
          </div>
        ))}
        {busy && <div className="busy"><span className="spinner-border spinner-border-sm text-primary" aria-hidden="true" /> {busy}</div>}
        {live && card('viva', now.title, now.body, [])}
      </div>
      <div ref={end} />

      <div className="composer no-print">
        {refused && <div className="alert alert-warning mb-2" role="alert">{refused}</div>}
        {error && <div className="alert alert-danger mb-2" role="alert">{error}</div>}
        {file && (
          <div className="attached">
            <IconFileText size={18} /> <strong>{file.filename}</strong>
            <span className="text-secondary small">{file.text.length.toLocaleString('it-IT')} caratteri{file.truncated && ', testo tagliato'}</span>
            <button type="button" className="btn btn-sm" onClick={() => setShowFile(!showFile)}>{showFile ? 'Nascondi il testo' : 'Vedi il testo'}</button>
            <button type="button" className="btn btn-sm btn-primary" disabled={!!busy} onClick={() => void send(text)}>Confronta con la base</button>
            <button type="button" className="btn btn-sm btn-outline-primary" onClick={() => void toNotes(file)}>Aggiungi agli appunti</button>
            <button type="button" className="btn btn-sm btn-icon btn-ghost-secondary" aria-label="Togli l'allegato" onClick={() => setFile(null)}><IconX size={16} /></button>
            {showFile && <pre className="attached-text">{file.text}</pre>}
          </div>
        )}
        <textarea className="form-control" rows={2} maxLength={4000} placeholder={file ? 'Che cosa vuoi confrontare? Puoi anche lasciare vuoto.' : placeholder} aria-label="Messaggio" value={text + (voice.interim ? ` ${voice.interim}` : '')} onChange={(e) => setText(e.target.value)} onKeyDown={key} />
        <div className="composer-bar">
          {attach && <>
            <input ref={input} type="file" hidden accept=".pdf,.docx,.png,.jpg,.jpeg" onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; if (f) void upload(f) }} />
            <button type="button" className="btn btn-icon btn-ghost-secondary" aria-label="Allega PDF, DOCX, PNG o JPG" title="Allega PDF, DOCX, PNG o JPG" disabled={!!busy} onClick={() => input.current?.click()}><IconPaperclip size={20} /></button>
          </>}
          {voice.supported && <button type="button" className={'btn btn-icon ' + (voice.listening ? 'btn-danger' : 'btn-ghost-secondary')} aria-label={voice.listening ? 'Ferma la dettatura' : 'Detta la domanda'} title="Detta la domanda. In Chrome ed Edge l'audio passa dal servizio di riconoscimento del browser." onClick={voice.listening ? voice.stop : voice.start}>{voice.listening ? <IconPlayerStop size={20} /> : <IconMicrophone size={20} />}</button>}
          <Usage u={usage} />
          {mode === 'DIBATTITO' && list.length > 1 && <button type="button" className="btn btn-outline-primary" disabled={!!busy} onClick={() => void send('', true)}>Chiudi e fai il bilancio</button>}
          <button type="button" className="btn btn-primary" disabled={!!busy || (!text.trim() && !file)} onClick={() => void send(text)}><IconSend size={18} className="me-1" />Invia</button>
        </div>
        {voice.error && <div className="small text-danger">{voice.error}</div>}
      </div>
    </div>
  )
}
