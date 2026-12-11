import { Box, CircularProgress, CssBaseline, ThemeProvider } from '@mui/material'
import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { RequireAuth } from './components/Guards'
import Layout from './components/Layout'
import { AuthProvider } from './context/AuthContext'
import { NotifyProvider } from './context/Notify'
import { ForgotPasswordPage, LoginPage, RegisterPage, ResetPasswordPage } from './pages/AuthPages'
import CareersPage from './pages/CareersPage'
import CatalogPage from './pages/CatalogPage'
import GuidePage from './pages/GuidePage'
import DomainsPage, { DomainPage } from './pages/DomainsPage'
import HomePage from './pages/HomePage'
import MePage from './pages/MePage'
import OnboardingPage from './pages/OnboardingPage'
import ResourcePage from './pages/ResourcePage'
import { theme } from './theme'

// Espace administrateur chargé à la demande (code splitting)
const AdminDashboard = lazy(() => import('./pages/admin/AdminDashboard'))
const AdminJobs = lazy(() => import('./pages/admin/AdminJobs'))
const AdminLayout = lazy(() => import('./pages/admin/AdminLayout'))
const AdminModels = lazy(() => import('./pages/admin/AdminModels'))
const AdminRecoConfig = lazy(() => import('./pages/admin/AdminRecoConfig'))
const AdminResources = lazy(() => import('./pages/admin/AdminResources'))
const AdminTaxonomy = lazy(() => import('./pages/admin/AdminTaxonomy'))
const AdminUsers = lazy(() => import('./pages/admin/AdminUsers'))
const AdminGuide = lazy(() => import('./pages/admin/AdminGuide'))

export default function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <NotifyProvider>
        <AuthProvider>
          <BrowserRouter>
            <Routes>
              <Route element={<Layout />}>
                <Route index element={<HomePage />} />
                <Route path="catalog" element={<CatalogPage />} />
                <Route path="resources/:id" element={<ResourcePage />} />
                <Route path="domains" element={<DomainsPage />} />
                <Route path="domains/:slug" element={<DomainPage />} />
                <Route path="careers" element={<CareersPage />} />
                <Route path="login" element={<LoginPage />} />
                <Route path="register" element={<RegisterPage />} />
                <Route path="forgot-password" element={<ForgotPasswordPage />} />
                <Route path="reset-password" element={<ResetPasswordPage />} />
                <Route path="onboarding" element={<RequireAuth><OnboardingPage /></RequireAuth>} />
                <Route path="me" element={<RequireAuth><MePage /></RequireAuth>} />
                <Route path="guide" element={<RequireAuth><GuidePage /></RequireAuth>} />
                <Route path="admin" element={<RequireAuth admin><Suspense fallback={<Box sx={{ py: 8, display: 'grid', placeItems: 'center' }}><CircularProgress /></Box>}><AdminLayout /></Suspense></RequireAuth>}>
                  <Route index element={<AdminDashboard />} />
                  <Route path="resources" element={<AdminResources />} />
                  <Route path="taxonomy" element={<AdminTaxonomy />} />
                  <Route path="recommendation" element={<AdminRecoConfig />} />
                  <Route path="models" element={<AdminModels />} />
                  <Route path="jobs" element={<AdminJobs />} />
                  <Route path="users" element={<AdminUsers />} />
                  <Route path="guide" element={<AdminGuide />} />
                </Route>
                <Route path="*" element={<Navigate to="/" replace />} />
              </Route>
            </Routes>
          </BrowserRouter>
        </AuthProvider>
      </NotifyProvider>
    </ThemeProvider>
  )
}
