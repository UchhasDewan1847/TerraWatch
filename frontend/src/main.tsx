import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router'
import { ApiError } from './api/client'
import { AuthProvider } from './auth/AuthProvider'
import { Layout } from './components/Layout'
import { RequireAuth } from './components/RequireAuth'
import './index.css'
import { LiveProvider } from './live/LiveProvider'
import { AlertsPage } from './pages/AlertsPage'
import { AskPage, ImportPage, PredictionPage, ReportsPage, TeamPage } from './pages/lazy'
import { LoginPage } from './pages/LoginPage'
import { MapPage } from './pages/MapPage'
import { RegisterPage } from './pages/RegisterPage'
import { SitesPage } from './pages/SitesPage'

const queries = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // Trying again cannot fix a request the server has refused, except for "too many requests"
      retry: (count, error) => count < 2 && !(error instanceof ApiError && error.status < 500 && error.status !== 429),
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queries}>
      <AuthProvider>
        <LiveProvider>
          <BrowserRouter>
            <Routes>
              <Route element={<Layout />}>
                <Route index element={<MapPage />} />
                <Route path="login" element={<LoginPage />} />
                <Route path="register" element={<RegisterPage />} />
                <Route
                  path="alerts"
                  element={
                    <RequireAuth>
                      <AlertsPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="sites"
                  element={
                    <RequireAuth>
                      <SitesPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="sites/:id/prediction"
                  element={
                    <RequireAuth>
                      <PredictionPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="ask"
                  element={
                    <RequireAuth>
                      <AskPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="reports"
                  element={
                    <RequireAuth manager>
                      <ReportsPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="import"
                  element={
                    <RequireAuth manager>
                      <ImportPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="team"
                  element={
                    <RequireAuth manager>
                      <TeamPage />
                    </RequireAuth>
                  }
                />
                <Route path="*" element={<main className="page">This page does not exist.</main>} />
              </Route>
            </Routes>
          </BrowserRouter>
        </LiveProvider>
      </AuthProvider>
    </QueryClientProvider>
  </StrictMode>,
)
