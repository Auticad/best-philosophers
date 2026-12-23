import { IconSearch } from '@tabler/icons-react'
import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import Spinner from '../components/Spinner'
import type { FallacyItem } from '../types'
import { plain } from './HomePage'

export default function FallaciesPage() {
  const [all, setAll] = useState<FallacyItem[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [family, setFamily] = useState('')
  useEffect(() => {
    api<FallacyItem[]>('/api/fallacies').then(setAll).catch((e: Error) => setError(e.message))
  }, [])
  const families = useMemo(() => [...new Set((all ?? []).map((f) => f.family))], [all])
  if (error) return <div className="alert alert-danger" role="alert">{error}</div>
  if (!all) return <Spinner />
  const q = plain(query.trim())
  const match = all.filter((f) => (!family || f.family === family) && plain(`${f.name} ${f.aka ?? ''} ${f.definition}`).includes(q))
  return (
    <>
      <div className="list-head">
        <div>
          <h1 className="page-title">Fallacie</h1>
          <p className="text-secondary mb-0">Ragionamenti che sembrano buoni e non lo sono. Ogni voce spiega anche quando lo stesso passaggio è corretto.</p>
        </div>
        <div className="input-icon">
          <span className="input-icon-addon"><IconSearch size={18} /></span>
          <input type="search" className="form-control" placeholder="Cerca una fallacia" aria-label="Cerca una fallacia" value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>
      </div>
      <div className="home-layout">
        <nav className="era-nav" aria-label="Famiglie">
          {['', ...families].map((f) => (
            <button key={f} type="button" className={'era-link' + (f === family ? ' active' : '')} aria-pressed={f === family} onClick={() => setFamily(f)}>
              <span>{f || 'Tutte'}</span><span className="era-count">{all.filter((x) => !f || x.family === f).length}</span>
            </button>
          ))}
        </nav>
        <select className="form-select era-select" aria-label="Famiglia" value={family} onChange={(e) => setFamily(e.target.value)}>
          <option value="">Tutte le famiglie</option>
          {families.map((f) => <option key={f}>{f}</option>)}
        </select>
        <div className="card">
          <ul className="rows wide">
            {match.map((f) => <li key={f.slug}><Link to={`/fallacie/${f.slug}`}><strong>{f.name}</strong><span className="row-thesis">{f.definition}</span></Link></li>)}
          </ul>
          {match.length === 0 && <p className="pending">Nessuna fallacia corrisponde alla ricerca.</p>}
        </div>
      </div>
    </>
  )
}
