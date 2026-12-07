import { useQueryClient } from "@tanstack/react-query"
import { Download, Eye, Pencil } from "lucide-react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useNavigate, useParams } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import { regulationApi } from "@/features/regulations/regulationApi"
import { RegulationPdfPreview } from "@/features/regulations/RegulationPdfPreview"
import {
  regulationKeys,
  useArchiveRegulation,
  useRegulation,
} from "@/features/regulations/regulationQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { savePrivateFile } from "@/shared/api/privateFiles"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { Alert, AlertDescription } from "@/shared/ui/alert"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent } from "@/shared/ui/card"

export function RegulationDetailPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const { regulationId = "" } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const archive = useArchiveRegulation()
  const regulation = useRegulation(
    regulationId,
    !archive.isPending && !archive.isSuccess,
  )
  const [error, setError] = useState<string>()
  const [isPreviewOpen, setIsPreviewOpen] = useState(false)
  const isAdmin = user?.role === "ADMIN"

  useEffect(() => {
    if (!(regulation.error instanceof ApiError)) return
    if (regulation.error.kind === "forbidden") {
      client.removeQueries({ queryKey: regulationKeys.all })
      navigate("/forbidden", { replace: true })
    }
    if (regulation.error.kind === "notFound") {
      client.removeQueries({ queryKey: regulationKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [client, navigate, regulation.error])

  async function download() {
    if (!regulation.data) return
    setError(undefined)
    try {
      const file = await regulationApi.download(regulation.data)
      savePrivateFile(
        file,
        regulation.data.originalFilename ?? "regulation.pdf",
      )
    } catch (reason) {
      if (reason instanceof ApiError && reason.kind === "forbidden") {
        client.removeQueries({ queryKey: regulationKeys.all })
        navigate("/forbidden", { replace: true })
        return
      }
      if (reason instanceof ApiError && reason.kind === "notFound") {
        client.removeQueries({ queryKey: regulationKeys.all })
        navigate("/not-found", { replace: true })
        return
      }
      setError(t("regulations.downloadError"))
    }
  }

  if (regulation.isPending) return <LoadingState />
  if (regulation.isError || !regulation.data) {
    return (
      <ErrorState
        description={t("regulations.detailError")}
        onRetry={() => void regulation.refetch()}
      />
    )
  }

  const item = regulation.data

  return (
    <PageContainer>
      <PageHeader
        title={item.title ?? t("regulations.untitled")}
        description={t("regulations.detailDescription")}
        actions={
          <>
            <Button asChild variant="outline">
              <Link to="/content/regulations">
                {t("regulations.backToLibrary")}
              </Link>
            </Button>
            {isAdmin && item.id && (
              <Button asChild variant="outline">
                <Link to={`/content/regulations/${item.id}/edit`}>
                  <Pencil aria-hidden="true" />
                  {t("actions.edit")}
                </Link>
              </Button>
            )}
            {isAdmin && item.id && (
              <ConfirmationDialog
                trigger={
                  <Button variant="destructive" disabled={archive.isPending}>
                    {t("regulations.archive")}
                  </Button>
                }
                title={t("regulations.archiveTitle")}
                description={t("regulations.archiveDescription")}
                destructive
                onConfirm={() =>
                  archive.mutate(item.id ?? "", {
                    onSuccess: () =>
                      navigate("/content/regulations", { replace: true }),
                    onError: (reason) => {
                      if (
                        reason instanceof ApiError &&
                        reason.kind === "forbidden"
                      ) {
                        client.removeQueries({ queryKey: regulationKeys.all })
                        navigate("/forbidden", { replace: true })
                      } else setError(t("regulations.actionError"))
                    },
                  })
                }
              />
            )}
          </>
        }
      />
      {error && (
        <Alert className="mb-4" variant="destructive" role="alert">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <Card>
          <CardContent className="space-y-5 pt-6">
            <div className="flex flex-wrap gap-2">
              <Badge variant="outline">
                {t(`regulations.categories.${item.category ?? "REGULATION"}`)}
              </Badge>
              <Badge variant="secondary">
                {t(`regulations.status.${item.status ?? "ACTIVE"}`)}
              </Badge>
            </div>
            <p className="break-words whitespace-pre-wrap">
              {item.description}
            </p>
            <div className="flex flex-wrap gap-2">
              <Button
                variant="outline"
                onClick={() => setIsPreviewOpen((open) => !open)}
                aria-haspopup="dialog"
              >
                <Eye aria-hidden="true" />
                {isPreviewOpen
                  ? t("regulations.closePreview")
                  : t("regulations.previewPdf")}
              </Button>
              <Button onClick={() => void download()}>
                <Download aria-hidden="true" />
                {t("regulations.downloadPdf")}
              </Button>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="space-y-4 pt-6 text-sm">
            <div>
              <p className="text-muted-foreground">
                {t("regulations.filename")}
              </p>
              <p className="font-medium break-all">
                {item.originalFilename ?? "—"}
              </p>
            </div>
            <div>
              <p className="text-muted-foreground">
                {t("regulations.fileSize")}
              </p>
              <p>{formatSize(item.fileSize)}</p>
            </div>
            <div>
              <p className="text-muted-foreground">
                {t("regulations.effectiveFrom")}
              </p>
              <p>{formatDate(item.effectiveFrom, i18n.language)}</p>
            </div>
            <div>
              <p className="text-muted-foreground">
                {t("regulations.effectiveTo")}
              </p>
              <p>{formatDate(item.effectiveTo, i18n.language)}</p>
            </div>
            <div>
              <p className="text-muted-foreground">
                {t("regulations.visibility")}
              </p>
              <p>
                {(item.visibleRoles ?? []).length
                  ? (item.visibleRoles ?? [])
                      .map((role) => t(`roles.${role}`))
                      .join(", ")
                  : t("regulations.allRoles")}
              </p>
            </div>
          </CardContent>
        </Card>
      </div>
      <RegulationPdfPreview
        regulation={item}
        open={isPreviewOpen}
        onOpenChange={setIsPreviewOpen}
      />
    </PageContainer>
  )
}

function formatDate(value: string | undefined, locale: string): string {
  if (!value) return "—"
  const [year, month, day] = value.split("-").map(Number)
  if (!year || !month || !day) return "—"
  return new Intl.DateTimeFormat(locale, { dateStyle: "medium" }).format(
    new Date(year, month - 1, day),
  )
}

function formatSize(size: number | undefined): string {
  if (size == null) return "—"
  return `${(size / (1024 * 1024)).toFixed(2)} MB`
}
