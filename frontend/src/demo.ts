import type { Area, FallacyDetail, FallacyItem, MapData, Philosopher, QuizArea, QuizOutcome, QuizQuestion, TodayExercise, Detail } from './types'

interface DemoData {
  philosophers: Philosopher[]
  cards: Record<string, Detail>
  fallacies: FallacyItem[]
  fallacyCards: Record<string, FallacyDetail>
  exercises: TodayExercise[]
  quiz: (QuizQuestion & { outcome: Omit<QuizOutcome, 'correct'> })[]
  map: MapData
}

let data: Promise<DemoData> | null = null
const KEY = 'bp-quiz'
const attempts = new Map<string, boolean>(stored())

/** I progressi del quiz restano sul telefono. Se il browser vieta la memoria locale, valgono finche' la pagina e' aperta. */
function stored(): [string, boolean][] {
  try {
    const v: unknown = JSON.parse(localStorage.getItem('bp-quiz') ?? '[]')
    return Array.isArray(v) ? v.filter((x): x is [string, boolean] => Array.isArray(x) && typeof x[0] === 'string' && typeof x[1] === 'boolean') : []
  } catch {
    return []
  }
}

function remember(id: string, correct: boolean) {
  attempts.set(id, correct)
  try {
    localStorage.setItem(KEY, JSON.stringify([...attempts]))
  } catch {
    // memoria non disponibile: si continua senza salvare
  }
}

function shuffle<T>(a: T[]): T[] {
  const l = [...a]
  for (let i = l.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[l[i], l[j]] = [l[j], l[i]]
  }
  return l
}

function found<T>(v: T | undefined): T {
  if (v === undefined) throw new Error('Pagina non trovata')
  return v
}

/** Risponde alle stesse richieste del backend, per la sola parte che si legge e per il quiz. */
export async function demoApi<T>(path: string, body: unknown): Promise<T> {
  data ??= fetch('data.json').then((r) => {
    if (!r.ok) throw new Error('Dati non disponibili. Controlla la connessione e riprova.')
    return r.json() as Promise<DemoData>
  })
  data.catch(() => { data = null })
  const d = await data
  const url = new URL(path, 'http://demo')
  const [, , name, id] = url.pathname.split('/')
  const answer = (): unknown => {
    if (name === 'philosophers') return id ? found(d.cards[id]) : d.philosophers
    if (name === 'fallacies') return id ? found(d.fallacyCards[id]) : d.fallacies
    if (name === 'exercises') return d.exercises[Math.floor(Date.now() / 86_400_000) % d.exercises.length]
    if (name === 'map') return d.map
    if (name === 'quiz' && id === 'progress') {
      const areas: Area[] = ['FALLACIE', 'LOGICA', 'DECISIONI', 'FILOSOFI']
      return areas.map((area): QuizArea => {
        const q = d.quiz.filter((x) => x.area === area)
        return { area, total: q.length, answered: q.filter((x) => attempts.has(x.id)).length, correct: q.filter((x) => attempts.get(x.id)).length }
      })
    }
    if (name === 'quiz' && id) {
      const { outcome } = found(d.quiz.find((x) => x.id === id))
      const correct = (body as { option: string }).option === outcome.right
      remember(id, correct)
      return { correct, ...outcome }
    }
    if (name === 'quiz') {
      const area = url.searchParams.get('area')
      const wrong = url.searchParams.get('only') === 'errori'
      return shuffle(d.quiz.filter((x) => (!area || x.area === area) && (!wrong || attempts.get(x.id) === false)))
        .slice(0, Number(url.searchParams.get('count') ?? 10))
        .map((x) => ({ id: x.id, area: x.area, question: x.question, options: shuffle(x.options) }))
    }
    throw new Error('Questa funzione è disponibile solo nell’app installata sul computer.')
  }
  return answer() as T
}
