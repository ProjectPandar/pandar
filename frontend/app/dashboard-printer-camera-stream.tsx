'use client'

import { useTranslations } from 'next-intl'
import {
  LoaderCircleIcon,
  PlayIcon,
  RefreshCwIcon,
  RotateCwIcon,
  TriangleAlertIcon,
  VideoOffIcon,
  WifiOffIcon,
} from 'lucide-react'

import {
  MAX_CAMERA_RETRIES,
  type CameraStreamPhase,
  type CameraStreamState,
} from './use-camera-stream-lifecycle'

export {
  CAMERA_RETRY_BACKOFF_SECONDS,
  MAX_CAMERA_RETRIES,
  isCameraStreamTransportActive,
  useCameraStreamLifecycle,
  type CameraStreamPhase,
  type CameraStreamState,
} from './use-camera-stream-lifecycle'

export function CameraStreamStatusBadge({ state }: { state: CameraStreamState }) {
  const t = useTranslations('inventory')

  const styleByPhase: Record<CameraStreamPhase, string> = {
    idle: 'border-border bg-muted text-muted-foreground',
    connecting: 'border-primary/25 bg-primary/10 text-foreground',
    live: 'border-emerald-500/30 bg-emerald-500/12 text-emerald-700 dark:text-emerald-300',
    retrying: 'border-amber-500/35 bg-amber-500/15 text-amber-700 dark:text-amber-300',
    failed: 'border-red-500/35 bg-red-500/12 text-red-700 dark:text-red-300',
  }

  return (
    <span
      className={`inline-flex h-6 shrink-0 items-center gap-1.5 rounded-full border px-2 text-xs font-medium ${styleByPhase[state.phase]}`}
      data-camera-state={state.phase}
    >
      {state.phase === 'connecting' ? (
        <LoaderCircleIcon className="size-3 animate-spin" />
      ) : state.phase === 'retrying' ? (
        <RefreshCwIcon className="size-3 animate-spin" />
      ) : (
        <span
          aria-hidden="true"
          className={`size-1.5 rounded-full ${
            state.phase === 'live'
              ? 'bg-emerald-500'
              : state.phase === 'failed'
                ? 'bg-red-500'
                : 'bg-slate-400'
          }`}
        />
      )}
      <span>
        {state.phase === 'idle'
          ? t('cameraIdle')
          : state.phase === 'connecting'
            ? t('cameraConnecting')
            : state.phase === 'live'
              ? t('cameraLive')
              : state.phase === 'retrying'
                ? t('cameraRetrying', { attempt: state.attempt, max: MAX_CAMERA_RETRIES })
                : t('cameraFailed')}
      </span>
    </span>
  )
}

