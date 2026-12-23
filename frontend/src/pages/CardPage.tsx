import { IconArrowLeft, IconBarbell, IconBook, IconBulb, IconMathFunction, IconPencil, IconQuote, IconShare2, IconUser } from '@tabler/icons-react'
import { useEffect, useState, type ReactNode } from 'react'
import Markdown from 'react-markdown'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { api, DEMO } from '../api'
import PrintButton from '../components/PrintButton'
import SourceList from '../components/SourceList'
import { eraColor, initials } from '../eras'
import type { Card, Detail, Source } from '../types'

const RELATION: Record<string, string> = { ALLIEVO: 'Allievo', CRITICA: 'Critica', RIPRESA: 'Ripresa', CONFRONTO: 'Confronto' }

const TABS = [
  { id: 'vita', label: 'Vita', icon: IconUser },
  { id: 'logica', label: 'Logica', icon: IconMathFunction },
  { id: 'pensiero', label: 'Pensiero', icon: IconBulb },
  { id: 'opere', label: 'Opere', icon: IconBook },
  { id: 'estratti', label: 'Estratti', icon: IconQuote },
  { id: 'legami', label: 'Legami', icon: IconShare2 },
  { id: 'allenati', label: 'Allenati', icon: IconBarbell },
] as const

function Refs({ keys, cited }: { keys: string[]; cited: Source[] }) {
  return (
    <div className="refs">
      Fonti:{' '}
      {keys.map((k) => {
        const i = cited.findIndex((s) => s.key === k)
        if (!cited[i].url) return <span key={k} className="badge bg-orange-lt">{cited[i].title}</span>
        return <a key={k} href={cited[i].url} target="_blank" rel="noreferrer" className="badge bg-blue-lt" title={`${cited[i].title}, ${cited[i].author}`}>{i + 1}</a>
      })}
    </div>
  )
}

function Exercise({ x, printed }: { x: Card['exercises'][number]; printed?: boolean }) {
  const [shown, setOpen] = useState(false)
  const open = shown || printed
  return (
    <section className="exercise">
      <h3>{x.title}</h3>
      <div className="situation"><Markdown>{x.situation}</Markdown></div>
      <p className="fw-medium">{x.question}</p>
      <button className="btn btn-outline-primary no-print" aria-expanded={open} onClick={() => setOpen(!shown)}>{open ? 'Nascondi la risposta' : 'Mostra la risposta'}</button>
      {open && <div className="answer md"><Markdown>{x.answer}</Markdown></div>}
    </section>
  )
}

