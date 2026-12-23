import { IconAlertTriangle, IconBarbell, IconBookmark, IconChecklist, IconCube3dSphere, IconLogout, IconMessage, IconSettings, IconUsers } from '@tabler/icons-react'
import { useEffect, useRef, type ReactNode } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { DEMO } from '../api'
import { useAuth } from '../auth'
import Logo from './Logo'
import Update from './Update'

const PAGES = [
  { to: '/', label: 'Filosofi', icon: IconUsers, demo: true },
  { to: '/fallacie', label: 'Fallacie', icon: IconAlertTriangle, demo: true },
  { to: '/quiz', label: 'Quiz', icon: IconChecklist, demo: true },
  { to: '/chat', label: 'Chat', icon: IconMessage, demo: false },
  { to: '/palestra', label: 'Palestra', icon: IconBarbell, demo: false },
  { to: '/mappa', label: 'Mappa', icon: IconCube3dSphere, demo: true },
  { to: '/raccolta', label: 'Raccolta', icon: IconBookmark, demo: false },
]

export default function Layout({ children }: { children: ReactNode }) {
  const { signOut } = useAuth()
  const { pathname } = useLocation()
  const nav = useRef<HTMLElement>(null)
  // sul telefono il menu scorre: la voce attiva resta visibile
  useEffect(() => {
    const a = nav.current?.querySelector<HTMLElement>('.active')
    if (a && nav.current) nav.current.scrollLeft = a.offsetLeft - nav.current.offsetLeft - 60
  }, [pathname])
  return (
    <div className="page">
      <header className="navbar no-print">
        <div className="container-xl">
          <Link to="/" className="navbar-brand fw-bold text-decoration-none"><Logo /> Best Philosophers</Link>
          <nav ref={nav} className="top-nav" aria-label="Pagine">
            {PAGES.filter((p) => p.demo || !DEMO).map((p) => (
              <NavLink key={p.to} to={p.to} end={p.to === '/'} className={({ isActive }) => 'nav-link' + (isActive ? ' active' : '')}>
                <p.icon size={18} className="me-1" />{p.label}
              </NavLink>
            ))}
          </nav>
          {DEMO ? <span className="badge bg-orange-lt">Dimostrazione</span> : (
            <div className="d-flex align-items-center gap-1">
              <NavLink to="/stato" className="btn btn-icon btn-ghost-secondary" aria-label="Stato e consumi" title="Stato e consumi"><IconSettings size={20} /></NavLink>
              <button type="button" className="btn btn-icon btn-ghost-secondary" aria-label="Esci" title="Esci" onClick={() => void signOut()}><IconLogout size={20} /></button>
            </div>
          )}
        </div>
      </header>
      {DEMO && <Update />}
      <main className="page-wrapper">
        <div className="page-body mt-3">
          <div className="container-xl">{children}</div>
        </div>
      </main>
    </div>
  )
}
