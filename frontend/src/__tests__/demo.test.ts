import { QueryClient } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { authApi } from '../api/auth'
import { api, ApiError, onSessionExpired } from '../api/client'
import { readUser, session } from '../api/session'
import { clearDemoData, demoLoginError } from '../features/auth/demo'
import { flushQueue } from '../features/sync/flush'
import { youtubeEmbedUrl } from '../lib/format'
import * as queue from '../lib/offlineQueue'
import { demoRestKey, getRestSeconds, REST_DEFAULT, setRestSeconds } from '../lib/settings'

function token(userId: number, demo?: boolean | string) {
  const payload = JSON.stringify({ userId, sub: 'user' + userId, role: 'USER', demo })
  return 'header.' + btoa(payload).replace(/=+$/, '') + '.signature'
}

const guest = token(7, true)
const regular = token(2)
const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => {
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
    removeItem: (key: string) => storage.delete(key),
  })
  vi.stubGlobal('navigator', {})
  vi.stubGlobal('fetch', fetchMock.mockReset())
})

afterEach(() => {
  queue.bindQueue(null)
  vi.unstubAllGlobals()
})

describe('демовход', () => {
  it('отправляет один POST без формы и без токена предыдущего аккаунта', async () => {
    session.set(regular, 'regular-refresh')
    const result = { accessToken: guest, refreshToken: 'guest-refresh' }
    fetchMock.mockResolvedValueOnce(Response.json(result))
    await expect(authApi.loginDemo()).resolves.toEqual(result)
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock).toHaveBeenCalledWith('/api/auth/demo', expect.objectContaining({
      method: 'POST', headers: {}, body: undefined,
    }))
  })

  it('включает гостевой интерфейс только по логическому признаку demo в JWT', () => {
    expect(readUser(guest)).toEqual({ id: 7, username: 'user7', role: 'USER', demo: true })
    expect(readUser(regular)?.demo).toBe(false)
    expect(readUser(token(7, 'true'))?.demo).toBe(false)
    expect(readUser('broken')).toBeNull()
  })

  it('берёт время до повторного входа из ответа сервера', async () => {
    fetchMock.mockResolvedValueOnce(new Response('', { status: 429, headers: { 'Retry-After': '65' } }))
    await expect(authApi.loginDemo()).rejects.toMatchObject({ status: 429, retryAfterSeconds: 65 })
  })

  it('оставляет возможность повтора при некорректном Retry-After', async () => {
    fetchMock.mockResolvedValueOnce(new Response('', { status: 429, headers: { 'Retry-After': 'oops' } }))
    await expect(authApi.loginDemo()).rejects.toMatchObject({ status: 429, retryAfterSeconds: undefined })
  })

  it.each([
    [0, 'Нет связи'],
    [403, 'отключён'],
    [429, 'Лимит'],
    [503, 'временно недоступен'],
    [500, 'Не удалось открыть демо'],
  ] as const)('объясняет ошибку %i на русском', (status, text) => {
    expect(demoLoginError(new ApiError(status, 'Internal error'))).toContain(text)
  })
})

describe('изоляция демосессии', () => {
  const addSet = () => queue.enqueueAdd({ weId: 5, position: 1, repsDone: 8, weight: 40 })

  it('при выходе удаляет только гостевую очередь и настройку отдыха', () => {
    session.set(regular, 'regular-refresh')
    expect(getRestSeconds()).toBe(0)
    setRestSeconds(90)
    queue.bindQueue(2)
    addSet()
    const saved = queue.getOps()

    session.set(guest, 'guest-refresh')
    queue.bindQueue(7)
    expect(getRestSeconds()).toBe(REST_DEFAULT)
    setRestSeconds(60)
    expect(getRestSeconds()).toBe(60)
    addSet()
    session.clear()
    clearDemoData(7)
    expect(queue.getOps()).toEqual([])
    expect(localStorage.getItem(queue.queueKey(7))).toBeNull()
    expect(localStorage.getItem(demoRestKey(7))).toBeNull()

    session.set(regular, 'regular-refresh')
    queue.bindQueue(2)
    expect(queue.getOps()).toEqual(saved)
    expect(getRestSeconds()).toBe(90)
  })

  it('запоздалый ответ на запись подхода не попадает в новый дневник', async () => {
    session.set(guest, 'guest-refresh')
    queue.bindQueue(7)
    addSet()
    const qc = new QueryClient()
    fetchMock.mockImplementationOnce(async () => {
      clearDemoData(7)
      session.set(regular, 'regular-refresh')
      queue.bindQueue(2)
      return Response.json({ id: 13, workoutExerciseId: 5, position: 1, repsDone: 8, weight: 40 })
    })
    await flushQueue(qc)
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(qc.getQueryData(['sets', 5])).toBeUndefined()
    expect(localStorage.getItem(queue.queueKey(2))).toBeNull()
  })

  it('не восстанавливает гостя, если во время обновления токена вошёл другой пользователь', async () => {
    session.set(guest, 'guest-refresh')
    fetchMock.mockResolvedValueOnce(new Response('', { status: 401 }))
      .mockImplementationOnce(async () => {
        session.set(regular, 'regular-refresh')
        return Response.json({ accessToken: guest, refreshToken: 'late-refresh' })
      })
    await expect(api('/api/workout')).rejects.toMatchObject({ status: 401 })
    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(session.access).toBe(regular)
    expect(session.refresh).toBe('regular-refresh')
  })

  it('продолжает демосессию после обновления токена того же пользователя', async () => {
    session.set(guest, 'guest-refresh')
    const renewed = guest + '-new'
    fetchMock.mockResolvedValueOnce(new Response('', { status: 401 }))
      .mockResolvedValueOnce(Response.json({ accessToken: renewed, refreshToken: 'new-refresh' }))
      .mockResolvedValueOnce(Response.json([]))
    await expect(api('/api/workout')).resolves.toEqual([])
    expect(readUser()?.demo).toBe(true)
    expect(fetchMock.mock.calls[2][1]?.headers).toEqual({ Authorization: 'Bearer ' + renewed })
  })

  it('закрывает истёкшую сессию, если сервер отклонил обновление', async () => {
    session.set(guest, 'guest-refresh')
    const expired = vi.fn()
    const unsubscribe = onSessionExpired(expired)
    try {
      fetchMock.mockResolvedValueOnce(new Response('', { status: 401 }))
        .mockResolvedValueOnce(new Response('', { status: 401 }))
      await expect(api('/api/workout')).rejects.toMatchObject({ status: 401 })
      expect(expired).toHaveBeenCalledOnce()
      expect(session.access).toBeNull()
      expect(session.refresh).toBeNull()
    } finally {
      unsubscribe()
    }
  })
})

it('встраивает ролик упражнения только с разрешённого домена YouTube', () => {
  expect(youtubeEmbedUrl('https://www.youtube.com/watch?v=rLTulc8Gbe8'))
    .toBe('https://www.youtube-nocookie.com/embed/rLTulc8Gbe8?rel=0')
  expect(youtubeEmbedUrl('https://youtube.com.example.org/watch?v=rLTulc8Gbe8')).toBeNull()
})
