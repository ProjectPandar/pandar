'use client'

import { useCallback, useEffect, useRef, useState, type PointerEvent, type RefObject } from 'react'
import { useTranslations } from 'next-intl'
import { HandIcon, PointerIcon, VideoIcon } from 'lucide-react'

import { apiIdSegment } from './api-path'
import type { CameraTouchAction, Printer, PrinterCamera } from './dashboard-types'

const MOVE_THROTTLE_MS = 50
const RIPPLE_DURATION_MS = 420

type TouchRipple = {
  id: number
  leftPercent: number
  topPercent: number
}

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

export function cameraStreamUrl(printer: Printer, camera: PrinterCamera | null) {
  const base = `/api/tenants/${apiIdSegment(printer.tenant_id, 'tenant_id')}/printers/${apiIdSegment(printer.id, 'printer_id')}`
  if (camera?.touch_supported) {
    return `${base}/camera.mjpeg?camera_id=${encodeURIComponent(camera.id)}`
  }
  if (camera) {
    return `${base}/camera.mp4?camera_id=${encodeURIComponent(camera.id)}`
  }
  return `${base}/camera.mp4`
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

export function CameraTouchSurface({
  printer,
  camera,
  armed,
  onStatusChange,
}: {
  printer: Printer
  camera: PrinterCamera
  armed: boolean
  onStatusChange?: (status: string | null) => void
}) {
  const t = useTranslations('inventory')
  const imgRef = useRef<HTMLImageElement>(null)
  const draggingRef = useRef(false)
  const lastMoveAtRef = useRef(0)
  const rippleIdRef = useRef(0)
  const [ripples, setRipples] = useState<TouchRipple[]>([])

  useEffect(() => {
    draggingRef.current = false
  }, [camera.id, printer.id, armed])

  const sendTouch = useCallback(
    (action: CameraTouchAction, x: number, y: number) => {
      const url = `/api/tenants/${apiIdSegment(printer.tenant_id, 'tenant_id')}/printers/${apiIdSegment(printer.id, 'printer_id')}/cameras/${encodeURIComponent(camera.id)}/touch`
      onStatusChange?.(
        t('cameraTouchSent', {
          action,
          x: Math.round(x * 100),
          y: Math.round(y * 100),
        }),
      )
      void fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action, x, y }),
      })
        .then((response) => {
          if (response.status === 403) {
            onStatusChange?.(t('cameraTouchForbidden'))
          } else if (!response.ok) {
            onStatusChange?.(t('cameraTouchFailed'))
          }
        })
        .catch(() => {
          onStatusChange?.(t('cameraTouchFailed'))
        })
    },
    [camera.id, onStatusChange, printer.id, printer.tenant_id, t],
  )

  const resolveCoords = (clientX: number, clientY: number) => {
    const img = imgRef.current
    if (!img) return null
    const rect = img.getBoundingClientRect()
    if (rect.width <= 0 || rect.height <= 0) return null

    const rendered = renderedMediaRect(
      rect,
      img.naturalWidth,
      img.naturalHeight,
      camera.aspect_ratio,
    )
    if (
      clientX < rendered.left ||
      clientX > rendered.left + rendered.width ||
      clientY < rendered.top ||
      clientY > rendered.top + rendered.height
    ) {
      return null
    }
    const x = clamp01((clientX - rendered.left) / rendered.width)
    const y = clamp01((clientY - rendered.top) / rendered.height)
    const leftPercent = ((clientX - rect.left) / rect.width) * 100
    const topPercent = ((clientY - rect.top) / rect.height) * 100
    return { x, y, leftPercent, topPercent }
  }

  const addRipple = (leftPercent: number, topPercent: number) => {
    const id = ++rippleIdRef.current
    setRipples((current) => [...current, { id, leftPercent, topPercent }])
    window.setTimeout(() => {
      setRipples((current) => current.filter((ripple) => ripple.id !== id))
    }, RIPPLE_DURATION_MS)
  }

  const handlePointerDown = (event: PointerEvent<HTMLDivElement>) => {
    if (!armed || event.button > 0) return
    const coords = resolveCoords(event.clientX, event.clientY)
    if (!coords) return
    event.preventDefault()
    event.currentTarget.setPointerCapture?.(event.pointerId)
    draggingRef.current = true
    lastMoveAtRef.current = Date.now()
    addRipple(coords.leftPercent, coords.topPercent)
    sendTouch('down', coords.x, coords.y)
  }

  const handlePointerMove = (event: PointerEvent<HTMLDivElement>) => {
    if (!armed || !draggingRef.current) return
    const now = Date.now()
    if (now - lastMoveAtRef.current < MOVE_THROTTLE_MS) return
    const coords = resolveCoords(event.clientX, event.clientY)
    if (!coords) return
    lastMoveAtRef.current = now
    sendTouch('move', coords.x, coords.y)
  }

  const finishTouch = (event: PointerEvent<HTMLDivElement>) => {
    if (!draggingRef.current) return
    draggingRef.current = false
    const img = imgRef.current
    if (!img) return
    const rect = img.getBoundingClientRect()
    if (rect.width <= 0 || rect.height <= 0) return
    const rendered = renderedMediaRect(
      rect,
      img.naturalWidth,
      img.naturalHeight,
      camera.aspect_ratio,
    )
    const x = clamp01((event.clientX - rendered.left) / rendered.width)
    const y = clamp01((event.clientY - rendered.top) / rendered.height)
    sendTouch('up', x, y)
  }

  return (
    <div
      aria-label={camera.name}
      className={`relative aspect-video w-full select-none bg-black ${
        armed ? 'cursor-crosshair touch-none' : 'cursor-default'
      }`}
      onPointerCancel={finishTouch}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={finishTouch}
      role="application"
    >
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img
        ref={imgRef}
        alt={camera.name}
        className="pointer-events-none size-full object-contain"
        draggable={false}
        src={cameraStreamUrl(printer, camera)}
      />
      {ripples.map((ripple) => (
        <span
          key={ripple.id}
          aria-hidden="true"
          className="pointer-events-none absolute size-7 -translate-x-1/2 -translate-y-1/2 animate-ping rounded-full border-2 border-rose-400/90 bg-rose-400/20"
          style={{ left: `${ripple.leftPercent}%`, top: `${ripple.topPercent}%` }}
        />
      ))}
    </div>
  )
}

