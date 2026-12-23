/** Colore Tabler di ogni gruppo: lo stesso in elenco e scheda. */
const COLORS: Record<string, string> = {
  'Grecia antica': 'blue',
  'Ellenismo e Roma': 'cyan',
  Oriente: 'teal',
  Medioevo: 'purple',
  'Età moderna': 'orange',
  Ottocento: 'pink',
  Logici: 'indigo',
  Novecento: 'green',
}

export const eraColor = (era: string) => COLORS[era] ?? 'secondary'

const SKIP = new Set(['d', 'di', 'de'])

export function initials(name: string): string {
  const parts = name.split(/[\s']+/).filter((p) => !SKIP.has(p.toLowerCase()))
  return (parts.length > 1 ? parts[0][0] + parts[1][0] : name.slice(0, 2)).toUpperCase()
}

const HEX: Record<string, string> = {
  'Grecia antica': '#206bc4', 'Ellenismo e Roma': '#17a2b8', Oriente: '#0ca678', Medioevo: '#ae3ec9',
  'Età moderna': '#f76707', Ottocento: '#d6336c', Logici: '#4263eb', Novecento: '#2fb344',
}

/** Gli stessi colori per la mappa, che non usa le classi Tabler. */
export const eraHex = (era: string) => HEX[era] ?? '#667382'
