import { useEffect } from "react"
import { useTranslation } from "react-i18next"

import { type DocumentMetadata } from "@/features/documents/documentApi"
import { useDocumentMetadata } from "@/features/documents/documentQueries"
import {
  DocumentScanStatusBadge,
  DocumentStatusBadge,
} from "@/features/documents/DocumentStatusIndicators"
import { ApiError } from "@/shared/api/normalizeApiError"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"

export function DocumentMetadataDialog({
  document,
  onClose,
  onForbidden,
  onNotFound,
  onDownload,
  downloadingId,
}: {
  document?: DocumentMetadata
  onClose: () => void
  onForbidden: () => void
  onNotFound: () => void
  onDownload: (document: DocumentMetadata) => void
  downloadingId?: string
}) {
  const { t, i18n } = useTranslation("common")
  const detail = useDocumentMetadata(document?.id)
  const metadata = detail.data

  useEffect(() => {
    if (!(detail.error instanceof ApiError)) return
    if (detail.error.kind === "forbidden") onForbidden()
    else if (detail.error.kind === "notFound") onNotFound()
  }, [detail.error, onForbidden, onNotFound])

  const downloadable =
    metadata?.status === "AVAILABLE" && metadata.scanStatus === "CLEAN"

  return (
    <Dialog
      open={Boolean(document)}
      onOpenChange={(open) => !open && onClose()}
    >
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>{t("documents.metadataTitle")}</DialogTitle>
          <DialogDescription>
            {t("documents.metadataPrivacy")}
          </DialogDescription>
        </DialogHeader>
        {(detail.isPending || detail.isFetching) && (
          <p role="status">{t("states.loading")}</p>
        )}
        {detail.isError && (
          <p role="alert" className="text-destructive text-sm">
            {t("documents.metadataError")}
          </p>
        )}
        {metadata && !detail.isFetching && !detail.isError && (
          <dl className="grid min-w-0 grid-cols-1 gap-3 text-sm sm:grid-cols-2">
            <MetadataValue
              label={t("documents.filename")}
              value={metadata.originalFilename}
              breakAll
            />
            <MetadataValue
              label={t("documents.category")}
              value={
                metadata.category
                  ? t(`documents.categories.${metadata.category}`)
                  : undefined
              }
            />
            <MetadataValue
              label={t("documents.mediaType")}
              value={metadata.mediaType}
            />
            <MetadataValue
              label={t("documents.fileSize")}
              value={formatFileSize(metadata.fileSize)}
            />
            <div className="space-y-1">
              <dt className="text-muted-foreground">
                {t("documents.lifecycle")}
              </dt>
              <dd>
                <DocumentStatusBadge status={metadata.status} />
              </dd>
            </div>
            <div className="space-y-1">
              <dt className="text-muted-foreground">
                {t("documents.scanStatus")}
              </dt>
              <dd>
                <DocumentScanStatusBadge status={metadata.scanStatus} />
              </dd>
            </div>
            <MetadataValue
              label={t("documents.uploadedAt")}
              value={formatTimestamp(metadata.createdAt, i18n.language)}
            />
            <MetadataValue
              label={t("documents.archivedAt")}
              value={formatTimestamp(metadata.archivedAt, i18n.language)}
            />
          </dl>
        )}
        {metadata && !downloadable && !detail.isFetching && (
          <p className="text-muted-foreground text-sm" role="status">
            {t("documents.downloadUnavailable")}
          </p>
        )}
        <div className="flex flex-wrap justify-end gap-2">
          <Button type="button" variant="outline" onClick={onClose}>
            {t("actions.close")}
          </Button>
          {metadata?.id && downloadable && (
            <Button
              type="button"
              disabled={downloadingId === metadata.id}
              onClick={() => onDownload(metadata)}
            >
              {downloadingId === metadata.id
                ? t("documents.downloading")
                : t("documents.download")}
            </Button>
          )}
        </div>
      </DialogContent>
    </Dialog>
  )
}

function MetadataValue({
  label,
  value,
  breakAll,
}: {
  label: string
  value?: string
  breakAll?: boolean
}) {
  return (
    <div className="min-w-0 space-y-1">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className={breakAll ? "break-all" : "break-words"}>{value || "—"}</dd>
    </div>
  )
}

function formatFileSize(size?: number) {
  if (size == null || !Number.isFinite(size)) return "—"
  if (size < 1_048_576) return `${Math.ceil(size / 1024)} KiB`
  return `${(size / 1_048_576).toFixed(1)} MiB`
}

function formatTimestamp(value: string | undefined, locale: string) {
  return formatDateTime(value, locale) ?? "—"
}
