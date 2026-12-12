import { useMutation } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { authApi } from '../api/auth'
import { ApiError } from '../api/client'
import { Button } from '../components/ui'

function VerifyEmailForm({ token }: { token: string }) {
  const { mutate, isPending, isSuccess, error } = useMutation({
    mutationFn: () => authApi.verifyEmail(token),
    retry: false,
  })

  if (isSuccess) return <p role="status">Почта подтверждена.</p>

  const invalid = error instanceof ApiError && error.status === 400
  return (
    <div className="flex flex-col gap-4">
      {error && <p role="alert" className="text-danger">{error.message}</p>}
      {invalid && <Link to="/resend-verification" className="font-medium text-accent">Запросить новое письмо</Link>}
      {!invalid && (
        <Button type="button" disabled={isPending} onClick={() => mutate()}>
          {isPending ? 'Подтверждаем…' : 'Подтвердить почту'}
        </Button>
      )}
    </div>
  )
}

export default function VerifyEmailPage() {
  const [params] = useSearchParams()
  const token = params.get('token')

  return (
    <main className="mx-auto max-w-md px-5 pt-[calc(env(safe-area-inset-top)+2.5rem)]">
      <h1 className="text-4xl font-bold tracking-tight">Подтверждение почты</h1>
      <div className="mt-7 rounded-3xl border border-line bg-surface p-5">
        {token && /^[A-Za-z0-9_-]{43}$/.test(token)
          ? <VerifyEmailForm key={token} token={token} />
          : <>
              <p role="alert">Ссылка неполная или повреждена.</p>
              <Link to="/resend-verification" className="mt-4 inline-block font-medium text-accent">Запросить новое письмо</Link>
            </>}
      </div>
      <Link to="/login" replace className="mt-5 inline-block font-medium text-accent">Перейти ко входу</Link>
    </main>
  )
}
