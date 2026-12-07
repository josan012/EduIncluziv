import { useQueryClient } from "@tanstack/react-query"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import type { Regulation } from "@/features/regulations/regulationApi"
import { regulationApi } from "@/features/regulations/regulationApi"
import { regulationKeys } from "@/features/regulations/regulationQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogTitle,
} from "@/shared/ui/dialog"

interface RegulationPdfPreviewProps {
  regulation: Regulation
  open: boolean
  onOpenChange: (open: boolean) => void
}

export function RegulationPdfPreview({
  regulation,
  open,
  onOpenChange,
}: RegulationPdfPreviewProps) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [objectUrl, setObjectUrl] = useState<string>()
  const [isLoading, setIsLoading] = useState(true)
  const [hasError, setHasError] = useState(false)

  function handleOpenChange(nextOpen: boolean) {
    if (!nextOpen) {
      setObjectUrl(undefined)
      setIsLoading(true)
      setHasError(false)
    }
    onOpenChange(nextOpen)
  }

  useEffect(() => {
    if (!open) return

    const controller = new AbortController()
    let activeObjectUrl: string | undefined

    void regulationApi
      .download(regulation, controller.signal)
      .then(({ blob }) => {
        if (controller.signal.aborted) return
        activeObjectUrl = URL.createObjectURL(blob)
        setObjectUrl(activeObjectUrl)
        setIsLoading(false)
      })
      .catch((reason: unknown) => {
        if (controller.signal.aborted) return
        setIsLoading(false)
        setHasError(true)
        if (reason instanceof ApiError && reason.kind === "forbidden") {
          client.removeQueries({ queryKey: regulationKeys.all })
          navigate("/forbidden", { replace: true })
        } else if (reason instanceof ApiError && reason.kind === "notFound") {
          client.removeQueries({ queryKey: regulationKeys.all })
          navigate("/not-found", { replace: true })
        }
      })

    return () => {
      controller.abort()
      if (activeObjectUrl) URL.revokeObjectURL(activeObjectUrl)
    }
  }, [client, navigate, open, regulation])

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogContent
        className="h-[min(90dvh,60rem)] grid-rows-[auto_minmax(0,1fr)] gap-3"
        style={{ width: "70vw", maxWidth: "70vw" }}
      >
        <div className="space-y-2">
          <DialogTitle>
            {t("regulations.viewerTitle", {
              title: regulation.title ?? t("regulations.untitled"),
            })}
          </DialogTitle>
          <DialogDescription>
            {t("regulations.previewDescription")}
          </DialogDescription>
        </div>
        <div className="flex min-h-0 items-center justify-center rounded-md bg-muted p-2">
          {isLoading && (
            <p className="text-muted-foreground text-sm" role="status">
              {t("regulations.loadingPreview")}
            </p>
          )}
          {hasError && (
            <p className="text-destructive text-sm" role="alert">
              {t("regulations.previewError")}
            </p>
          )}
          {objectUrl && (
            <iframe
              className="h-full min-h-0 w-full rounded-sm bg-background"
              src={objectUrl}
              title={t("regulations.viewerTitle", {
                title: regulation.title ?? t("regulations.untitled"),
              })}
            />
          )}
        </div>
      </DialogContent>
    </Dialog>
  )
}
