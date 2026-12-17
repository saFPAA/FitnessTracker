import { useEffect, useState, type ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Button, Field } from '../components/ui'
import { ApiError } from '../api/client'
import { useAuth } from '../features/auth/AuthContext'
import { demoLoginError } from '../features/auth/demo'
import { mmss } from '../lib/format'

const loginSchema = z.object({
  username: z.string().trim().min(1, 'Введите логин'),
  password: z.string().min(1, 'Введите пароль'),
})
const registerSchema = z.object({
  username: z.string().trim().min(1, 'Введите логин'),
  email: z.email('Введите корректную почту'),
  password: z.string().min(8, 'Минимум 8 символов'),
})
type LoginValues = z.infer<typeof loginSchema>
type RegisterValues = z.infer<typeof registerSchema>

function Frame({ title, lead, children, footer }: { title: string; lead: string; children: ReactNode; footer: ReactNode }) {
  return (
    <div className="mx-auto max-w-md px-5 pt-[calc(env(safe-area-inset-top)+2.5rem)] pb-[calc(env(safe-area-inset-bottom)+2rem)]">
      <h1 className="text-4xl leading-[1.05] font-bold tracking-tight">{title}</h1>
      <p className="mt-3 max-w-sm text-sm leading-relaxed text-mute">{lead}</p>
      <div className="mt-7 rounded-3xl border border-line bg-surface p-5">{children}</div>
      <p className="mt-5 text-center text-sm text-mute">{footer}</p>
    </div>
  )
}

function ShowToggle({ shown, onToggle }: { shown: boolean; onToggle: () => void }) {
  return (
    <button type="button" onClick={onToggle} className="min-h-11 rounded-lg px-3 text-sm font-medium text-accent">
      {shown ? 'Скрыть' : 'Показать'}
    </button>
  )
}

function FormError({ message }: { message: string | null }) {
  return message ? (
    <p role="alert" className="rounded-xl border border-danger px-4 py-3 text-sm text-danger">
      {message}
    </p>
  ) : null
}

const errText = (e: unknown) => (e instanceof Error ? e.message : 'Не удалось выполнить запрос')

