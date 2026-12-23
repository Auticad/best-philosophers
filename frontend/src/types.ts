export interface Me {
  id: string
  username: string
  role: 'ADMIN' | 'USER'
}

export interface Status {
  postgres: string
  pgvector: string
  chatProvider: 'anthropic' | 'openai'
  chatModel: string
  chatKey: boolean
  embeddingModel: string
  embeddingKey: boolean
  weeklyMaxEur: number
  dailyMaxRequests: number
  consumption: Consumption
  passages: number
  embedded: number
  externalSearch: boolean
  allowedSites: string[]
}

export interface Consumption {
  weekEur: number
  weekMaxEur: number
  todayRequests: number
  dayMaxRequests: number
}

export interface Philosopher {
  slug: string
  name: string
  era: string
  rightsProtected: boolean
  ready: boolean
  thesis: string | null
  born: string | null
  died: string | null
}

export interface Source {
  key: string
  title: string
  author: string
  url: string
  license: string
  accessed: string
}

export interface Card {
  slug: string
  thesis: string
  born: string | null
  died: string | null
  places: string | null
  language: string | null
  sections: { kind: 'VITA' | 'LOGICA' | 'PENSIERO'; title: string; body: string; sources: string[] }[]
  works: { title: string; originalTitle: string | null; dating: string | null; summary: string; sources: string[] }[]
  excerpts: { locus: string; lang: string; original: string; translation: string; translator: string; source: string }[]
  relations: { to: string; toName: string; kind: string; description: string; sources: string[] }[]
  exercises: { title: string; situation: string; question: string; answer: string }[]
}

export interface Detail {
  philosopher: Philosopher
  card: Card | null
  cited: Source[]
  edited: boolean
}

export interface TodayExercise {
  slug: string
  name: string
  title: string
  situation: string
  question: string
}

export interface FallacyItem {
  slug: string
  name: string
  aka: string | null
  family: string
  definition: string
}

export interface Fallacy extends FallacyItem {
  example: string
  why: string
  reply: string
  legitimate: string
  sources: string[]
}

export interface FallacyDetail {
  fallacy: Fallacy
  cited: Source[]
  edited: boolean
  related: FallacyItem[]
}

export type Area = 'FALLACIE' | 'LOGICA' | 'DECISIONI' | 'FILOSOFI'

export interface QuizQuestion {
  id: string
  area: Area
  question: string
  options: string[]
}

export interface QuizOutcome {
  correct: boolean
  right: string
  explanation: string
  link: string | null
  cited: Source[]
}

export interface QuizArea {
  area: Area
  total: number
  answered: number
  correct: number
}

export type Mode = 'DOMANDA' | 'CONFRONTO' | 'DECISIONE' | 'DIBATTITO'

export interface Ref {
  n: number
  kind: string
  heading: string
  text: string
  link: string
  similarity: number | null
  sources: Source[]
}

export interface Reply {
  id: number
  conversation: string | null
  title: string
  body: string
  sources: Ref[]
  note: string | null
  refused: boolean
  consumption: Consumption
}

export interface ConversationItem {
  id: string
  mode: Mode
  title: string
  updated: string
}

export interface ChatMessage {
  id: number
  role: 'UTENTE' | 'APP'
  title: string | null
  body: string
  sources: Ref[]
  note: string | null
}

export interface Attachment {
  id: string
  filename: string
  type: 'PDF' | 'DOCX' | 'IMMAGINE'
  text: string
  truncated: boolean
}

export interface Note {
  id: string
  title: string
  body: string
  origin: string
  philosopher: string | null
  philosopherName: string | null
  updated: string
}

export interface SavedCard {
  id: string
  title: string
  question: string
  body: string
  sources: Ref[]
  edited: boolean
  created: string
}

export interface Analysis {
  thesis: string
  premises: string[]
  assumptions: string[]
  findings: { slug: string; name: string; quote: string; why: string; legitimate: string }[]
  solid: string
  better: string
  questions: string[]
  discarded: number
  consumption: Consumption
}

export interface MapNode {
  id: string
  type: 'FILOSOFO' | 'FALLACIA'
  slug: string
  name: string
  group: string
  x: number
  y: number
  z: number
}

export interface MapData {
  semantic: boolean
  nodes: MapNode[]
  similar: { a: string; b: string; similarity: number }[]
  historical: { from: string; to: string; kind: string; description: string; sources: Source[] }[]
}

export interface Report {
  name: string
  method: string
  passed: number
  total: number
  target: number
  misses: { input: string; expected: string; got: string }[]
}
