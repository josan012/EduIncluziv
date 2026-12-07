import { useQueryClient } from "@tanstack/react-query"
import { Eye, FileText, Search } from "lucide-react"
import { useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useNavigate } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import {
  regulationCategories,
  type RegulationCategory,
  type RegulationListParams,
} from "@/features/regulations/regulationApi"
import { RegulationPdfPreview } from "@/features/regulations/RegulationPdfPreview"
import {
  regulationKeys,
  useRegulations,
} from "@/features/regulations/regulationQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select"

const pageSize = 12

export function RegulationsPage() {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const client = useQueryClient()
  const [draftTitle, setDraftTitle] = useState("")
  const [draftCategory, setDraftCategory] = useState<RegulationCategory | "">(
    "",
  )
  const [filters, setFilters] = useState<
    Pick<RegulationListParams, "title" | "category">
  >({})
  const [page, setPage] = useState(0)
  const [previewId, setPreviewId] = useState<string>()
  const canAdminister = user?.role === "ADMIN"
  const params = useMemo(
    () => ({ ...filters, page, size: pageSize }),
    [filters, page],
  )
  const regulations = useRegulations(params)

  useEffect(() => {
    if (!(regulations.error instanceof ApiError)) return
    if (regulations.error.kind === "forbidden") {
      client.removeQueries({ queryKey: regulationKeys.all })
      navigate("/forbidden", { replace: true })
    }
    if (regulations.error.kind === "notFound") {
      client.removeQueries({ queryKey: regulationKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [client, navigate, regulations.error])

  function applyFilters(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setFilters({
      title: draftTitle.trim() || undefined,
      category: draftCategory || undefined,
    })
    setPage(0)
  }

  const rows = regulations.data?.content ?? []
  const previewRegulation = rows.find((item) => item.id === previewId)
  const pageCount = regulations.data?.totalPages ?? 0
  const count = regulations.data?.totalElements ?? 0

  return (
    <PageContainer>
      <PageHeader
        title={t("regulations.title")}
        description={t("regulations.description")}
        actions={
          canAdminister ? (
            <Button asChild>
              <Link to="/content/regulations/new">
                {t("regulations.upload")}
              </Link>
            </Button>
          ) : undefined
        }
      />
      <Card className="mb-5">
        <CardContent className="pt-6">
          <form
            className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_minmax(14rem,0.5fr)_auto]"
            onSubmit={applyFilters}
          >
            <div className="space-y-2">
              <Label htmlFor="regulation-title-filter">
                {t("regulations.searchTitle")}
              </Label>
              <Input
                id="regulation-title-filter"
                value={draftTitle}
                onChange={(event) => setDraftTitle(event.target.value)}
                maxLength={200}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="regulation-category-filter">
                {t("regulations.category")}
              </Label>
              <Select
                value={draftCategory || "__all__"}
                onValueChange={(value) =>
                  setDraftCategory(
                    value === "__all__"
                      ? ""
                      : (regulationCategories.find(
                          (category) => category === value,
                        ) ?? ""),
                  )
                }
              >
                <SelectTrigger id="regulation-category-filter">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">
                    {t("regulations.allCategories")}
                  </SelectItem>
                  {regulationCategories.map((category) => (
                    <SelectItem key={category} value={category}>
                      {t(`regulations.categories.${category}`)}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="flex items-end">
              <Button type="submit" variant="outline" className="w-full">
                <Search aria-hidden="true" />
                {t("regulations.search")}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
      {regulations.isError ? (
        <ErrorState
          description={t("regulations.listError")}
          onRetry={() => void regulations.refetch()}
        />
      ) : regulations.isPending ? (
        <LoadingState />
      ) : rows.length === 0 ? (
        <EmptyState
          title={t("regulations.emptyTitle")}
          description={t("regulations.emptyDescription")}
        />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {rows.map((regulation) => (
              <Card key={regulation.id} className="flex min-w-0 flex-col">
                <CardHeader className="space-y-3">
                  <Badge variant="outline">
                    {t(
                      `regulations.categories.${regulation.category ?? "REGULATION"}`,
                    )}
                  </Badge>
                  <CardTitle className="break-words">
                    {regulation.title ?? t("regulations.untitled")}
                  </CardTitle>
                </CardHeader>
                <CardContent className="flex flex-1 flex-col gap-4">
                  <p className="text-muted-foreground line-clamp-4 text-sm break-words whitespace-pre-wrap">
                    {regulation.description}
                  </p>
                  <p className="text-muted-foreground text-xs">
                    {t("regulations.effectiveRange", {
                      from:
                        regulation.effectiveFrom ??
                        t("regulations.notSpecified"),
                      to:
                        regulation.effectiveTo ?? t("regulations.notSpecified"),
                    })}
                  </p>
                  <div className="mt-auto flex flex-wrap gap-2">
                    <Button
                      variant="outline"
                      onClick={() =>
                        setPreviewId((current) =>
                          current === regulation.id ? undefined : regulation.id,
                        )
                      }
                      aria-haspopup="dialog"
                    >
                      <Eye aria-hidden="true" />
                      {previewId === regulation.id
                        ? t("regulations.closePreview")
                        : t("regulations.previewPdf")}
                    </Button>
                    <Button asChild variant="outline">
                      <Link to={`/content/regulations/${regulation.id}`}>
                        <FileText aria-hidden="true" />
                        {t("regulations.details")}
                      </Link>
                    </Button>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
          <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
            <p className="text-muted-foreground text-sm">
              {t("regulations.results", { count })}
            </p>
            <div className="flex max-w-full min-w-0 flex-wrap items-center justify-end gap-2">
              <span className="text-muted-foreground text-sm">
                {t("forms.pageOf", {
                  current: page + 1,
                  total: pageCount || "–",
                })}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={page === 0 || regulations.isFetching}
                onClick={() => setPage((value) => Math.max(value - 1, 0))}
              >
                {t("actions.previous")}
              </Button>
              <Button
                variant="outline"
                size="sm"
                disabled={page + 1 >= pageCount || regulations.isFetching}
                onClick={() => setPage((value) => value + 1)}
              >
                {t("actions.next")}
              </Button>
            </div>
          </div>
          {previewRegulation && (
            <RegulationPdfPreview
              regulation={previewRegulation}
              open
              onOpenChange={(open) => {
                if (!open) setPreviewId(undefined)
              }}
            />
          )}
        </>
      )}
    </PageContainer>
  )
}
