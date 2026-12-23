import { IconChevronRight, IconSearch } from '@tabler/icons-react'
import { useEffect, useMemo, useState } from 'react'
import Markdown from 'react-markdown'
import { Link } from 'react-router-dom'
import { api } from '../api'
import type { Philosopher, TodayExercise } from '../types'

export const plain = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

export default function HomePage() {
  const [people, setPeople] = useState<Philosopher[] | null>(null)
  const [today, setToday] = useState<TodayExercise | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [era, setEra] = useState('')

  useEffect(() => {
    api<Philosopher[]>('/api/philosophers').then(setPeople).catch((e: Error) => setError(e.message))
    // l'esercizio e' un di piu': se manca, l'elenco resta utilizzabile
    api<TodayExercise>('/api/exercises/today').then(setToday).catch(() => setToday(null))
  }, [])

  const eras = useMemo(() => [...new Set((people ?? []).map((p) => p.era))], [people])
  if (error) return <div className="alert alert-danger" role="alert">{error}</div>
  if (!people) return <div className="spinner-border text-primary" role="status" aria-label="Caricamento" />

  const q = plain(query.trim())
  const match = people.filter((p) => (!era || p.era === era) && plain(`${p.name} ${p.thesis ?? ''}`).includes(q))
  const ready = match.filter((p) => p.ready)
  const pending = match.filter((p) => !p.ready)
  const count = (e: string) => people.filter((p) => !e || p.era === e).length

  return (
    <>
      {today && (
        <section className="card today" aria-labelledby="oggi">
          <div className="card-body">
            <h2 id="oggi">Esercizio di oggi: {today.title}</h2>
            <Markdown>{today.situation}</Markdown>
            <p className="fw-medium">{today.question}</p>
            <Link to={`/filosofi/${today.slug}?vista=allenati`} className="btn btn-primary">Ragiona con {today.name}</Link>
          </div>
        </section>
      )}

      <div className="list-head">
        <h1 className="page-title">Filosofi</h1>
        <div className="input-icon">
          <span className="input-icon-addon"><IconSearch size={18} /></span>
          <input type="search" className="form-control" placeholder="Cerca nome o idea" aria-label="Cerca nome o idea" value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>
      </div>

      <div className="home-layout">
        <nav className="era-nav" aria-label="Epoche">
          {['', ...eras].map((e) => (
            <button key={e} type="button" className={'era-link' + (e === era ? ' active' : '')} aria-pressed={e === era} onClick={() => setEra(e)}>
              <span>{e || 'Tutte le epoche'}</span>
              <span className="era-count">{count(e)}</span>
            </button>
          ))}
        </nav>
        <select className="form-select era-select" aria-label="Epoca" value={era} onChange={(e) => setEra(e.target.value)}>
          <option value="">Tutte le epoche</option>
          {eras.map((e) => <option key={e}>{e}</option>)}
        </select>

        <div className="card">
          {ready.length > 0 && (
            <ul className="rows">
              {ready.map((p) => (
                <li key={p.slug}>
                  <Link to={`/filosofi/${p.slug}`}>
                    <strong>{p.name}</strong>
                    <span className="row-thesis">{p.thesis}</span>
                    <IconChevronRight size={18} aria-hidden="true" />
                  </Link>
                </li>
              ))}
            </ul>
          )}
          {pending.length > 0 && (
            <p className="pending">
              {!era && !q ? `Altre ${pending.length} schede sono in preparazione.` : `In preparazione: ${pending.map((p) => p.name).join(', ')}.`}
            </p>
          )}
          {match.length === 0 && <p className="pending">Nessun filosofo corrisponde alla ricerca.</p>}
        </div>
      </div>
    </>
  )
}