export function CameraStreamOverlays({
  state,
  onStart,
  onStop,
  onRetryNow,
}: {
  state: CameraStreamState
  onStart: () => void
  onStop: () => void
  onRetryNow: () => void
}) {
  const t = useTranslations('inventory')

  if (state.phase === 'live') {
    return null
  }

  if (state.phase === 'idle') {
    return (
      <div className="absolute inset-0 z-10 flex flex-col items-center justify-center bg-gradient-to-b from-slate-900/95 to-black/95 px-4 text-center text-white">
        <button
          aria-label={t('cameraStart')}
          className="group flex flex-col items-center gap-2.5 rounded-xl px-4 py-2 transition-transform hover:scale-[1.03] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/60"
          onClick={onStart}
          type="button"
        >
          <span className="flex size-12 items-center justify-center rounded-full border border-white/25 bg-white/15 text-white shadow-lg transition-colors group-hover:bg-white/25">
            <PlayIcon className="ml-0.5 size-5 fill-current" />
          </span>
          <span className="text-sm font-semibold text-white">{t('cameraStart')}</span>
        </button>
      </div>
    )
  }

  if (state.phase === 'connecting') {
    return (
      <div className="absolute inset-0 z-10 flex flex-col items-center justify-center bg-black/80 px-4 text-center text-white backdrop-blur-[2px]">
        <LoaderCircleIcon className="mb-2.5 size-7 animate-spin text-white" />
        <p className="text-sm font-semibold">{t('cameraConnectingTitle')}</p>
        <div className="mt-3 flex items-center gap-2">
          <button
            className="inline-flex h-8 items-center gap-1.5 rounded-md border border-white/20 bg-white/10 px-3 text-xs font-medium text-slate-100 transition-colors hover:bg-white/20"
            onClick={onStop}
            type="button"
          >
            <VideoOffIcon className="size-3.5" />
            {t('cameraCancel')}
          </button>
        </div>
      </div>
    )
  }

  if (state.phase === 'retrying') {
    return (
      <div
        className="absolute inset-0 z-10 flex flex-col items-center justify-center bg-black/85 px-4 text-center text-white backdrop-blur-[2px]"
        role="status"
      >
        <span className="mb-2 inline-flex items-center gap-1.5 rounded-full border border-amber-400/40 bg-amber-500/20 px-2.5 py-0.5 text-xs font-semibold text-amber-200">
          <RefreshCwIcon className="size-3.5 animate-spin" />
          {t('cameraRetryBadge', { attempt: state.attempt, max: MAX_CAMERA_RETRIES })}
        </span>
        <p className="text-sm font-semibold text-white">{t('cameraRetryingTitle')}</p>
        <p className="mt-1 text-xs text-slate-200">
          {state.reconnecting
            ? t('cameraRetryingActive')
            : t('cameraRetryingCountdown', { seconds: state.secondsRemaining })}
        </p>
        {state.errorMessage ? (
          <span className="mt-2 inline-flex max-w-full items-center gap-1.5 truncate rounded-full border border-white/15 bg-white/10 px-2.5 py-0.5 font-mono text-[11px] text-slate-200">
            <WifiOffIcon className="size-3 shrink-0" />
            <span className="truncate">{state.errorMessage}</span>
          </span>
        ) : null}
        <div className="mt-3 flex flex-wrap items-center justify-center gap-2">
          <button
            className="inline-flex h-8 items-center gap-1.5 rounded-md bg-white px-3 text-xs font-medium text-slate-950 transition-colors hover:bg-slate-200"
            onClick={onRetryNow}
            type="button"
          >
            <RotateCwIcon className="size-3.5" />
            {t('cameraRetryNow')}
          </button>
          <button
            className="inline-flex h-8 items-center gap-1.5 rounded-md border border-white/20 bg-white/10 px-3 text-xs font-medium text-slate-100 transition-colors hover:bg-white/20"
            onClick={onStop}
            type="button"
          >
            <VideoOffIcon className="size-3.5" />
            {t('cameraStop')}
          </button>
        </div>
      </div>
    )
  }

  return (
    <div
      className="absolute inset-0 z-10 flex flex-col items-center justify-center bg-black/88 px-4 text-center text-white backdrop-blur-[2px]"
      role="alert"
    >
      <span className="mb-2 inline-flex items-center gap-1.5 rounded-full border border-red-400/40 bg-red-500/20 px-2.5 py-0.5 text-xs font-semibold text-red-200">
        <TriangleAlertIcon className="size-3.5" />
        {t('cameraFailedBadge', { max: MAX_CAMERA_RETRIES })}
      </span>
      <p className="text-sm font-semibold text-white">{t('cameraFailedTitle')}</p>
      <p className="mt-1 max-w-sm text-xs text-slate-300">{t('cameraFailedMessage')}</p>
      {state.errorMessage ? (
        <span className="mt-2 inline-flex max-w-full items-center gap-1.5 truncate rounded-full border border-white/15 bg-white/10 px-2.5 py-0.5 font-mono text-[11px] text-slate-200">
          <WifiOffIcon className="size-3 shrink-0" />
          <span className="truncate">{state.errorMessage}</span>
        </span>
      ) : null}
      <div className="mt-3 flex flex-wrap items-center justify-center gap-2">
        <button
          className="inline-flex h-8 items-center gap-1.5 rounded-md bg-white px-3 text-xs font-medium text-slate-950 transition-colors hover:bg-slate-200"
          onClick={onRetryNow}
          type="button"
        >
          <RotateCwIcon className="size-3.5" />
          {t('cameraReconnect')}
        </button>
        <button
          className="inline-flex h-8 items-center gap-1.5 rounded-md border border-white/20 bg-white/10 px-3 text-xs font-medium text-slate-100 transition-colors hover:bg-white/20"
          onClick={onStop}
          type="button"
        >
          <VideoOffIcon className="size-3.5" />
          {t('cameraStop')}
        </button>
      </div>
    </div>
  )
}
