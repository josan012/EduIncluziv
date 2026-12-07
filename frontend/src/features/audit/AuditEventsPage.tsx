import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { useCallback, useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type { AuditQuery } from "@/features/audit/auditApi"
import { auditKeys } from "@/features/audit/auditQueries"
import { useAuditEvents } from "@/features/audit/auditQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { formatTimestamp } from "@/shared/lib/dateTime"
import { Button } from "@/shared/ui/button"
import { Input } from "@/shared/ui/input"

interface AuditFilterValues {
  actorId: string
  action: string
  resourceType: string
  from: string
  to: string
}

const emptyFilters: AuditFilterValues = {
  actorId: "",
  action: "",
  resourceType: "",
  from: "",
  to: "",
}

function toInstant(value: string): string | undefined {
  if (!value) return undefined
  const parsed = new Date(value)
  return Number.isNaN(parsed.getTime()) ? undefined : parsed.toISOString()
}

function redactedActor(id?: string, unavailable = "—") {
  if (!id) return unavailable
  return `…${id.slice(-6)}`
}

export function AuditEventsPage() {
  const { t, i18n } = useTranslation("common")
  const queryClient = useQueryClient()
  const browserTimeZone =
    Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC"
  const [serverDenied, setServerDenied] = useState(false)
  const schema = useMemo(
    () =>
      z
        .object({
          actorId: z
            .string()
            .trim()
            .refine(
              (value) =>
                value === "" || z.string().uuid().safeParse(value).success,
            ),
          action: z.string().max(80),
          resourceType: z.string().max(80),
          from: z.string(),
          to: z.string(),
        })
        .refine((value) => !value.from || !value.to || value.from < value.to, {
          path: ["to"],
        }),
    [],
  )
  const form = useForm<AuditFilterValues>({
    resolver: zodResolver(schema),
    defaultValues: emptyFilters,
  })
  const [active, setActive] = useState<AuditQuery>({ page: 0, size: 25 })
  const onForbidden = useCallback(() => {
    setServerDenied(true)
    queryClient.removeQueries({ queryKey: auditKeys.all })
  }, [queryClient])
  const result = useAuditEvents(active, {
    enabled: !serverDenied,
    onForbidden,
  })

  const entries = result.data?.content ?? []
  const page = result.data?.number ?? active.page
  const totalPages = result.data?.totalPages ?? 0
  const formatDate = (value?: string) => {
    if (!value) return t("audit.dateUnavailable")
    return formatTimestamp(value, i18n.language) ?? t("audit.dateUnavailable")
  }

  function applyFilters(values: AuditFilterValues) {
    const actorId = values.actorId.trim()
    setActive({
      actorId: actorId || undefined,
      action: values.action.trim() || undefined,
      resourceType: values.resourceType.trim() || undefined,
      from: toInstant(values.from),
      to: toInstant(values.to),
      page: 0,
      size: 25,
    })
  }

  const fieldError = form.formState.errors.actorId
    ? t("audit.invalidActor")
    : form.formState.errors.to
      ? t("audit.invalidRange")
      : form.formState.errors.action || form.formState.errors.resourceType
        ? t("audit.invalidFilter")
        : undefined

  return (
    <PageContainer>
      <PageHeader
        title={t("audit.title")}
        description={t("audit.description")}
      />
      <form
        className="mb-6 space-y-4 rounded-lg border p-4"
        aria-label={t("audit.filters")}
        onSubmit={form.handleSubmit(applyFilters)}
      >
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
          <div className="space-y-2">
            <label htmlFor="audit-actor" className="text-sm font-medium">
              {t("audit.actorId")}
            </label>
            <Input
              id="audit-actor"
              autoComplete="off"
              {...form.register("actorId")}
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="audit-action" className="text-sm font-medium">
              {t("audit.action")}
            </label>
            <Input
              id="audit-action"
              maxLength={80}
              {...form.register("action")}
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="audit-resource" className="text-sm font-medium">
              {t("audit.resourceType")}
            </label>
            <Input
              id="audit-resource"
              maxLength={80}
              {...form.register("resourceType")}
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="audit-from" className="text-sm font-medium">
              {t("audit.from")}
            </label>
            <Input
              id="audit-from"
              type="datetime-local"
              aria-describedby="audit-time-zone"
              {...form.register("from")}
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="audit-to" className="text-sm font-medium">
              {t("audit.to")}
            </label>
            <Input
              id="audit-to"
              type="datetime-local"
              aria-describedby="audit-time-zone"
              {...form.register("to")}
            />
          </div>
        </div>
        <p id="audit-time-zone" className="text-muted-foreground text-sm">
          {t("audit.localTimeZone", { timeZone: browserTimeZone })}
        </p>
        {fieldError && (
          <p role="alert" className="text-destructive text-sm">
            {fieldError}
          </p>
        )}
        <div className="flex flex-wrap gap-2">
          <Button type="submit">{t("audit.applyFilters")}</Button>
          <Button
            type="button"
            variant="outline"
            onClick={() => {
              form.reset(emptyFilters)
              setActive({ page: 0, size: 25 })
            }}
          >
            {t("audit.clearFilters")}
          </Button>
        </div>
      </form>

      {serverDenied ? (
        <ErrorState description={t("audit.forbidden")} />
      ) : result.isPending ? (
        <LoadingState />
      ) : result.isError ? (
        <ErrorState
          description={
            serverDenied ||
            (result.error instanceof ApiError && result.error.status === 403)
              ? t("audit.forbidden")
              : t("audit.loadError")
          }
          onRetry={
            serverDenied ||
            (result.error instanceof ApiError && result.error.status === 403)
              ? undefined
              : () => void result.refetch()
          }
        />
      ) : entries.length === 0 ? (
        <EmptyState
          title={t("audit.emptyTitle")}
          description={t("audit.emptyDescription")}
        />
      ) : (
        <>
          <div
            className="overflow-x-auto rounded-lg border"
            role="region"
            aria-label={t("audit.tableScrollRegion")}
            tabIndex={0}
          >
            <table className="w-full min-w-[44rem] text-left text-sm">
              <caption className="sr-only">{t("audit.title")}</caption>
              <thead className="bg-muted/60">
                <tr>
                  <th scope="col" className="p-3">
                    {t("audit.occurredAt")}
                  </th>
                  <th scope="col" className="p-3">
                    {t("audit.actor")}
                  </th>
                  <th scope="col" className="p-3">
                    {t("audit.action")}
                  </th>
                  <th scope="col" className="p-3">
                    {t("audit.resourceType")}
                  </th>
                  <th scope="col" className="p-3">
                    {t("audit.outcome")}
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {entries.map((entry, index) => (
                  <tr key={entry.id ?? `${entry.occurredAt}-${index}`}>
                    <td className="p-3 whitespace-nowrap">
                      {formatDate(entry.occurredAt)}
                    </td>
                    <td
                      className="p-3 font-mono"
                      aria-label={t("audit.redactedActor")}
                    >
                      {redactedActor(entry.actorUserId, t("audit.systemActor"))}
                    </td>
                    <td className="p-3 break-words">
                      {entry.action ?? t("audit.unknown")}
                    </td>
                    <td className="p-3">
                      {entry.resourceType ?? t("audit.unknown")}
                    </td>
                    <td className="p-3">
                      {entry.outcome ?? t("audit.unknown")}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <nav
            className="mt-4 flex flex-wrap items-center justify-between gap-3"
            aria-label={t("audit.pagination")}
          >
            <p className="text-muted-foreground text-sm">
              {t("audit.pageSummary", { page: page + 1, pages: totalPages })}
            </p>
            <div className="flex gap-2">
              <Button
                variant="outline"
                disabled={page <= 0 || result.isFetching}
                onClick={() =>
                  setActive((current) => ({
                    ...current,
                    page: Math.max(0, current.page - 1),
                  }))
                }
              >
                {t("actions.previous")}
              </Button>
              <Button
                variant="outline"
                disabled={
                  totalPages === 0 ||
                  page + 1 >= totalPages ||
                  result.isFetching
                }
                onClick={() =>
                  setActive((current) => ({
                    ...current,
                    page: current.page + 1,
                  }))
                }
              >
                {t("actions.next")}
              </Button>
            </div>
          </nav>
        </>
      )}
    </PageContainer>
  )
}
