import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link, useLocation } from 'react-router-dom'
import { authApi } from '../api/auth'
import { ApiError } from '../api/client'
import { Button, Field } from '../components/ui'

export default function EmailRequestPage({ purpose }: { purpose: 'verification' | 'password-reset' }) {
  const reset = purpose === 'password-reset'
  const { state } = useLocation()
  const [email, setEmail] = useState<string>(typeof state?.email === 'string' ? state.email : '')
  const { mutate, isPending, isSuccess, error } = useMutation({
    mutationFn: reset ? authApi.forgotPassword : authApi.resendVerification,
    retry: false,
  })

  return (
    <main className="mx-auto max-w-md px-5 pt-[calc(env(safe-area-inset-top)+2.5rem)]">
      <h1 className="text-4xl font-bold tracking-tight">{reset ? 'Восстановление пароля' : 'Новое письмо подтверждения'}</h1>
      <div className="mt-7 rounded-3xl border border-line bg-surface p-5">
        {isSuccess ? (
          <p role="status">{reset
            ? 'Если почта привязана к аккаунту и подтверждена, на неё придёт ссылка для сброса пароля.'
            : 'Если для этого адреса ожидается подтверждение, письмо придёт на почту.'}</p>
        ) : (
          <form className="flex flex-col gap-4" onSubmit={(event) => {
            event.preventDefault()
            mutate(email.trim())
          }}>
            <Field label="Почта при регистрации" type="email" autoComplete="email" autoCapitalize="none"
              required maxLength={255} value={email} onChange={(event) => setEmail(event.target.value)} />
            {error && <p role="alert" className="text-danger">
              {error instanceof ApiError && error.status === 429 ? 'Слишком много запросов. Попробуйте позже.' : error.message}
            </p>}
            <Button disabled={isPending}>{isPending ? 'Отправляем…' : 'Запросить письмо'}</Button>
          </form>
        )}
      </div>
      <Link to="/login" className="mt-5 inline-block font-medium text-accent">Перейти ко входу</Link>
    </main>
  )
}
