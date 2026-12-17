import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import AppShell from './components/AppShell'
import { Skeleton } from './components/ui'
import { PublicOnly, RequireAuth } from './features/auth/guards'
import AuthPage from './pages/AuthPage'
import ExercisePage from './pages/ExercisePage'
import ExercisesPage from './pages/ExercisesPage'
import HistoryPage from './pages/HistoryPage'
import ProfilePage from './pages/ProfilePage'
import TodayPage from './pages/TodayPage'
import VerifyEmailPage from './pages/VerifyEmailPage'
import EmailRequestPage from './pages/EmailRequestPage'
import ResetPasswordPage from './pages/ResetPasswordPage'

const WorkoutPage = lazy(() => import('./pages/WorkoutPage'))

export default function App() {
  return (
    <Routes>
      <Route path="verify-email" element={<VerifyEmailPage />} />
      <Route path="resend-verification" element={<EmailRequestPage purpose="verification" />} />
      <Route path="forgot-password" element={<EmailRequestPage key="reset" purpose="password-reset" />} />
      <Route path="reset-password" element={<ResetPasswordPage />} />
      <Route element={<PublicOnly />}>
        <Route path="login" element={<AuthPage mode="login" />} />
        <Route path="register" element={<AuthPage mode="register" />} />
      </Route>
      <Route element={<RequireAuth />}>
        <Route element={<AppShell />}>
          <Route index element={<TodayPage />} />
          <Route path="history" element={<HistoryPage />} />
          <Route path="exercises" element={<ExercisesPage />} />
          <Route path="profile" element={<ProfilePage />} />
        </Route>
        {/* экран тренировки без нижней панели */}
        <Route path="workout/:id" element={
          <Suspense fallback={<Skeleton className="mx-auto mt-6 h-24 max-w-xl" />}>
            <WorkoutPage />
          </Suspense>
        } />
        <Route path="exercises/:id" element={<ExercisePage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
