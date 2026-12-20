import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import type { ColumnDef, PaginationState } from "@tanstack/react-table"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { useAuth } from "@/features/auth/useAuth"
import {
  reportApi,
  type ReportMetadata,
  type ReportPeriod,
  reportPeriods,
  type ReportType,
  reportTypeForRole,
} from "@/features/reports/reportApi"
import {
  reportKeys,
  useArchiveReportMutation,
  useCreateReportMutation,
  useReports,
} from "@/features/reports/reportQueries"
import {
  type ReportCreateFormValues,
  reportCreateSchema,
} from "@/features/reports/reportSchemas"
import {
  ReportStudentPicker,
  type SelectedReportStudent,
} from "@/features/reports/ReportStudentPicker"
import { ApiError } from "@/shared/api/normalizeApiError"
import { savePrivateFile } from "@/shared/api/privateFiles"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { DataTable } from "@/shared/components/DataTable"
import { FormField } from "@/shared/components/FormField"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState } from "@/shared/components/States"
import { environment } from "@/shared/config/environment"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

const defaultPageSize = 25

export function ReportsPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const client = useQueryClient()
  const allowedType = reportTypeForRole(user?.role)
  const [selectedStudents, setSelectedStudents] = useState<
    SelectedReportStudent[]
  >([])
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(defaultPageSize)
  const [typeFilter, setTypeFilter] = useState<ReportType | "">("")
  const [periodFilter, setPeriodFilter] = useState<ReportPeriod | "">("")
  const [createdReport, setCreatedReport] = useState<ReportMetadata>()
  const [generationError, setGenerationError] = useState<string>()
  const [generationMayHaveCompleted, setGenerationMayHaveCompleted] =
    useState(false)
  const [actionMessage, setActionMessage] = useState<string>()
  const [actionError, setActionError] = useState<string>()
  const [submitLocked, setSubmitLocked] = useState(false)
  const createReport = useCreateReportMutation()
  const archiveReport = useArchiveReportMutation()
  const listParams = {
    type: typeFilter || undefined,
    period: periodFilter || undefined,
    page,
    size: pageSize,
  }
  const reports = useReports(listParams)
  const form = useForm<ReportCreateFormValues>({
    resolver: zodResolver(reportCreateSchema),
    defaultValues: {
      type: allowedType ?? "PSYCHOLOGICAL",
      period: "MONTHLY",
      referenceDate: "",
      studentIds: [],
    },
  })
  const clearReportCache = useCallback(() => {
    client.removeQueries({ queryKey: reportKeys.all })
  }, [client])
  const onForbidden = useCallback(() => {
    clearReportCache()
    navigate("/forbidden", { replace: true })
  }, [clearReportCache, navigate])
  const onNotFound = useCallback(() => {
    clearReportCache()
    navigate("/not-found", { replace: true })
  }, [clearReportCache, navigate])

  useEffect(() => {
    if (!allowedType) return
    // Keep the submitted type aligned with the active backend role contract.
    form.setValue("type", allowedType)
  }, [allowedType, form])

  useEffect(() => {
    if (!(reports.error instanceof ApiError)) return
    if (reports.error.kind === "forbidden") onForbidden()
    else if (reports.error.kind === "notFound") onNotFound()
  }, [onForbidden, onNotFound, reports.error])

  useEffect(() => {
    const totalPages = reports.data?.totalPages
    if (totalPages == null) return
    const lastPage = Math.max(0, totalPages - 1)
    // Reconcile a server page after a filter or archive reduces the page count.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (page > lastPage) setPage(lastPage)
  }, [page, reports.data?.totalPages])

  async function submit(values: ReportCreateFormValues) {
    if (!allowedType || submitLocked) return
    setSubmitLocked(true)
    setGenerationError(undefined)
    setGenerationMayHaveCompleted(false)
    setActionMessage(undefined)
    setCreatedReport(undefined)
    try {
      const request = reportCreateSchema.parse({
        ...values,
        type: allowedType,
        studentIds: selectedStudents.map((student) => student.id),
      })
      const created = await createReport.mutateAsync(request)
      setCreatedReport(created)
      setPage(0)
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.code === "INSTITUTIONAL_REPORT_POLICY_UNCONFIGURED") {
          setGenerationError(t("reports.institutionalBlocked"))
        } else if (error.kind === "forbidden") {
          onForbidden()
        } else if (error.kind === "notFound") {
          onNotFound()
        } else {
          setGenerationError(generationErrorMessage(error, t))
          setGenerationMayHaveCompleted(
            error.kind === "network" || error.kind === "unavailable",
          )
        }
      } else {
        setGenerationError(t("reports.generationError"))
      }
    } finally {
      setSubmitLocked(false)
    }
  }

  async function downloadReport(report: ReportMetadata) {
    if (!report.id || report.status !== "READY") return
    setActionError(undefined)
    setActionMessage(undefined)
    try {
      const downloaded = await reportApi.download(report.id)
      savePrivateFile(downloaded, `report-${report.id}.pdf`)
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") {
        onForbidden()
        return
      }
      if (error instanceof ApiError && error.kind === "notFound") {
        void client.invalidateQueries({
          queryKey: reportKeys.lists(),
        })
      }
      setActionError(downloadErrorMessage(error, t))
    }
  }

  function archive(report: ReportMetadata) {
    if (!report.id) return
    setActionError(undefined)
    setActionMessage(undefined)
    archiveReport.mutate(report.id, {
      onSuccess: () => setActionMessage(t("reports.archived")),
      onError: (error) => {
        if (error instanceof ApiError && error.kind === "forbidden") {
          onForbidden()
          return
        }
        if (error instanceof ApiError && error.kind === "notFound") {
          void client.invalidateQueries({
            queryKey: reportKeys.lists(),
          })
        }
        setActionError(t("reports.archiveError"))
      },
    })
  }

  async function refreshAfterUncertainGeneration() {
    const result = await reports.refetch()
    if (!result.error) {
      setGenerationMayHaveCompleted(false)
      setGenerationError(undefined)
    }
  }

  const columns = useMemo<ColumnDef<ReportMetadata>[]>(
    () => [
      {
        accessorKey: "type",
        header: t("reports.type"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.type
            ? t(`reports.types.${row.original.type}`)
            : t("reports.valueUnavailable"),
      },
      {
        accessorKey: "period",
        header: t("reports.period"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.period
            ? t(`reports.periods.${row.original.period}`)
            : t("reports.valueUnavailable"),
      },
      {
        id: "scope",
        header: t("reports.scope"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.studentId
            ? t("reports.individualScope")
            : t("reports.aggregateScope"),
      },
      {
        id: "dateRange",
        header: t("reports.periodDates"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.startDate && row.original.endDate
            ? `${formatDate(row.original.startDate, i18n.language)} – ${formatDate(row.original.endDate, i18n.language)}`
            : t("reports.valueUnavailable"),
      },
      {
        accessorKey: "academicYear",
        header: t("reports.academicYear"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.academicYear ?? t("reports.valueUnavailable"),
      },
      {
        accessorKey: "generatedAt",
        header: t("reports.generatedAt"),
        enableSorting: false,
        cell: ({ row }) =>
          formatTimestamp(row.original.generatedAt, i18n.language),
      },
      {
        accessorKey: "status",
        header: t("reports.status"),
        enableSorting: false,
        cell: ({ row }) => <ReportStatusBadge status={row.original.status} />,
      },
    ],
    [i18n.language, t],
  )

  if (
    (reports.error instanceof ApiError &&
      (reports.error.kind === "forbidden" ||
        reports.error.kind === "notFound")) ||
    !allowedType
  ) {
    return null
  }

  const data = reports.data?.content ?? []
  const pagination: PaginationState = { pageIndex: page, pageSize }

  return (
    <PageContainer>
      <PageHeader
        title={t("reports.title")}
        description={t("reports.description")}
      />

      <Alert className="mb-4">
        <AlertTitle>{t("reports.summaryInfoTitle")}</AlertTitle>
        <AlertDescription>{t("reports.summaryInfo")}</AlertDescription>
      </Alert>
      <div className="grid gap-5 xl:grid-cols-[minmax(0,0.9fr)_minmax(0,1.1fr)]">
        <Card className="min-w-0">
          <CardHeader>
            <CardTitle>{t("reports.generateTitle")}</CardTitle>
            <CardDescription>
              {t("reports.generateDescription")}
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form
              className="space-y-4"
              noValidate
              onSubmit={form.handleSubmit(submit)}
            >
              <div className="space-y-2">
                <ReportStudentPicker
                  selected={selectedStudents}
                  disabled={createReport.isPending || archiveReport.isPending}
                  onChange={(next) => {
                    setCreatedReport(undefined)
                    setGenerationError(undefined)
                    setGenerationMayHaveCompleted(false)
                    setActionMessage(undefined)
                    setActionError(undefined)
                    setPage(0)
                    setSelectedStudents(next)
                  }}
                />
              </div>

              <FormField
                id="report-type"
                label={t("reports.type")}
                hint={t("reports.roleTypeHint")}
                required
              >
                <select
                  className={inputClass}
                  {...form.register("type")}
                  value={allowedType}
                  onChange={(event) => {
                    if (event.target.value === allowedType)
                      form.setValue("type", allowedType)
                  }}
                >
                  <option value={allowedType}>
                    {t(`reports.types.${allowedType}`)}
                  </option>
                </select>
              </FormField>

              <FormField
                id="report-period"
                label={t("reports.period")}
                required
                error={
                  form.formState.errors.period
                    ? t("reports.requiredPeriod")
                    : undefined
                }
              >
                <select
                  className={inputClass}
                  {...form.register("period")}
                  aria-invalid={Boolean(form.formState.errors.period)}
                >
                  {reportPeriods.map((period) => (
                    <option key={period} value={period}>
                      {t(`reports.periods.${period}`)}
                    </option>
                  ))}
                </select>
              </FormField>

              <FormField
                id="report-reference-date"
                label={t("reports.referenceDate")}
                hint={t("reports.referenceDateHint")}
                required
                error={
                  form.formState.errors.referenceDate
                    ? t("reports.requiredReferenceDate")
                    : undefined
                }
              >
                <Input
                  type="date"
                  {...form.register("referenceDate")}
                  aria-invalid={Boolean(form.formState.errors.referenceDate)}
                />
              </FormField>

              <p className="text-muted-foreground text-sm">
                {t("reports.serverPeriodNotice")}
              </p>
              {generationError && (
                <div role="alert" className="space-y-2">
                  <p className="text-destructive text-sm">{generationError}</p>
                  {generationMayHaveCompleted && (
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={() => void refreshAfterUncertainGeneration()}
                    >
                      {t("reports.refreshHistory")}
                    </Button>
                  )}
                </div>
              )}
              <Button
                type="submit"
                disabled={
                  generationMayHaveCompleted ||
                  submitLocked ||
                  createReport.isPending ||
                  form.formState.isSubmitting
                }
              >
                {createReport.isPending || form.formState.isSubmitting
                  ? t("reports.generating")
                  : t("reports.generate")}
              </Button>
            </form>
          </CardContent>
        </Card>

        <Card className="min-w-0">
          <CardHeader>
            <CardTitle>{t("reports.historyTitle")}</CardTitle>
            <CardDescription>{t("reports.historyDescription")}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-3 sm:grid-cols-2">
              <div className="space-y-2">
                <Label htmlFor="report-type-filter">
                  {t("reports.filterType")}
                </Label>
                <select
                  id="report-type-filter"
                  className={inputClass}
                  value={typeFilter}
                  onChange={(event) => {
                    setTypeFilter(event.target.value as ReportType | "")
                    setPage(0)
                  }}
                >
                  <option value="">{t("reports.allTypes")}</option>
                  <option value={allowedType}>
                    {t(`reports.types.${allowedType}`)}
                  </option>
                </select>
              </div>
              <div className="space-y-2">
                <Label htmlFor="report-period-filter">
                  {t("reports.filterPeriod")}
                </Label>
                <select
                  id="report-period-filter"
                  className={inputClass}
                  value={periodFilter}
                  onChange={(event) => {
                    setPeriodFilter(event.target.value as ReportPeriod | "")
                    setPage(0)
                  }}
                >
                  <option value="">{t("reports.allPeriods")}</option>
                  {reportPeriods.map((period) => (
                    <option key={period} value={period}>
                      {t(`reports.periods.${period}`)}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {actionMessage && (
              <p role="status" className="text-sm">
                {actionMessage}
              </p>
            )}
            {actionError && (
              <p role="alert" className="text-destructive text-sm">
                {actionError}
              </p>
            )}

            {reports.isError ? (
              <ErrorState
                description={t("reports.historyError")}
                onRetry={() => void reports.refetch()}
              />
            ) : (
              <DataTable
                columns={columns}
                data={data}
                rowCount={reports.data?.totalElements ?? 0}
                pagination={pagination}
                onPaginationChange={(next) => {
                  setPage(next.pageIndex)
                  setPageSize(next.pageSize)
                }}
                sorting={[]}
                onSortingChange={() => undefined}
                columnFilters={[]}
                onColumnFiltersChange={() => undefined}
                loading={reports.isPending || reports.isFetching}
                hasNextPage={
                  reports.data?.totalPages != null &&
                  page + 1 < reports.data.totalPages
                }
                emptyTitle={t("reports.noReports")}
                emptyDescription={t("reports.noReportsDescription")}
                renderRowActions={({ original }) => (
                  <div className="flex flex-wrap gap-2">
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      disabled={!original.id || original.status !== "READY"}
                      onClick={() => void downloadReport(original)}
                    >
                      {t("reports.downloadPdf")}
                    </Button>
                    {original.status === "READY" &&
                      original.generatedByUserId === user?.id &&
                      original.id && (
                        <ConfirmationDialog
                          trigger={
                            <Button
                              type="button"
                              size="sm"
                              variant="outline"
                              disabled={archiveReport.isPending}
                            >
                              {t("reports.archive")}
                            </Button>
                          }
                          title={t("reports.archiveTitle")}
                          description={t("reports.archiveDescription")}
                          onConfirm={() => archive(original)}
                        />
                      )}
                  </div>
                )}
              />
            )}
          </CardContent>
        </Card>
      </div>

      {createdReport && (
        <Alert className="mt-5" role="status">
          <AlertTitle>{t("reports.generated")}</AlertTitle>
          <AlertDescription>
            {t("reports.generatedPeriod", {
              period: createdReport.period
                ? t(`reports.periods.${createdReport.period}`)
                : t("reports.valueUnavailable"),
              startDate: formatDate(createdReport.startDate, i18n.language),
              endDate: formatDate(createdReport.endDate, i18n.language),
              academicYear:
                createdReport.academicYear ?? t("reports.valueUnavailable"),
            })}
          </AlertDescription>
        </Alert>
      )}
    </PageContainer>
  )
}

function generationErrorMessage(error: ApiError, t: (key: string) => string) {
  if (error.kind === "network" || error.kind === "unavailable")
    return t("reports.generationUnconfirmed")
  if (error.kind === "conflict") return t("reports.generationConflict")
  if (error.kind === "validation") return t("reports.generationValidationError")
  return t("reports.generationError")
}

function downloadErrorMessage(error: unknown, t: (key: string) => string) {
  if (error instanceof ApiError && error.kind === "unavailable")
    return t("reports.artifactUnavailable")
  return t("reports.downloadError")
}

function formatDate(value: string | undefined, locale: string) {
  if (!value) return "—"
  const date = new Date(`${value}T00:00:00`)
  return Number.isNaN(date.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale, { dateStyle: "medium" }).format(date)
}

function formatTimestamp(value: string | undefined, locale: string) {
  return formatDateTime(value, locale, environment.institutionalTimeZone) ?? "—"
}

function ReportStatusBadge({ status }: { status?: string }) {
  const { t } = useTranslation("common")
  return (
    <Badge variant={status === "READY" ? "secondary" : "outline"}>
      {status ? t(`reports.statuses.${status}`) : t("reports.valueUnavailable")}
    </Badge>
  )
}

const inputClass =
  "border-input bg-background focus-visible:border-ring focus-visible:ring-ring/50 h-9 w-full rounded-md border px-3 py-1 text-sm shadow-xs outline-none focus-visible:ring-[3px] disabled:cursor-not-allowed disabled:opacity-50"
