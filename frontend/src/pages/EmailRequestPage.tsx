import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { authApi } from '../api/auth'
import { ApiError } from '../api/client'
import { Button, Field } from '../components/ui'
import { ResetForm } from './ResetPasswordPage'

type Purpose = 'verification' | 'password-reset'

function errorText(error: unknown) {
  if (error instanceof ApiError && error.status === 429) {
    return 'Слишком много запросов. Попробуйте позже.'
  }
  return error instanceof Error ? error.message : 'Не удалось выполнить запрос.'
}

export default function EmailRequestPage({ purpose }: { purpose: Purpose }) {
  const reset = purpose === 'password-reset'
  const { state, pathname } = useLocation()
  const navigate = useNavigate()
  const [email, setEmail] = useState<string>(state?.email ?? '')
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [pending, setPending] = useState<'send' | 'verify' | null>(null)
  const [resent, setResent] = useState(false)
  const [verified, setVerified] = useState(false)
  const [resetToken, setResetToken] = useState('')
  const codeSent = state?.codeSent === true
  const send = reset ? authApi.forgotPassword : authApi.resendVerification

  async function requestCode() {
    setPending('send')
    setError('')
    setResent(false)
    try {
      const address = email.trim()
      await send(address)
      setEmail(address)
      setCode('')
      setResent(codeSent)
      navigate(pathname, { replace: true, state: { email: address, codeSent: true } })
    } catch (e) {
      setError(errorText(e))
    } finally {
      setPending(null)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    if (!codeSent) return requestCode()
    setPending('verify')
    setError('')
    setResent(false)
    try {
      if (reset) {
        const { token } = await authApi.verifyResetCode(email, code)
        setResetToken(token)
      } else {
        await authApi.verifyEmailCode(email, code)
        setVerified(true)
      }
      setCode('')
    } catch (e) {
      setError(errorText(e))
    } finally {
      setPending(null)
    }
  }

  function restart() {
    setCode('')
    setError('')
    setResent(false)
    setResetToken('')
    navigate(pathname, { replace: true, state: { email } })
  }

  const title = reset ? 'Восстановление пароля' : 'Подтверждение почты'
  return (
    <main className="mx-auto max-w-md px-5 pt-[calc(env(safe-area-inset-top)+2.5rem)]">
      <h1 className="text-4xl font-bold tracking-tight">{resetToken ? 'Новый пароль' : title}</h1>
      <div className="mt-7 rounded-3xl border border-line bg-surface p-5">
        {verified ? (
          <p role="status">Почта подтверждена. Теперь можно войти.</p>
        ) : resetToken ? (
          <ResetForm token={resetToken} onRestart={restart} />
        ) : (
          <form className="flex flex-col gap-4" onSubmit={submit}>
            {codeSent ? (
              <>
                <p className="text-sm leading-relaxed text-mute">
                  {reset ? 'Код придёт на подтверждённую почту' : 'Проверьте почту'}{' '}
                  <strong className="break-all text-ink">{email}</strong>. Код действует 10 минут.
                </p>
                <Field label="Код из письма" name="code" type="text" inputMode="numeric"
                  autoFocus autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required
                  placeholder="6 цифр" value={code} disabled={!!pending}
                  onChange={event => setCode(event.target.value.replace(/[^0-9]/g, ''))} />
                {resent && <p role="status" className="text-sm">Введите код из последнего письма.</p>}
              </>
            ) : (
              <Field label="Почта при регистрации" type="email" autoComplete="email" autoCapitalize="none"
                required maxLength={255} value={email} disabled={!!pending}
                onChange={event => setEmail(event.target.value)} />
            )}
            {error && <p role="alert" className="text-danger">{error}</p>}
            {codeSent ? (
              <>
                <Button disabled={!!pending || code.length !== 6}>
                  {pending === 'verify' ? 'Проверяем…' : reset ? 'Проверить код' : 'Подтвердить почту'}
                </Button>
                <Button type="button" variant="secondary" disabled={!!pending} onClick={requestCode}>
                  {pending === 'send' ? 'Отправляем…' : 'Отправить код ещё раз'}
                </Button>
                <button type="button" className="font-medium text-accent" disabled={!!pending} onClick={restart}>
                  Изменить адрес
                </button>
              </>
            ) : (
              <Button disabled={!!pending}>{pending ? 'Отправляем…' : 'Получить код'}</Button>
            )}
          </form>
        )}
      </div>
      <Link to="/login" replace className="mt-5 inline-block font-medium text-accent">Перейти ко входу</Link>
    </main>
  )
}
