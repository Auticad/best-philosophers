import { IconPlus } from '@tabler/icons-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api'
import type { Note, SavedCard } from '../types'

export default function CollectionPage() {
  const navigate = useNavigate()
  const [cards, setCards] = useState<SavedCard[]>([])
  const [notes, setNotes] = useState<Note[]>([])
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    api<SavedCard[]>('/api/cards').then(setCards).catch((e: Error) => setError(e.message))
    api<Note[]>('/api/notes').then(setNotes).catch((e: Error) => setError(e.message))
  }, [])
  async function create() {
    try {
      const n = await api<Note>('/api/notes', { body: { title: 'Nuovo appunto', body: 'Scrivi qui.', origin: '', philosopher: null } })
      navigate(`/appunti/${n.id}?modifica=1`)
    } catch (e) {
      setError((e as Error).message)
    }
  }
  return (
    <>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      <div className="list-head">
        <div><h1 className="page-title">Appunti</h1><p className="text-secondary mb-0">Testi tuoi o presi da un allegato. La chat li usa e li presenta come tuoi, separati dalle schede.</p></div>
        <button type="button" className="btn btn-outline-primary" onClick={() => void create()}><IconPlus size={18} className="me-1" />Nuovo appunto</button>
      </div>
      <div className="card mb-4">
        {notes.length === 0 ? <p className="pending">Nessun appunto. Puoi scriverne uno o crearlo da un file allegato nella chat.</p> : (
          <ul className="rows wide">{notes.map((n) => <li key={n.id}><Link to={`/appunti/${n.id}`}><strong>{n.title}</strong><span className="row-thesis">{[n.philosopherName, n.origin, n.updated].filter(Boolean).join(', ')}</span></Link></li>)}</ul>
        )}
      </div>
      <h2 className="page-title mb-1">Schede salvate</h2>
      <p className="text-secondary">Risposte della chat da rileggere, modificare e stampare senza consumare domande.</p>
      <div className="card">
        {cards.length === 0 ? <p className="pending">Nessuna scheda salvata. In fondo a ogni risposta della chat trovi «Salva come scheda».</p> : (
          <ul className="rows wide">{cards.map((c) => <li key={c.id}><Link to={`/raccolta/${c.id}`}><strong>{c.title}</strong><span className="row-thesis">{c.question}</span></Link></li>)}</ul>
        )}
      </div>
    </>
  )
}