export function CameraVideoElement({
  printer,
  camera,
  videoRef,
}: {
  printer: Printer
  camera: PrinterCamera | null
  videoRef: RefObject<HTMLVideoElement | null>
}) {
  const t = useTranslations('inventory')

  return (
    <video
      key={camera?.id ?? 'default'}
      ref={videoRef}
      aria-label={camera ? `${t('cameraTitle')} ${camera.name}` : t('cameraTitle')}
      autoPlay
      className="aspect-video w-full bg-black object-contain"
      muted
      playsInline
      src={cameraStreamUrl(printer, camera)}
    />
  )
}

function renderedMediaRect(
  container: DOMRect,
  naturalWidth: number,
  naturalHeight: number,
  aspectRatio?: string | null,
) {
  let ratio = naturalWidth > 0 && naturalHeight > 0 ? naturalWidth / naturalHeight : null
  if (ratio === null && aspectRatio) {
    const [w, h] = aspectRatio.split(':').map((part) => Number(part.trim()))
    if (Number.isFinite(w) && Number.isFinite(h) && w > 0 && h > 0) {
      ratio = w / h
    }
  }
  if (ratio === null) {
    return {
      left: container.left,
      top: container.top,
      width: container.width,
      height: container.height,
    }
  }
  const containerRatio = container.width / container.height
  if (containerRatio > ratio) {
    const width = container.height * ratio
    return {
      left: container.left + (container.width - width) / 2,
      top: container.top,
      width,
      height: container.height,
    }
  }
  const height = container.width / ratio
  return {
    left: container.left,
    top: container.top + (container.height - height) / 2,
    width: container.width,
    height,
  }
}

function clamp01(value: number) {
  return Math.max(0, Math.min(1, value))
}
