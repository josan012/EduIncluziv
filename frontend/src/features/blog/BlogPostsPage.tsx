import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { ArrowRight, Plus } from "lucide-react"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { Link, useNavigate } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import { type BlogListParams, blogStatuses } from "@/features/blog/blogApi"
import { blogKeys, useBlogPosts } from "@/features/blog/blogQueries"
import type { BlogListFilterValues } from "@/features/blog/blogSchemas"
import { blogListFilterSchema } from "@/features/blog/blogSchemas"
import { blogHtmlToText } from "@/features/blog/blogText"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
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
const filterDebounceMs = 400
const writers = ["ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"]

export function BlogPostsPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [filters, setFilters] = useState<BlogListParams>({
    page: 0,
    size: pageSize,
  })
  const canWrite = Boolean(user?.role && writers.includes(user.role))
  const form = useForm<BlogListFilterValues>({
    resolver: zodResolver(blogListFilterSchema),
    defaultValues: {
      status: "",
      authorId: "",
      publishedFrom: "",
      publishedTo: "",
    },
  })
  const { handleSubmit, setError } = form
  const selectedStatus = useWatch({
    control: form.control,
    name: "status",
  })
  const authorId = useWatch({
    control: form.control,
    name: "authorId",
  })
  const publishedFrom = useWatch({
    control: form.control,
    name: "publishedFrom",
  })
  const publishedTo = useWatch({
    control: form.control,
    name: "publishedTo",
  })
  const params = useMemo(
    () => ({ ...filters, page, size: pageSize }),
    [filters, page],
  )
  const posts = useBlogPosts(params)

  useEffect(() => {
    if (!(posts.error instanceof ApiError)) return
    if (posts.error.kind === "forbidden") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/forbidden", { replace: true })
    }
    if (posts.error.kind === "notFound") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [client, navigate, posts.error])

  const applyFilters = useCallback(
    (values: BlogListFilterValues) => {
      const publishedFromInstant = toInstant(values.publishedFrom)
      const publishedToInstant = toInstant(values.publishedTo)
      if (
        publishedFromInstant &&
        publishedToInstant &&
        publishedToInstant <= publishedFromInstant
      ) {
        setError("publishedTo", {
          type: "validate",
          message: "invalidDateRange",
        })
        return
      }
      setFilters({
        status: values.status || undefined,
        authorId: values.authorId || undefined,
        publishedFrom: publishedFromInstant,
        publishedTo: publishedToInstant,
        page: 0,
        size: pageSize,
      })
      setPage(0)
    },
    [setError],
  )
  const submitFilters = useMemo(
    () => handleSubmit(applyFilters),
    [applyFilters, handleSubmit],
  )

  useEffect(() => {
    const timeout = window.setTimeout(() => {
      void submitFilters()
    }, filterDebounceMs)
    return () => window.clearTimeout(timeout)
  }, [authorId, publishedFrom, publishedTo, selectedStatus, submitFilters])

  const content = posts.data?.content ?? []
  const pageCount = posts.data?.totalPages ?? 0
  const totalElements = posts.data?.totalElements ?? 0

  return (
    <PageContainer>
      <PageHeader
        title={t("blog.title")}
        description={t("blog.description")}
        actions={
          canWrite ? (
            <Button asChild>
              <Link to="/content/blog/new">
                <Plus aria-hidden="true" />
                {t("blog.create")}
              </Link>
            </Button>
          ) : undefined
        }
      />

      <Card className="mb-5">
        <CardContent className="pt-6">
          <p className="text-muted-foreground mb-4 text-sm">
            {t("blog.filtersAutoApply")}
          </p>
          <form
            className="grid gap-4 md:grid-cols-2 xl:grid-cols-4"
            onSubmit={(event) => event.preventDefault()}
          >
            <div className="space-y-2">
              <Label htmlFor="blog-status-filter">
                {t("blog.filterStatus")}
              </Label>
              <Select
                value={selectedStatus || "__all__"}
                onValueChange={(value) =>
                  form.setValue(
                    "status",
                    value === "__all__"
                      ? ""
                      : (blogStatuses.find((status) => status === value) ?? ""),
                  )
                }
              >
                <SelectTrigger id="blog-status-filter">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">
                    {t("blog.allStatuses")}
                  </SelectItem>
                  {blogStatuses.map((status) => (
                    <SelectItem key={status} value={status}>
                      {t(`blog.status.${status}`)}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-2">
              <Label htmlFor="blog-author-filter">{t("blog.authorId")}</Label>
              <Input
                id="blog-author-filter"
                autoComplete="off"
                {...form.register("authorId")}
                aria-invalid={Boolean(form.formState.errors.authorId)}
              />
              {form.formState.errors.authorId && (
                <p className="text-destructive text-sm" role="alert">
                  {t("blog.invalidAuthorId")}
                </p>
              )}
            </div>
            <div className="space-y-2">
              <Label htmlFor="blog-from-filter">
                {t("blog.publishedFrom")}
              </Label>
              <Input
                id="blog-from-filter"
                type="datetime-local"
                {...form.register("publishedFrom")}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="blog-to-filter">{t("blog.publishedTo")}</Label>
              <Input
                id="blog-to-filter"
                type="datetime-local"
                {...form.register("publishedTo")}
                aria-invalid={Boolean(form.formState.errors.publishedTo)}
              />
              {form.formState.errors.publishedTo && (
                <p className="text-destructive text-sm" role="alert">
                  {t("blog.invalidDateRange")}
                </p>
              )}
            </div>
          </form>
        </CardContent>
      </Card>

      {posts.isError ? (
        <ErrorState
          description={t("blog.listError")}
          onRetry={() => void posts.refetch()}
        />
      ) : posts.isPending ? (
        <LoadingState />
      ) : content.length === 0 ? (
        <EmptyState
          title={t("blog.emptyTitle")}
          description={t("blog.emptyDescription")}
        />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {content.map((post) => (
              <Card key={post.id} className="flex min-w-0 flex-col">
                <CardHeader className="space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <Badge variant="outline">
                      {t(`blog.status.${post.status ?? "DRAFT"}`)}
                    </Badge>
                    <time
                      className="text-muted-foreground text-xs"
                      dateTime={post.publishedAt ?? post.createdAt}
                    >
                      {formatDate(
                        post.publishedAt ?? post.createdAt,
                        i18n.language,
                      )}
                    </time>
                  </div>
                  <CardTitle className="break-words">
                    {post.title ?? t("blog.untitled")}
                  </CardTitle>
                </CardHeader>
                <CardContent className="flex flex-1 flex-col gap-4">
                  <p className="text-muted-foreground line-clamp-5 text-sm break-words whitespace-pre-wrap">
                    {blogHtmlToText(post.bodyHtml)}
                  </p>
                  <Button
                    asChild
                    variant="outline"
                    className="mt-auto self-start"
                  >
                    <Link to={`/content/blog/${post.id}`}>
                      {t("blog.openPost")}
                      <ArrowRight aria-hidden="true" />
                    </Link>
                  </Button>
                </CardContent>
              </Card>
            ))}
          </div>
          <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
            <p className="text-muted-foreground text-sm">
              {t("blog.results", { count: totalElements })}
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
                disabled={page === 0 || posts.isFetching}
                onClick={() => setPage((value) => Math.max(value - 1, 0))}
              >
                {t("actions.previous")}
              </Button>
              <Button
                variant="outline"
                size="sm"
                disabled={page + 1 >= pageCount || posts.isFetching}
                onClick={() => setPage((value) => value + 1)}
              >
                {t("actions.next")}
              </Button>
            </div>
          </div>
        </>
      )}
    </PageContainer>
  )
}

function toInstant(value: string): string | undefined {
  if (!value) return undefined
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString()
}

function formatDate(value: string | undefined, locale: string): string {
  return formatDateTime(value, locale) ?? "—"
}
