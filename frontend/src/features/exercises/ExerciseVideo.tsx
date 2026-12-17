import { useState } from 'react'
import type { Exercise } from '../../api/types'
import { safeHttpUrl, youtubeEmbedUrl } from '../../lib/format'

/** Загружаем плеер только по нажатию. При сворачивании iframe удаляется и звук останавливается. */
export default function ExerciseVideo({ exercise, compact = false }: { exercise: Exercise; compact?: boolean }) {
  const [open, setOpen] = useState(false)
  const video = safeHttpUrl(exercise.videoUrl)
  if (!video) return null

  const embed = youtubeEmbedUrl(video)
  const linkStyle = 'inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-accent'
  if (!embed) {
    if (compact) {
      return <a href={video} target="_blank" rel="noopener noreferrer" className={linkStyle}>Техника выполнения ↗</a>
    }
    return (
      <a href={video} target="_blank" rel="noopener noreferrer" className="surface-card mt-5 flex min-h-20 items-center gap-3 p-3 font-medium text-accent">
        <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-accent text-lg text-accent-ink" aria-hidden="true">▶</span>
        <span className="flex-1 text-left">
          <span className="block text-ink">Видео техники</span>
          <span className="mt-1 block text-xs text-mute">Открыть внешний источник</span>
        </span>
        <span aria-hidden="true">↗</span>
      </a>
    )
  }

  return (
    <section className={compact ? 'mb-2' : 'mt-5'} aria-label={`Видео: ${exercise.name}`}>
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((prev) => !prev)}
        className={compact || open ? linkStyle : 'surface-card flex min-h-18 w-full items-center gap-3 p-3 text-left'}
      >
        <span className={compact || open ? '' : 'grid size-11 shrink-0 place-items-center rounded-xl bg-accent text-accent-ink'} aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" strokeLinecap="round">
            {open ? <path d="m6 15 6-6 6 6" /> : <><circle cx="12" cy="12" r="10" /><path d="m10 8 6 4-6 4Z" fill="currentColor" /></>}
          </svg>
        </span>
        <span>
          <span className="block font-semibold">{open ? 'Свернуть видео' : compact ? 'Техника выполнения' : 'Видео техники'}</span>
          {!compact && !open && <span className="mt-1 block text-xs text-mute">Посмотреть здесь</span>}
        </span>
      </button>
      {open && (
        <div className="aspect-video overflow-hidden rounded-2xl border border-line bg-black">
          <iframe
            src={embed}
            title={`Техника выполнения: ${exercise.name}`}
            loading="lazy"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
            referrerPolicy="strict-origin-when-cross-origin"
            allowFullScreen
            className="size-full"
          />
        </div>
      )}
      {(!compact || open) && (
        <a href={video} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 items-center text-sm font-medium text-accent">
          Открыть на YouTube ↗
        </a>
      )}
    </section>
  )
}