export default function CardPage() {
  const { slug } = useParams()
  const [params, setParams] = useSearchParams()
  const [d, setD] = useState<Detail | null>(null)
  const [error, setError] = useState<string | null>(null)
  const tab = TABS.find((t) => t.id === params.get('vista'))?.id ?? 'vita'

  useEffect(() => {
    let alive = true
    setD(null)
    setError(null)
    api<Detail>(`/api/philosophers/${slug}`)
      .then((r) => alive && setD(r))
      .catch((e: Error) => alive && setError(e.message))
    return () => {
      alive = false
    }
  }, [slug])

  const back = <Link to="/" className="btn btn-ghost-secondary btn-sm mb-3 no-print"><IconArrowLeft size={16} className="me-1" />Tutti i filosofi</Link>
  if (error) return <>{back}<div className="alert alert-danger" role="alert">{error}</div></>
  if (!d) return <div className="spinner-border text-primary" role="status" aria-label="Caricamento" />
  const { philosopher: p, card, cited } = d
  const color = eraColor(p.era)

  const head = (
    <>
      {back}
      <div className="page-head">
        <span className={`avatar avatar-lg bg-${color}-lt`} aria-hidden="true">{initials(p.name)}</span>
        <div>
          <h1 className="page-title">{p.name}</h1>
          {p.thesis && <div className="lead-thesis">{p.thesis}</div>}
          {d.edited && <span className="badge bg-orange-lt mt-1">Scheda modificata da te</span>}
        </div>
        {card && (
          <div className="page-actions no-print">
            {!DEMO && <Link to={`/filosofi/${p.slug}/modifica`} className="btn btn-outline-secondary btn-sm"><IconPencil size={16} className="me-1" />Modifica</Link>}
            <PrintButton />
          </div>
        )}
      </div>
    </>
  )
  if (!card) return <>{head}<div className="card card-body text-secondary">Questa scheda è in preparazione.</div></>

  const section = (kind: string) =>
    card.sections.filter((s) => s.kind === kind).map((s) => (
      <section key={s.title}>
        <h2>{s.title}</h2>
        <div className="md"><Markdown>{s.body}</Markdown></div>
        <Refs keys={s.sources} cited={cited} />
      </section>
    ))

  const content: Record<(typeof TABS)[number]['id'], ReactNode> = {
    vita: section('VITA'),
    logica: section('LOGICA'),
    pensiero: section('PENSIERO'),
    opere: card.works.map((w) => (
      <section key={w.title} className="entry">
        <h3>{w.title}</h3>
        <div className="text-secondary small mb-2">{[w.originalTitle, w.dating].filter(Boolean).join(' · ')}</div>
        <div className="md"><Markdown>{w.summary}</Markdown></div>
        <Refs keys={w.sources} cited={cited} />
      </section>
    )),
    estratti: p.rightsProtected ? (
      <div className="alert alert-info mb-0">Le opere di {p.name} sono ancora protette dal diritto d'autore. Qui trovi solo sintesi scritte per il progetto.</div>
    ) : (
      card.excerpts.map((e) => (
        <figure key={e.original} className="entry excerpt">
          <blockquote>{e.translation}</blockquote>
          <p className="original" dir="auto">{e.original}</p>
          <figcaption className="text-secondary small">{e.locus}. Originale {e.lang}. {e.translator}.</figcaption>
          <Refs keys={[e.source]} cited={cited} />
        </figure>
      ))
    ),
    legami: card.relations.length === 0 ? (
      <p className="text-secondary mb-0">Nessun legame storico documentato con gli altri filosofi della raccolta.</p>
    ) : card.relations.map((r) => (
      <section key={r.to + r.kind} className="entry">
        <div className="d-flex align-items-center gap-2 mb-2">
          <Link to={`/filosofi/${r.to}`} className="fw-bold">{r.toName}</Link>
          <span className="badge bg-secondary-lt">{RELATION[r.kind] ?? r.kind}</span>
        </div>
        <p>{r.description}</p>
        <Refs keys={r.sources} cited={cited} />
      </section>
    )),
    allenati: card.exercises.map((x) => <Exercise key={x.title} x={x} />),
  }

  return (
    <>
      {head}
      <div className="card-layout">
        <div className="card">
          <div className="card-header no-print">
            <ul className="nav nav-tabs card-header-tabs" role="tablist">
              {TABS.map((t) => (
                <li key={t.id} className="nav-item" role="presentation">
                  <button type="button" role="tab" id={`tab-${t.id}`} aria-selected={tab === t.id} aria-controls="pannello" className={'nav-link' + (tab === t.id ? ' active' : '')} onClick={() => setParams({ vista: t.id }, { replace: true })}>
                    <t.icon size={18} className="me-1" />{t.label}
                  </button>
                </li>
              ))}
            </ul>
          </div>
          <div className="card-body reading no-print" role="tabpanel" id="pannello" aria-labelledby={`tab-${tab}`}>{content[tab]}</div>
          {/* in stampa esce la scheda intera, con le risposte degli esercizi */}
          <div className="print-only reading">
            {TABS.map((t) => (
              <div key={t.id} className="print-part">
                <div className="print-label">{t.label}</div>
                {t.id === 'allenati' ? card.exercises.map((x) => <Exercise key={x.title} x={x} printed />) : content[t.id]}
              </div>
            ))}
          </div>
        </div>
        <aside>
          <div className="card mb-3">
            <div className="card-body">
              <dl className="facts">
                <dt>Epoca</dt><dd><span className={`badge bg-${color}-lt`}>{p.era}</span></dd>
                <dt>Nascita</dt><dd>{p.born}</dd>
                <dt>Morte</dt><dd>{p.died}</dd>
                <dt>Luoghi</dt><dd>{card.places}</dd>
                <dt>Lingua</dt><dd>{card.language}</dd>
              </dl>
            </div>
          </div>
          <div className="card">
            <div className="card-header"><h2 className="card-title">Fonti</h2></div>
            <SourceList sources={cited} />
          </div>
        </aside>
      </div>
    </>
  )
}
