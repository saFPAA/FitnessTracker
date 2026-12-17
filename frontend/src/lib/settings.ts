import { readUser } from '../api/session'

const REST_KEY = 'fitness.restSeconds'
export const demoRestKey = (id: number) => `${REST_KEY}.demo.${id}`

function restKey() {
  const user = readUser()
  return user?.demo ? demoRestKey(user.id) : REST_KEY
}

export const REST_DEFAULT = 180
export const REST_OPTIONS = [0, 60, 90, 180, 300]

export function getRestSeconds(): number {
  try {
    const key = restKey()
    const stored = localStorage.getItem(key)
    // В демо сразу показываем таймер. В обычном дневнике до первой настройки он выключен.
    if (stored === null) return key === REST_KEY ? 0 : REST_DEFAULT
    const n = Number(stored)
    return Number.isInteger(n) && n >= 0 && n <= 900 ? n : REST_DEFAULT
  } catch {
    return REST_DEFAULT
  }
}

export function setRestSeconds(n: number) {
  try {
    localStorage.setItem(restKey(), String(n))
  } catch {
    /* хранилище недоступно: настройка просто не запомнится */
  }
}
