import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { DEMO } from './api'
import { useAuth } from './auth'
import Layout from './components/Layout'
import Spinner from './components/Spinner'
import CardEditPage from './pages/CardEditPage'
import CardPage from './pages/CardPage'
import ChatPage from './pages/ChatPage'
import CollectionPage from './pages/CollectionPage'
import FallaciesPage from './pages/FallaciesPage'
import FallacyPage from './pages/FallacyPage'
import GymPage from './pages/GymPage'
import HomePage from './pages/HomePage'
import LoginPage from './pages/LoginPage'
import NotePage from './pages/NotePage'
import QuizPage from './pages/QuizPage'
import SavedCardPage from './pages/SavedCardPage'
import StatusPage from './pages/StatusPage'

// Three.js pesa: si scarica solo quando si apre la mappa
const MapPage = lazy(() => import('./pages/MapPage'))

export default function App() {
  const { me, loading } = useAuth()
  if (loading) return <div className="page page-center text-center"><div className="mx-auto"><Spinner /></div></div>
  if (!me) return <LoginPage />
  const full = (e: ReactNode) => (DEMO ? <Navigate to="/" replace /> : e)
  return (
    <Layout>
      <Suspense fallback={<Spinner />}>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/filosofi/:slug" element={<CardPage />} />
          <Route path="/filosofi/:slug/modifica" element={full(<CardEditPage />)} />
          <Route path="/fallacie" element={<FallaciesPage />} />
          <Route path="/fallacie/:slug" element={<FallacyPage />} />
          <Route path="/quiz" element={<QuizPage />} />
          <Route path="/mappa" element={<MapPage />} />
          <Route path="/chat/:id?" element={full(<ChatPage />)} />
          <Route path="/palestra" element={full(<GymPage />)} />
          <Route path="/raccolta" element={full(<CollectionPage />)} />
          <Route path="/raccolta/:id" element={full(<SavedCardPage />)} />
          <Route path="/appunti/:id" element={full(<NotePage />)} />
          <Route path="/stato" element={full(<StatusPage />)} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </Layout>
  )
}
