import '@tabler/core/dist/css/tabler.min.css'
import './styles.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, HashRouter } from 'react-router-dom'
import { DEMO } from './api'
import App from './App'
import { AuthProvider } from './auth'

// su GitHub Pages non c'e' un server che riporti gli indirizzi alla pagina iniziale
const Router = DEMO ? HashRouter : BrowserRouter

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <Router>
      <AuthProvider>
        <App />
      </AuthProvider>
    </Router>
  </StrictMode>,
)
