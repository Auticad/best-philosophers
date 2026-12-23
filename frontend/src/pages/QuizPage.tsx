import { IconCheck, IconX } from '@tabler/icons-react'
import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import PrintButton from '../components/PrintButton'
import type { Area, QuizArea, QuizOutcome, QuizQuestion } from '../types'

const AREAS: Record<Area, string> = { FALLACIE: 'Riconoscere le fallacie', LOGICA: 'Logica', DECISIONI: 'Decisioni', FILOSOFI: 'Filosofi' }

interface Given { q: QuizQuestion; option: string; outcome: QuizOutcome }

/** Le etichette dicono che cosa fare dopo, non danno un voto alla persona. */
function level(done: number, right: number, total: number): string {
  if (done < Math.min(5, total)) return 'Ancora poche risposte per dirlo'
  const r = right / done
  return r >= 0.85 ? 'Solido' : r >= 0.6 ? 'Buono, con qualche incertezza' : 'Da allenare'
}

export default function QuizPage() {
  const [areas, setAreas] = useState<QuizArea[]>([])
  const [area, setArea] = useState<Area | ''>('')
  const [count, setCount] = useState(10)
  const [questions, setQuestions] = useState<QuizQuestion[] | null>(null)
  const [given, setGiven] = useState<Given[]>([])
  const [error, setError] = useState<string | null>(null)
  const [next, setNext] = useState(0)

  const load = useCallback(() => api<QuizArea[]>('/api/quiz/progress').then(setAreas).catch((e: Error) => setError(e.message)), [])
  useEffect(() => { void load() }, [load])

  async function start(only = '') {
    setError(null)
    try {
      const l = await api<QuizQuestion[]>(`/api/quiz?area=${only ? '' : area}&count=${only ? 100 : count}&only=${only}`)
      setGiven([])
      setNext(0)
      setQuestions(l)
    } catch (e) {
      setError((e as Error).message)
    }
  }
  async function answer(q: QuizQuestion, option: string) {
    try {
      const outcome = await api<QuizOutcome>(`/api/quiz/${q.id}`, { body: { option } })
      setGiven((g) => [...g, { q, option, outcome }])
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const alert = error && <div className="alert alert-danger" role="alert">{error}</div>
  const wrong = areas.reduce((n, a) => n + a.answered - a.correct, 0)

  if (!questions) {
    return (
      <>
        <h1 className="page-title mb-1">Quiz di autovalutazione</h1>
        <p className="text-secondary">Cento domande per capire dove il tuo ragionamento è solido. Conta l'ultima risposta che hai dato a ogni domanda.</p>
        {alert}
        <div className="card mb-3">
          <div className="card-body quiz-start">
            <label><span className="form-label">Argomento</span>
              <select className="form-select" value={area} onChange={(e) => setArea(e.target.value as Area | '')}>
                <option value="">Tutti gli argomenti</option>
                {areas.map((a) => <option key={a.area} value={a.area}>{AREAS[a.area]}</option>)}
              </select>
            </label>
            <label><span className="form-label">Domande</span>
              <select className="form-select" value={count} onChange={(e) => setCount(Number(e.target.value))}>
                {[5, 10, 20, 100].map((n) => <option key={n} value={n}>{n === 100 ? 'Tutte' : n}</option>)}
              </select>
            </label>
            <button type="button" className="btn btn-primary" onClick={() => void start()}>Inizia</button>
            {wrong > 0 && <button type="button" className="btn btn-outline-primary" onClick={() => void start('errori')}>Ripassa {wrong === 1 ? "l'errore" : `i ${wrong} errori`}</button>}
          </div>
        </div>
        <div className="card">
          <ul className="progress-rows">
            {areas.map((a) => (
              <li key={a.area}>
                <strong>{AREAS[a.area]}</strong>
                <div className="progress" role="img" aria-label={`${a.correct} giuste, ${a.answered - a.correct} sbagliate su ${a.total}`}>
                  <div className="progress-bar bg-green" style={{ width: `${(a.correct / a.total) * 100}%` }} />
                  <div className="progress-bar bg-red" style={{ width: `${((a.answered - a.correct) / a.total) * 100}%` }} />
                </div>
                <span className="text-secondary small">Giuste {a.correct} su {a.answered}, ancora da vedere {a.total - a.answered}. {level(a.answered, a.correct, a.total)}.</span>
              </li>
            ))}
          </ul>
        </div>
      </>
    )
  }

  const back = <button type="button" className="btn btn-ghost-secondary btn-sm no-print" onClick={() => { setQuestions(null); void load() }}>Chiudi il quiz</button>
  if (questions.length === 0) return <>{back}<p className="mt-3">Nessuna domanda da ripassare.</p></>

  if (next >= questions.length) {
    const right = given.filter((g) => g.outcome.correct).length
    const errors = given.filter((g) => !g.outcome.correct)
    return (
      <>
        <div className="page-head">
          <div>
            <h1 className="page-title">{right === 1 ? '1 risposta giusta' : `${right} risposte giuste`} su {given.length}</h1>
            <div className="lead-thesis">{errors.length === 0 ? 'Nessun errore. Prova un argomento diverso o tutte le domande.' : 'Gli errori sono la parte utile: leggi la spiegazione, poi riprova tra qualche giorno.'}</div>
          </div>
          <div className="page-actions"><PrintButton />{back}</div>
        </div>
        {errors.map((g) => (
          <div key={g.q.id} className="card mb-3">
            <div className="card-body reading">
              <h3>{g.q.question}</h3>
              <p className="mb-1"><span className="text-secondary">Hai risposto:</span> {g.option}</p>
              <p><span className="text-secondary">Risposta giusta:</span> <strong>{g.outcome.right}</strong></p>
              <p className="mb-0">{g.outcome.explanation} {g.outcome.link && <Link to={g.outcome.link} className="no-print">Approfondisci</Link>}</p>
            </div>
          </div>
        ))}
      </>
    )
  }

  const q = questions[next]
  const done = given.find((g) => g.q.id === q.id)
  return (
    <div className="quiz">
      <div className="d-flex align-items-center justify-content-between mb-2"><span className="text-secondary">Domanda {next + 1} di {questions.length}, {AREAS[q.area].toLowerCase()}</span>{back}</div>
      {alert}
      <div className="card">
        <div className="card-body reading">
          <h2>{q.question}</h2>
          <div className="options">
            {q.options.map((o) => {
              const state = !done ? '' : o === done.outcome.right ? ' right' : o === done.option ? ' wrong' : ' off'
              return (
                <button key={o} type="button" className={'option' + state} disabled={!!done} onClick={() => void answer(q, o)}>
                  <span>{o}</span>
                  {state === ' right' && <IconCheck size={18} aria-label="Risposta giusta" />}
                  {state === ' wrong' && <IconX size={18} aria-label="La tua risposta, sbagliata" />}
                </button>
              )
            })}
          </div>
          {done && (
            <div className="answer" role="status">
              <p><strong>{done.outcome.correct ? 'Giusto.' : 'Non è questa.'}</strong> {done.outcome.explanation}</p>
              <p className="small mb-0">
                {done.outcome.link && <><Link to={done.outcome.link}>Approfondisci</Link>. </>}
                Fonti: {done.outcome.cited.map((s, i) => <span key={s.key}>{i > 0 && ', '}<a href={s.url} target="_blank" rel="noreferrer">{s.title}, {s.author}</a></span>)}.
              </p>
            </div>
          )}
          {done && <button type="button" className="btn btn-primary mt-3" autoFocus onClick={() => setNext(next + 1)}>{next + 1 === questions.length ? 'Vedi il risultato' : 'Prossima domanda'}</button>}
        </div>
      </div>
    </div>
  )
}
