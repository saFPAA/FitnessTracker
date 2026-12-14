import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { authApi } from '../api/auth'
import { ApiError } from '../api/client'
import { Button, Field } from '../components/ui'
import { useAuth } from '../features/auth/AuthContext'

export function ResetForm({ token, onRestart }: { token: string; onRestart?: () => void }) {
  const { logout } = useAuth()
  const [pending, setPending] = useState(false)
  const [done, setDone] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const values = new FormData(form)
    const password = String(values.get('password'))
    if (new TextEncoder().encode(password).length > 72) {
      setError('Пароль должен занимать не более 72 байт UTF-8.')
      return
    }
    if (password !== values.get('confirmation')) {
      setError('Пароли не совпадают.')
      return
    }
    setPending(true)
    setError('')
    try {
      await authApi.resetPassword(token, password)
      form.reset()
      setDone(true)
      await logout()
    } catch (e) {
      if (onRestart && e instanceof ApiError && e.status === 400 && e.message.startsWith('Ссылка недействительна')) {
        setError('Время для смены пароля истекло. Запросите новый код.')
      } else {
        setError(e instanceof Error ? e.message : 'Не удалось сохранить пароль.')
      }
    } finally {
      setPending(false)
    }
  }

  if (done) return <p role="status">Пароль изменён. Войдите с новым паролем.</p>
  return (
    <form onSubmit={submit} className="flex flex-col gap-4">
      <Field label="Новый пароль" type="password" autoComplete="new-password" name="password" minLength={8} required />
      <Field label="Повторите пароль" type="password" autoComplete="new-password" name="confirmation" required />
      {error && <p role="alert" className="text-danger">{error}</p>}
      <Button disabled={pending}>{pending ? 'Сохраняем…' : 'Сохранить пароль'}</Button>
      {onRestart ? (
        <button type="button" className="font-medium text-accent" disabled={pending} onClick={onRestart}>
          Запросить новый код
        </button>
      ) : (
        <Link to="/forgot-password" className="font-medium text-accent">Запросить новый код</Link>
      )}
    </form>
  )
}

export default function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token')
  return (
    <main className="mx-auto max-w-md px-5 pt-[calc(env(safe-area-inset-top)+2.5rem)]">
      <h1 className="text-4xl font-bold tracking-tight">Новый пароль</h1>
      <div className="mt-7 rounded-3xl border border-line bg-surface p-5">
        {token && /^[A-Za-z0-9_-]{43}$/.test(token)
          ? <ResetForm key={token} token={token} />
          : <>
              <p role="alert">Ссылка неполная или повреждена.</p>
              <Link to="/forgot-password" className="mt-4 inline-block font-medium text-accent">Запросить новый код</Link>
            </>}
      </div>
      <Link to="/login" replace className="mt-5 inline-block font-medium text-accent">Перейти ко входу</Link>
    </main>
  )
}
