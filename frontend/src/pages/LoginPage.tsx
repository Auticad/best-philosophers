import { useState, type FormEvent } from 'react'
import { useAuth } from '../auth'
import Logo from '../components/Logo'

export default function LoginPage() {
  const { signIn } = useAuth()
  const [username, setUsername] = useState('admin')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await signIn(username.trim(), password)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="page page-center">
      <div className="container container-tight py-4">
        <div className="text-center mb-4">
          <h1 className="fw-bold d-flex align-items-center justify-content-center"><Logo size={34} />Best Philosophers</h1>
          <div className="text-secondary">Filosofia, logica e allenamento al ragionamento</div>
        </div>
        <form className="card card-md" onSubmit={submit}>
          <div className="card-body">
            {error && <div className="alert alert-danger" role="alert">{error}</div>}
            <div className="mb-3">
              <label className="form-label" htmlFor="u">Utente</label>
              <input id="u" className="form-control" autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} required />
            </div>
            <div className="mb-3">
              <label className="form-label" htmlFor="p">Password</label>
              <input id="p" type="password" className="form-control" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} autoFocus required />
              <div className="form-hint mt-2">La trovi nel file <code>secrets\admin_password</code> del progetto.</div>
            </div>
            <button className="btn btn-primary w-100" disabled={busy}>{busy ? 'Accesso in corso' : 'Accedi'}</button>
          </div>
        </form>
      </div>
    </main>
  )
}
