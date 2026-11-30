'use client'

import { useRef, useState } from 'react'
import { useTranslations } from 'next-intl'
import { MaximizeIcon, PictureInPicture2Icon, RotateCwIcon, VideoOffIcon } from 'lucide-react'

import { Button } from '@/components/ui/button'
import {
  CameraStreamOverlays,
  CameraStreamStatusBadge,
  useCameraStreamLifecycle,
} from './dashboard-printer-camera-stream'
import {
  CameraSwitcher,
  CameraTouchSurface,
  CameraTouchToggle,
  CameraVideoElement,
  useDefaultTouchArmed,
  usePrinterCameras,
} from './dashboard-printer-camera-view'
import type { Printer } from './dashboard-types'
import { formatLayers, formatRemaining } from './job-format'

const INACTIVE_GCODE_STATES = new Set(['IDLE', 'FINISH', 'FAILED', 'OFFLINE'])

/** Inline camera of the selected printer with manual start, auto-retry, multi-camera switching, and touch input. */
export function PrinterCameraFrame({ printer }: { printer: Printer }) {
  const t = useTranslations('inventory')
  const tPrint = useTranslations('printMonitor')
  const tJob = useTranslations('jobFormat')
  const frameRef = useRef<HTMLDivElement>(null)
  const videoRef = useRef<HTMLVideoElement>(null)
  const { cameras, selectedCamera, selectCamera } = usePrinterCameras(printer)
  const { armed, setArmed } = useDefaultTouchArmed(true)
  const [touchStatus, setTouchStatus] = useState<string | null>(null)
  const stream = useCameraStreamLifecycle({
    resetKey: printer.id,
    cameraKey: selectedCamera?.id ?? 'default',
    autoStart: false,
  })

  const touchSupported = selectedCamera?.touch_supported === true
  const pictureInPictureSupported =
    !touchSupported &&
    stream.isTransportActive &&
    typeof document !== 'undefined' &&
    document.pictureInPictureEnabled &&
    typeof HTMLVideoElement !== 'undefined' &&
    typeof HTMLVideoElement.prototype.requestPictureInPicture === 'function'

  const print = printer.print
  const gcodeState = print?.gcode_state?.trim().toUpperCase() || null
  const activePrint = print && (!gcodeState || !INACTIVE_GCODE_STATES.has(gcodeState))
  const task =
    !touchSupported && activePrint
      ? print.subtask_name?.trim() ||
        print.gcode_file?.split(/[\\/]/).at(-1) ||
        tPrint('unknownTask')
      : null
  const progress =
    !touchSupported && activePrint && print.progress_percent !== null
      ? Math.min(100, Math.max(0, print.progress_percent))
      : null
  const summaryParts =
    !touchSupported && print && activePrint
      ? [
          progress !== null ? `${progress}%` : null,
          formatLayers({ print }, tJob),
          formatRemaining(print.remaining_time_minutes, tJob),
        ].filter((part) => part !== null && !part.endsWith('-'))
      : []

  const defaultTouchMessage = armed
    ? selectedCamera?.aspect_ratio
      ? `${selectedCamera.aspect_ratio.replace(':', '×')} · ${t('cameraTouchHint')}`
      : t('cameraTouchHint')
    : t('cameraTouchLockedHint')

  return (
    <>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2 text-xs font-medium text-muted-foreground">
        {cameras.length > 1 ? (
          <CameraSwitcher
            cameras={cameras}
            onSelect={(id) => {
              selectCamera(id)
              setTouchStatus(null)
            }}
            selectedCamera={selectedCamera}
          />
        ) : (
          <span>{t('cameraTitle')}</span>
        )}
        <div className="flex items-center gap-2">
          {touchSupported ? (
            <CameraTouchToggle
              armed={armed}
              onToggle={() => {
                setArmed((current) => !current)
                setTouchStatus(null)
              }}
            />
          ) : null}
          <CameraStreamStatusBadge state={stream.state} />
        </div>
      </div>

      <div ref={frameRef} className="relative aspect-video w-full overflow-hidden rounded-md bg-black">
        {stream.isTransportActive ? (
          touchSupported && selectedCamera ? (
            <CameraTouchSurface
              armed={armed}
              attempt={stream.state.epoch}
              camera={selectedCamera}
              onConnected={stream.handleConnected}
              onStatusChange={setTouchStatus}
              onStreamError={stream.handleStreamError}
              printer={printer}
            />
          ) : (
            <CameraVideoElement
              attempt={stream.state.epoch}
              camera={selectedCamera}
              onConnected={stream.handleConnected}
              onStreamError={stream.handleStreamError}
              printer={printer}
              videoRef={videoRef}
            />
          )
        ) : null}

        <CameraStreamOverlays
          onRetryNow={stream.retryNow}
          onStart={stream.start}
          onStop={stream.stop}
          state={stream.state}
        />

        {stream.state.phase !== 'idle' ? (
          <div className="absolute right-3 top-3 z-20 flex gap-1.5">
            <Button
              aria-label={t('cameraReload')}
              className="rounded-md bg-black/70 text-white hover:bg-black/90 hover:text-white dark:hover:bg-black/90"
              onClick={stream.reload}
              size="icon"
              title={t('cameraReload')}
              type="button"
              variant="ghost"
            >
              <RotateCwIcon className="size-4" />
            </Button>
            <Button
              aria-label={t('cameraStop')}
              className="rounded-md bg-black/70 text-white hover:bg-black/90 hover:text-white dark:hover:bg-black/90"
              onClick={stream.stop}
              size="icon"
              title={t('cameraStop')}
              type="button"
              variant="ghost"
            >
              <VideoOffIcon className="size-4" />
            </Button>
            {pictureInPictureSupported ? (
              <Button
                aria-label={t('cameraPictureInPicture')}
                className="rounded-md bg-black/70 text-white hover:bg-black/90 hover:text-white dark:hover:bg-black/90"
                onClick={() => void videoRef.current?.requestPictureInPicture()}
                size="icon"
                title={t('cameraPictureInPicture')}
                type="button"
                variant="ghost"
              >
                <PictureInPicture2Icon className="size-4" />
              </Button>
            ) : null}
            <Button
              aria-label={t('cameraFullscreen')}
              className="rounded-md bg-black/70 text-white hover:bg-black/90 hover:text-white dark:hover:bg-black/90"
              onClick={() => void frameRef.current?.requestFullscreen()}
              size="icon"
              title={t('cameraFullscreen')}
              type="button"
              variant="ghost"
            >
              <MaximizeIcon className="size-4" />
            </Button>
          </div>
        ) : null}

        {task ? (
          <div className="absolute inset-x-3 bottom-3 z-20 rounded-md bg-black/55 px-3 py-2 text-xs text-white">
            <div className="flex items-center justify-between gap-2">
              <span className="truncate font-medium">{task}</span>
              {summaryParts.length > 0 ? (
                <span className="shrink-0">{summaryParts.join(' · ')}</span>
              ) : null}
            </div>
            {progress !== null ? (
              <div
                aria-label={tPrint('progress')}
                aria-valuemax={100}
                aria-valuemin={0}
                aria-valuenow={progress}
                className="mt-2 h-1.5 overflow-hidden rounded-full bg-white/25"
                role="progressbar"
              >
                <div className="h-full rounded-full bg-white" style={{ width: `${progress}%` }} />
              </div>
            ) : null}
          </div>
        ) : null}
      </div>

      {touchSupported ? (
        <div className="mt-2 flex items-center justify-between gap-2 text-xs text-muted-foreground">
          <span className="truncate font-mono">{touchStatus ?? defaultTouchMessage}</span>
          <span className="shrink-0 text-[11px]">{t('cameraTouchLowLatency')}</span>
        </div>
      ) : null}
    </>
  )
}
