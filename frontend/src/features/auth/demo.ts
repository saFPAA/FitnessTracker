import { ApiError } from '../../api/client'
import { discardDemoQueue } from '../../lib/offlineQueue'
import { demoRestKey } from '../../lib/settings'

export function clearDemoData(id: number) {
  discardDemoQueue(id)
  localStorage.removeItem(demoRestKey(id))
}

export function demoLoginError(error: unknown): string {
  if (error instanceof ApiError) {
    switch (error.status) {
      case 0:
        return 'Нет связи с сервером. Проверьте подключение и повторите попытку.'
      case 403:
        return 'Деморежим сейчас отключён. Вход в свой аккаунт доступен.'
      case 429:
        return 'Лимит демовходов исчерпан. Попробуйте позже.'
      case 503:
        return 'Демовход временно недоступен. Попробуйте позже.'
    }
  }
  return 'Не удалось открыть демо. Попробуйте ещё раз.'
}
