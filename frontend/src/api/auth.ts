import { apiPublic } from './client'
import type { AuthResponse } from './types'

export const authApi = {
  loginDemo: () => apiPublic<AuthResponse>('/api/auth/demo'),
  login: (body: { username: string; password: string }) =>
    apiPublic<AuthResponse>('/api/auth/login', body),
  register: (body: { username: string; email: string; password: string }) =>
    apiPublic<{ message: string }>('/api/auth/register', body),
  forgotPassword: (email: string) =>
    apiPublic<void>('/api/auth/forgot-password', { email }),
  verifyEmailCode: (email: string, code: string) =>
    apiPublic<void>('/api/auth/verify-email-code', { email, code }),
  verifyResetCode: (email: string, code: string) =>
    apiPublic<{ token: string }>('/api/auth/verify-reset-code', { email, code }),
  resetPassword: (token: string, newPassword: string) =>
    apiPublic<void>('/api/auth/reset-password', { token, newPassword }),
  verifyEmail: (token: string) =>
    apiPublic<void>('/api/auth/verify-email', { token }),
  resendVerification: (email: string) =>
    apiPublic<void>('/api/auth/resend-verification', { email }),
  /** Отзыв refresh-токена на сервере. Ошибки не важны: локально сессия уже закрыта. */
  logout: (refreshToken: string) =>
    apiPublic<void>('/api/auth/logout', { refreshToken }).catch(() => undefined),
}