function LoginForm() {
  const { login, loginDemo } = useAuth()
  const [error, setError] = useState<string | null>(null)
  const [demoError, setDemoError] = useState<string | null>(null)
  const [openingDemo, setOpeningDemo] = useState(false)
  const [retry, setRetry] = useState<{ until: number; seconds: number } | null>(null)
  const [shown, setShown] = useState(false)
  const { register, handleSubmit, clearErrors, formState: { errors, isSubmitting } } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
  })
  const onSubmit = handleSubmit(async (v) => {
    if (openingDemo) return
    setError(null)
    setDemoError(null)
    try {
      await login(v)
    } catch (e) {
      setError(errText(e))
    }
  })

  const until = retry?.until
  useEffect(() => {
    if (!until) return
    // В фоновой вкладке браузер может пропускать тики таймера.
    const timer = setInterval(() => {
      const seconds = Math.ceil((until - Date.now()) / 1000)
      setRetry(seconds > 0 ? { until, seconds } : null)
    }, 1000)
    return () => clearInterval(timer)
  }, [until])

  const openDemo = async () => {
    if (openingDemo || isSubmitting || retry) return
    clearErrors()
    setError(null)
    setDemoError(null)
    setOpeningDemo(true)
    try {
      await loginDemo()
    } catch (e) {
      if (e instanceof ApiError && e.status === 429 && e.retryAfterSeconds) {
        const seconds = e.retryAfterSeconds
        setRetry({ until: Date.now() + seconds * 1000, seconds })
      } else {
        setDemoError(demoLoginError(e))
      }
    } finally {
      setOpeningDemo(false)
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate className="flex flex-col gap-3.5">
      <button
        type="button"
        disabled={isSubmitting || openingDemo || !!retry}
        aria-busy={openingDemo}
        onClick={() => void openDemo()}
        className="dashboard-hero flex min-h-20 w-full items-center gap-3 p-3.5 text-left hover:border-accent/60 active:scale-[.99] disabled:cursor-default"
      >
        <span className="grid size-11 shrink-0 place-items-center rounded-2xl bg-accent text-accent-ink" aria-hidden="true">
          {openingDemo ? (
            <span className="size-5 rounded-full border-2 border-current border-r-transparent motion-safe:animate-spin" />
          ) : (
            <svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor">
              <path d="M7 5.4a1.4 1.4 0 0 1 2.12-1.2l10.65 6.6a1.4 1.4 0 0 1 0 2.4L9.12 19.8A1.4 1.4 0 0 1 7 18.6Z" />
            </svg>
          )}
        </span>
        <span className="min-w-0 flex-1">
          <span className="block font-semibold leading-tight" aria-live="polite">
            {openingDemo ? 'Открываем демо…' : retry ? 'Лимит демовходов' : 'Попробовать демо'}
          </span>
          <span className="mt-1 block text-xs text-mute">
            {retry ? <span className="num">Повторите через {mmss(retry.seconds)}</span> : 'Без регистрации и писем'}
          </span>
        </span>
        {!retry && <span className="hidden text-xl text-accent min-[380px]:inline" aria-hidden="true">→</span>}
      </button>
      <FormError message={demoError} />
      <div className="flex items-center gap-3 text-xs text-mute" aria-hidden="true">
        <span className="h-px flex-1 bg-line" />или<span className="h-px flex-1 bg-line" />
      </div>
      <Field label="Логин" autoComplete="username" autoCapitalize="none" autoCorrect="off" error={errors.username?.message} {...register('username')} />
      <Field
        label="Пароль"
        type={shown ? 'text' : 'password'}
        autoComplete="current-password"
        error={errors.password?.message}
        trailing={<ShowToggle shown={shown} onToggle={() => setShown((s) => !s)} />}
        {...register('password')}
      />
      <FormError message={error} />
      <Button disabled={isSubmitting || openingDemo}>{isSubmitting ? 'Входим…' : 'Войти'}</Button>
      <Link to="/forgot-password" className="text-sm font-medium text-accent">Забыли пароль?</Link>
    </form>
  )
}

function RegisterForm() {
  const navigate = useNavigate()
  const { register: signUp } = useAuth()
  const [error, setError] = useState<string | null>(null)
  const [shown, setShown] = useState(false)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
  })
  const onSubmit = handleSubmit(async (v) => {
    setError(null)
    try {
      await signUp(v)
      navigate('/resend-verification', { replace: true, state: { email: v.email, codeSent: true } })
    } catch (e) {
      setError(errText(e))
    }
  })
  return (
    <form onSubmit={onSubmit} noValidate className="flex flex-col gap-3.5">
      <Field label="Логин" autoComplete="username" autoCapitalize="none" autoCorrect="off" error={errors.username?.message} {...register('username')} />
      <Field label="Почта" type="email" inputMode="email" autoComplete="email" autoCapitalize="none" error={errors.email?.message} {...register('email')} />
      <Field
        label="Пароль"
        type={shown ? 'text' : 'password'}
        autoComplete="new-password"
        error={errors.password?.message}
        trailing={<ShowToggle shown={shown} onToggle={() => setShown((s) => !s)} />}
        {...register('password')}
      />
      <FormError message={error} />
      <Button disabled={isSubmitting}>{isSubmitting ? 'Создаём…' : 'Создать аккаунт'}</Button>
    </form>
  )
}

function RegisterScreen() {
  return (
    <Frame
      title="Новый аккаунт"
      lead="Логин и почта должны быть уникальными."
      footer={<>Уже есть аккаунт? <Link to="/login" className="font-medium text-accent">Войти</Link></>}
    >
      <RegisterForm />
    </Frame>
  )
}

export default function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  if (mode === 'register') return <RegisterScreen />
  return (
    <Frame
      title="Вход"
      lead="Войдите, чтобы вести дневник тренировок."
      footer={<>Нет аккаунта? <Link to="/register" className="font-medium text-accent">Создать</Link></>}
    >
      <LoginForm />
    </Frame>
  )
}
