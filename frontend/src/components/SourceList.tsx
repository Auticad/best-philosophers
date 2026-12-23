import { IconExternalLink } from '@tabler/icons-react'
import type { Source } from '../types'

/** Elenco numerato delle fonti di una pagina. I testi scritti dall'utente non hanno un indirizzo. */
export default function SourceList({ sources }: { sources: Source[] }) {
  return (
    <ol className="sources">
      {sources.map((s) => (
        <li key={s.key}>
          {s.url ? <a href={s.url} target="_blank" rel="noreferrer">{s.title} <IconExternalLink size={14} /></a> : <span>{s.title}</span>}
          <div className="text-secondary small">{s.author}. {s.license}.</div>
          {s.url && <div className="print-only small">{s.url}</div>}
        </li>
      ))}
    </ol>
  )
}
