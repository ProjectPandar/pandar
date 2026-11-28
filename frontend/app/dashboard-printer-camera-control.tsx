'use client'

import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react'
import { useTranslations } from 'next-intl'
import { MaximizeIcon, PictureInPicture2Icon, VideoIcon } from 'lucide-react'

import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

import {
  CameraSwitcher,
  CameraTouchSurface,
  CameraTouchToggle,
  CameraVideoElement,
  useDefaultTouchArmed,
  usePrinterCameras,
} from './dashboard-printer-camera-view'
import type { Printer } from './dashboard-types'

export function CameraDialogControl({ printer }: { printer: Printer }) {
  const t = useTranslations('inventory')
  const { openCamera } = useDashboardCamera()
  const cameraCount = printer.cameras?.length ?? 0

  return (
    <Button
      className="min-h-8 w-full gap-2 rounded-md bg-muted/50 px-3 py-2 hover:bg-muted dark:hover:bg-muted"
      onClick={() => openCamera(printer)}
      type="button"
      variant="ghost"
    >
      <VideoIcon />
      {t('viewCamera')}
      {cameraCount > 1 ? (
        <>
          {' '}
          <span className="text-xs font-normal text-muted-foreground">({cameraCount})</span>
        </>
      ) : null}
    </Button>
  )
}

type DashboardCameraContextValue = {
  openCamera: (printer: Printer) => void
}

const DashboardCameraContext = createContext<DashboardCameraContextValue | null>(null)

function useDashboardCamera() {
  const context = useContext(DashboardCameraContext)
  if (!context) {
    throw new Error('CameraDialogControl must be used within DashboardCameraProvider')
  }
  return context
}

export function DashboardCameraProvider({ children }: { children: ReactNode }) {
  const t = useTranslations('inventory')
  const frameRef = useRef<HTMLDivElement>(null)
  const videoRef = useRef<HTMLVideoElement>(null)
  const [printer, setPrinter] = useState<Printer | null>(null)
  const [open, setOpen] = useState(false)
  const { cameras, selectedCamera, selectCamera } = usePrinterCameras(printer)
  const { armed, setArmed } = useDefaultTouchArmed(false)
  const [touchStatus, setTouchStatus] = useState<string | null>(null)

  const touchSupported = selectedCamera?.touch_supported === true
  const pictureInPictureSupported =
    printer !== null &&
    !touchSupported &&
    document.pictureInPictureEnabled &&
    typeof HTMLVideoElement.prototype.requestPictureInPicture === 'function'

  useEffect(() => {
    if (!printer || touchSupported) return

    const video = videoRef.current
    const handleLeavePictureInPicture = () => {
      if (!open) setPrinter(null)
    }
    video?.addEventListener('leavepictureinpicture', handleLeavePictureInPicture)
    return () => video?.removeEventListener('leavepictureinpicture', handleLeavePictureInPicture)
  }, [open, printer, touchSupported])

  const handleOpenChange = (nextOpen: boolean) => {
    setOpen(nextOpen)
    if (!nextOpen && document.pictureInPictureElement !== videoRef.current) {
      setPrinter(null)
    }
  }

  const enterPictureInPicture = async () => {
    await videoRef.current?.requestPictureInPicture()
    setOpen(false)
  }

  const openCamera = (nextPrinter: Printer) => {
    setPrinter(nextPrinter)
    selectCamera(nextPrinter.cameras?.[0]?.id ?? null)
    setTouchStatus(null)
    setOpen(true)
  }

  const defaultTouchMessage = armed
    ? selectedCamera?.aspect_ratio
      ? `${selectedCamera.aspect_ratio.replace(':', '×')} · ${t('cameraTouchHint')}`
      : t('cameraTouchHint')
    : t('cameraTouchLockedHint')

  return (
    <DashboardCameraContext.Provider value={{ openCamera }}>
      {children}
      <Dialog open={open} onOpenChange={handleOpenChange}>
        {printer ? (
          <DialogContent className="sm:max-w-3xl" closeLabel={t('closeCamera')} keepMounted>
            <DialogHeader className="flex-row flex-wrap items-center justify-between gap-2 pr-8">
              <div className="flex flex-wrap items-center gap-3">
                <DialogTitle>{t('cameraTitle')}</DialogTitle>
                <CameraSwitcher
                  cameras={cameras}
                  onSelect={(id) => {
                    selectCamera(id)
                    setTouchStatus(null)
                  }}
                  selectedCamera={selectedCamera}
                />
              </div>
              {touchSupported ? (
                <CameraTouchToggle
                  armed={armed}
                  onToggle={() => {
                    setArmed((current) => !current)
                    setTouchStatus(null)
                  }}
                />
              ) : null}
            </DialogHeader>
            <div ref={frameRef} className="relative overflow-hidden rounded-md bg-black">
              {touchSupported && selectedCamera ? (
                <CameraTouchSurface
                  armed={armed}
                  camera={selectedCamera}
                  onStatusChange={setTouchStatus}
                  printer={printer}
                />
              ) : (
                <CameraVideoElement
                  camera={selectedCamera}
                  printer={printer}
                  videoRef={videoRef}
                />
              )}
              <div className="absolute right-3 top-3 flex gap-2">
                {pictureInPictureSupported ? (
                  <Button
                    aria-label={t('cameraPictureInPicture')}
                    className="rounded-md bg-black/70 text-white hover:bg-black/90 hover:text-white dark:hover:bg-black/90"
                    onClick={() => void enterPictureInPicture()}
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
            </div>
            {touchSupported ? (
              <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
                <span className="truncate font-mono">{touchStatus ?? defaultTouchMessage}</span>
                <span className="shrink-0">{t('cameraTouchOperatorHint')}</span>
              </div>
            ) : null}
          </DialogContent>
        ) : null}
      </Dialog>
    </DashboardCameraContext.Provider>
  )
}
