'use client'

import { useState, type RefObject } from 'react'
import { useTranslations } from 'next-intl'
import { HandIcon, PointerIcon, VideoIcon } from 'lucide-react'

import { apiIdSegment } from './api-path'
import type { Printer, PrinterCamera } from './dashboard-types'

export { CameraTouchSurface } from './dashboard-printer-camera-touch'

export function usePrinterCameras(printer: Printer | null) {
  const cameras = printer?.cameras ?? []
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const selectedCamera =
    (selectedId ? cameras.find((camera) => camera.id === selectedId) : null) ?? cameras[0] ?? null

  return {
    cameras,
    selectedCamera,
    selectCamera: setSelectedId,
  }
}

export function cameraStreamUrl(printer: Printer, camera: PrinterCamera | null, attempt = 0) {
  const base = `/api/tenants/${apiIdSegment(printer.tenant_id, 'tenant_id')}/printers/${apiIdSegment(printer.id, 'printer_id')}`
  const params = new URLSearchParams()
  if (camera) {
    params.set('camera_id', camera.id)
  }
  if (attempt > 0) {
    params.set('_attempt', String(attempt))
  }
  const query = params.toString()
  const path = camera?.touch_supported ? `${base}/camera.mjpeg` : `${base}/camera.mp4`
  return query ? `${path}?${query}` : path
}

export function useDefaultTouchArmed(preferLockedOnCoarsePointer: boolean) {
  const [armed, setArmed] = useState(() => {
    if (!preferLockedOnCoarsePointer || typeof window === 'undefined') {
      return true
    }
    return !window.matchMedia?.('(pointer: coarse)').matches
  })
  return { armed, setArmed }
}

export function CameraSwitcher({
  cameras,
  selectedCamera,
  onSelect,
}: {
  cameras: readonly PrinterCamera[]
  selectedCamera: PrinterCamera | null
  onSelect: (cameraId: string) => void
}) {
  const t = useTranslations('inventory')
  if (cameras.length <= 1) {
    return null
  }

  return (
    <div
      aria-label={t('cameraSwitcher')}
      className="inline-flex max-w-full items-center gap-0.5 overflow-x-auto rounded-md border border-border/80 bg-muted p-0.5"
      role="tablist"
    >
      {cameras.map((camera) => {
        const selected = selectedCamera?.id === camera.id
        return (
          <button
            key={camera.id}
            aria-selected={selected}
            className={`inline-flex h-6 shrink-0 items-center gap-1.5 rounded-sm border px-2 text-xs font-medium transition-colors ${
              selected
                ? 'border-border/90 bg-card text-foreground shadow-xs'
                : 'border-transparent bg-transparent text-muted-foreground hover:text-foreground'
            }`}
            onClick={() => onSelect(camera.id)}
            role="tab"
            type="button"
          >
            {camera.touch_supported ? (
              <HandIcon className="size-3.5 shrink-0" />
            ) : (
              <VideoIcon className="size-3.5 shrink-0" />
            )}
            <span>{camera.name}</span>
          </button>
        )
      })}
    </div>
  )
}

export function CameraTouchToggle({
  armed,
  onToggle,
}: {
  armed: boolean
  onToggle: () => void
}) {
  const t = useTranslations('inventory')

  return (
    <button
      aria-pressed={armed}
      className={`inline-flex h-6 shrink-0 items-center gap-1 rounded-sm border px-2 text-xs font-medium transition-colors ${
        armed
          ? 'border-primary/35 bg-primary/10 text-primary'
          : 'border-border bg-background text-muted-foreground hover:text-foreground'
      }`}
      onClick={onToggle}
      type="button"
    >
      <PointerIcon className="size-3.5 shrink-0" />
      <span>{armed ? t('cameraTouchEnabled') : t('cameraTouchDisabled')}</span>
    </button>
  )
}

export function CameraVideoElement({
  printer,
  camera,
  videoRef,
  attempt = 0,
  onConnected,
  onStreamError,
}: {
  printer: Printer
  camera: PrinterCamera | null
  videoRef: RefObject<HTMLVideoElement | null>
  attempt?: number
  onConnected?: () => void
  onStreamError?: (message: string) => void
}) {
  const t = useTranslations('inventory')

  const describeMediaError = (mediaError: MediaError | null) => {
    if (!mediaError) return t('cameraErrorProtocol')
    switch (mediaError.code) {
      case 2:
        return t('cameraErrorNetwork')
      case 3:
        return t('cameraErrorDecode')
      case 4:
        return t('cameraErrorProtocol')
      default:
        return t('cameraErrorNetwork')
    }
  }

  return (
    <video
      key={`${camera?.id ?? 'default'}-${attempt}`}
      ref={videoRef}
      aria-label={camera ? `${t('cameraTitle')} ${camera.name}` : t('cameraTitle')}
      autoPlay
      className="aspect-video w-full bg-black object-contain"
      muted
      onCanPlay={() => onConnected?.()}
      onEnded={() => onStreamError?.(t('cameraErrorEnded'))}
      onError={(event) => onStreamError?.(describeMediaError(event.currentTarget.error))}
      onLoadedData={() => onConnected?.()}
      onPlaying={() => onConnected?.()}
      playsInline
      src={cameraStreamUrl(printer, camera, attempt)}
    />
  )
}
