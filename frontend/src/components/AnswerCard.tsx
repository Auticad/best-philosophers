import type { ReactNode } from 'react'
import type { Ref } from '../types'
import Text, { AnyLink } from './Text'

const KIND: Record<string, string> = { SCHEDA: 'Scheda', OPERA: 'Opera', ESTRATTO: 'Estratto', LEGAME: 'Legame', FALLACIA: 'Fallacia', APPUNTO: 'Tuo appunto', SITO: 'Sito' }

/** Risposta della chat come scheda: testo, avvisi e fonti citate con il brano su cui si basa. */
export default function AnswerCard({ id, title, body, note, refs, actions }: { id: string; title: string | null; body: string; note?: string | null; refs: Ref[]; actions?: ReactNode }) {
  const anchor = `fonte-${id}`
  return (
    <article className="card answer-card">
      <div className="card-body reading">
        {title && <h2>{title}</h2>}
        <Text anchor={anchor}>{body}</Text>
        {note && <p className="note">{note}</p>}
      </div>
      {refs.length > 0 && (
        <div className="answer-refs">
          <h3>Fonti citate</h3>
          <ol>
            {refs.map((r) => (
              <li key={r.n} id={`${anchor}-${r.n}`}>
                <span className="ref-n">{r.n}</span>
                <div>
                  <AnyLink to={r.link}>{r.heading}</AnyLink> <span className="badge bg-secondary-lt">{KIND[r.kind] ?? r.kind}</span>
                  <details>
                    <summary>Brano usato</summary>
                    <p>{r.text.replace(/\*+/g, '')}</p>
                  </details>
                  {r.sources.length > 0 && (
                    <div className="small text-secondary">
                      {r.sources.map((s, i) => <span key={s.key}>{i > 0 && ', '}{s.url ? <a href={s.url} target="_blank" rel="noreferrer">{s.title}, {s.author}</a> : s.title}</span>)}
                    </div>
                  )}
                </div>
              </li>
            ))}
          </ol>
        </div>
      )}
      {actions && <div className="card-footer d-flex flex-wrap gap-2 no-print">{actions}</div>}
    </article>
  )
}
