import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import Spinner from '../components/Spinner'
import Map3D, { type Layer } from '../components/Map3D'
import { eraHex } from '../eras'
import type { MapData, MapNode } from '../types'

const KIND: Record<string, string> = { ALLIEVO: 'Allievo', CRITICA: 'Critica', RIPRESA: 'Ripresa', CONFRONTO: 'Confronto' }
const href = (n: MapNode) => (n.type === 'FILOSOFO' ? '/filosofi/' : '/fallacie/') + n.slug
const color = (n: MapNode) => (n.type === 'FILOSOFO' ? eraHex(n.group) : '#8d99a8')

export default function MapPage() {
  const [data, setData] = useState<MapData | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [layer, setLayer] = useState<Layer>('storia')
  const [selected, setSelected] = useState<string | null>(null)
  const [neighbours, setNeighbours] = useState(6)
  const [fallacies, setFallacies] = useState(false)
  useEffect(() => {
    api<MapData>('/api/map').then((d) => { setData(d); if (d.semantic) setLayer('somiglianza') }).catch((e: Error) => setError(e.message))
  }, [])
  const byId = useMemo(() => new Map((data?.nodes ?? []).map((n) => [n.id, n])), [data])
  const nodes = useMemo(() => (data?.nodes ?? []).filter((n) => n.type === 'FILOSOFO' || fallacies), [data, fallacies])
  if (error) return <div className="alert alert-danger" role="alert">{error}</div>
  if (!data) return <Spinner />
  const node = selected ? byId.get(selected) : undefined
  const similar = data.similar.filter((s) => s.a === selected && (fallacies || byId.get(s.b)?.type === 'FILOSOFO')).slice(0, neighbours)
  const history = data.historical.filter((h) => h.from === selected || h.to === selected)
  const groups = [...new Set(data.nodes.filter((n) => n.type === 'FILOSOFO').map((n) => n.group))]
  const other = (id: string) => { const n = byId.get(id)!; return <button type="button" className="link-like" onClick={() => setSelected(id)}>{n.name}</button> }

  return (
    <>
      <div className="list-head">
        <h1 className="page-title">Mappa delle idee</h1>
        <div className="map-tools">
          <div className="btn-group" role="group" aria-label="Collegamenti da mostrare">
            <button type="button" className={'btn btn-sm' + (layer === 'storia' ? ' btn-primary' : '')} aria-pressed={layer === 'storia'} onClick={() => setLayer('storia')}>Legami storici</button>
            <button type="button" className={'btn btn-sm' + (layer === 'somiglianza' ? ' btn-primary' : '')} aria-pressed={layer === 'somiglianza'} disabled={!data.semantic} onClick={() => setLayer('somiglianza')}>Somiglianza</button>
          </div>
          {layer === 'somiglianza' && <label className="small">Vicini <input type="range" min={5} max={8} value={neighbours} onChange={(e) => setNeighbours(Number(e.target.value))} /> {neighbours}</label>}
          <label className="form-check mb-0"><input type="checkbox" className="form-check-input" checked={fallacies} onChange={(e) => setFallacies(e.target.checked)} /> <span className="form-check-label">Fallacie</span></label>
        </div>
      </div>
      <div className="map-layout">
        <div className="card map-box">
          <Map3D data={data} nodes={nodes} layer={layer} neighbours={neighbours} selected={selected} color={color} onSelect={setSelected} />
          <div className="map-legend">{groups.map((g) => <span key={g}><i style={{ background: eraHex(g) }} />{g}</span>)}</div>
        </div>
        <aside className="card">
          <div className="card-body">
            <label className="form-label" htmlFor="punto">Filosofo o fallacia</label>
            <select id="punto" className="form-select mb-3" value={selected ?? ''} onChange={(e) => { const v = e.target.value || null; setSelected(v); if (v?.startsWith('fallacia')) setFallacies(true) }}>
              <option value="">Scegli dalla lista o dalla mappa</option>
              <optgroup label="Filosofi">{data.nodes.filter((n) => n.type === 'FILOSOFO').map((n) => <option key={n.id} value={n.id}>{n.name}</option>)}</optgroup>
              <optgroup label="Fallacie">{data.nodes.filter((n) => n.type === 'FALLACIA').map((n) => <option key={n.id} value={n.id}>{n.name}</option>)}</optgroup>
            </select>
            {node ? (
              <>
                <p><Link to={href(node)}>Apri la scheda di {node.name}</Link></p>
                {node.type === 'FILOSOFO' && <>
                  <h2 className="card-title">Legami storici</h2>
                  {history.length === 0 ? <p className="text-secondary">Nessun legame documentato nella raccolta.</p> : (
                    <ul className="map-list">{history.map((h) => (
                      <li key={h.from + h.to + h.kind}>
                        <strong>{h.from === selected ? <>{other(h.to)}</> : <>{other(h.from)}</>}</strong> <span className="badge bg-orange-lt">{KIND[h.kind]}</span>
                        <div className="small">{h.from !== selected && <>Dalla scheda di {byId.get(h.from)?.name}: </>}{h.description}</div>
                        <div className="small text-secondary">{h.sources.map((s, i) => <span key={s.key}>{i > 0 && ', '}{s.url ? <a href={s.url} target="_blank" rel="noreferrer">{s.title}</a> : s.title}</span>)}</div>
                      </li>
                    ))}</ul>
                  )}
                </>}
                {data.semantic && <>
                  <h2 className="card-title">Testi più simili</h2>
                  <ul className="map-list">{similar.map((s) => <li key={s.b}>{other(s.b)} <span className="text-secondary small">{s.similarity.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}</span></li>)}</ul>
                </>}
              </>
            ) : <p className="text-secondary">Trascina per ruotare, usa la rotella per avvicinarti, tocca un punto per vedere i suoi collegamenti.</p>}
            <p className="note mb-0">I legami storici hanno una fonte. La somiglianza è un calcolo sui testi delle schede: dice che parlano di cose vicine, non che un autore abbia influenzato l'altro.{!data.semantic && ' Si attiva quando ci sono gli embedding.'}</p>
          </div>
        </aside>
      </div>
    </>
  )
}
