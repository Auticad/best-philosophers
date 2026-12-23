import { useCallback, useEffect, useRef, useState } from 'react'

// Tipi minimi della Web Speech API (non presenti in lib.dom)
interface SpeechEventLike { resultIndex: number; results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }> }
interface RecognitionLike {
  lang: string
  continuous: boolean
  interimResults: boolean
  onresult: ((e: SpeechEventLike) => void) | null
  onend: (() => void) | null
  onerror: ((e: { error: string }) => void) | null
  start: () => void
  stop: () => void
}
type RecognitionCtor = new () => RecognitionLike

function ctor(): RecognitionCtor | null {
  const w = window as unknown as { SpeechRecognition?: RecognitionCtor; webkitSpeechRecognition?: RecognitionCtor }
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null
}

/** Dettatura con la Web Speech API. In Chrome ed Edge l'audio va al servizio di riconoscimento del browser: l'interfaccia lo dice. */
export function useDictation(onFinal: (text: string) => void) {
  const supported = ctor() !== null
  const [listening, setListening] = useState(false)
  const [interim, setInterim] = useState('')
  const [error, setError] = useState<string | null>(null)
  const rec = useRef<RecognitionLike | null>(null)
  const done = useRef(onFinal)
  useEffect(() => {
    done.current = onFinal
  })

  const stop = useCallback(() => rec.current?.stop(), [])
  const start = useCallback(() => {
    const C = ctor()
    if (!C) return
    setError(null)
    const r = new C()
    r.lang = 'it-IT'
    r.continuous = true
    r.interimResults = true
    r.onresult = (e) => {
      let partial = ''
      for (let i = e.resultIndex; i < e.results.length; i++) {
        const x = e.results[i]
        if (x.isFinal) done.current(x[0].transcript.trim())
        else partial += x[0].transcript
      }
      setInterim(partial)
    }
    r.onerror = (e) => setError(e.error === 'not-allowed' ? 'Il browser non ha il permesso di usare il microfono.' : e.error === 'no-speech' ? 'Non ho sentito nulla.' : 'La dettatura si è interrotta.')
    r.onend = () => {
      setListening(false)
      setInterim('')
    }
    rec.current = r
    r.start()
    setListening(true)
  }, [])
  useEffect(() => () => rec.current?.stop(), [])
  return { supported, listening, interim, error, start, stop }
}
