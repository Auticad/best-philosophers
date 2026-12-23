import Markdown from 'react-markdown'
import { Link } from 'react-router-dom'

/**
 * Markdown delle risposte. Le citazioni [n] diventano collegamenti alla fonte n; ogni altro collegamento scritto
 * dal modello resta testo semplice, perche' potrebbe essere inventato.
 */
export default function Text({ children, anchor }: { children: string; anchor?: string }) {
  const body = anchor ? children.replace(/\[(\d{1,2})\](?!\()/g, `[$1](#${anchor}-$1)`) : children
  return (
    <div className="md">
      <Markdown
        components={{
          a: ({ href, children: c }) =>
            anchor && href?.startsWith('#' + anchor) ? (
              <button type="button" className="cite" aria-label={`Vai alla fonte ${String(c)}`} onClick={() => document.getElementById(href.slice(1))?.scrollIntoView({ behavior: 'smooth', block: 'center' })}>{c}</button>
            ) : (
              <>{c}</>
            ),
          img: () => null,
          h1: ({ children: c }) => <h3>{c}</h3>,
          h2: ({ children: c }) => <h3>{c}</h3>,
        }}
      >
        {body}
      </Markdown>
    </div>
  )
}

/** Collegamento interno o esterno, secondo l'indirizzo. */
export function AnyLink({ to, children }: { to: string; children: React.ReactNode }) {
  return to.startsWith('/') ? <Link to={to}>{children}</Link> : <a href={to} target="_blank" rel="noreferrer">{children}</a>
}
