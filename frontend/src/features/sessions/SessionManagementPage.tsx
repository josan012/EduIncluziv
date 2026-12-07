import { useQueryClient } from "@tanstack/react-query"
import type { ColumnDef } from "@tanstack/react-table"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { assessmentKeys } from "@/features/assessments/assessmentQueries"
import { useAuth } from "@/features/auth/AuthProvider"
import {
  type ActivityType,
  type ProfessionalSession,
  type SessionListParams,
} from "@/features/sessions/sessionApi"
import { SessionEditor } from "@/features/sessions/SessionEditor"
import {
  sessionKeys,
  useArchiveSessionMutation,
  useProfessionalSession,
  useSessions,
  useSessionStatistics,
} from "@/features/sessions/sessionQueries"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatStudentName } from "@/shared/lib/personName"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

const activityTypes: ActivityType[] = [
  "PSYCHOLOGICAL_COUNSELING",
  "PSYCHOPEDAGOGICAL_ACTIVITY",
  "COGNITIVE_STIMULATION",
  "SPECIALIZED_INTERVENTION",
  "EDUCATIONAL_ACTIVITY",
  "ASSISTED_LESSON",
]

export function SessionManagementPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [fromDate, setFromDate] = useState("")
  const [toDate, setToDate] = useState("")
  const [activityType, setActivityType] = useState<ActivityType | "">("")
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(25)
  const [selectedId, setSelectedId] = useState<string>()
  const [editor, setEditor] = useState<ProfessionalSession | "new">()
  const [archiveError, setArchiveError] = useState<string>()
  const rangeValid = !fromDate || !toDate || fromDate <= toDate
  const params: SessionListParams = {
    fromDate: fromDate || undefined,
    toDate: toDate || undefined,
    activityType: activityType || undefined,
    page,
    size: pageSize,
  }
  const result = useSessions(params, rangeValid)
  const statistics = useSessionStatistics(
    {
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
      activityType: activityType || undefined,
    },
    rangeValid,
  )
  const archive = useArchiveSessionMutation()
  const rows = result.data?.content ?? []
  const columns = useMemo<ColumnDef<ProfessionalSession>[]>(
    () => [
      {
        accessorKey: "sessionDate",
        header: t("records.sessionDate"),
        enableSorting: false,
        cell: ({ row }) =>
          `${formatDate(row.original.sessionDate, i18n.language)} · ${row.original.startTime?.slice(0, 5) ?? "—"}`,
      },
      {
        accessorKey: "sessionType",
        header: t("records.sessionType"),
        enableSorting: false,
        cell: ({ row }) => (
          <Badge variant="secondary">
            {t(`records.sessionTypes.${row.original.sessionType}`)}
          </Badge>
        ),
      },
      {
        accessorKey: "activityType",
        header: t("records.activityType"),
        enableSorting: false,
        cell: ({ row }) =>
          t(`records.activityTypes.${row.original.activityType}`),
      },
      {
        accessorKey: "topic",
        header: t("records.topic"),
        enableSorting: false,
      },
      {
        id: "participants",
        header: t("records.participantCount"),
        enableSorting: false,
        cell: ({ row }) => row.original.participantIds?.length ?? 0,
      },
    ],
    [i18n.language, t],
  )

  useEffect(() => {
    const totalPages = result.data?.totalPages
    if (totalPages == null) return
    // Keep the controlled page valid when an archive reduces server page count.
    // eslint-disable-next-line react-hooks/set-state-in-effect -- reconcile the controlled index after server totals change
    if (page > Math.max(0, totalPages - 1)) setPage(Math.max(0, totalPages - 1))
  }, [page, result.data?.totalPages])

  const onForbidden = useCallback(() => {
    queryClient.removeQueries({ queryKey: sessionKeys.all })
    queryClient.removeQueries({ queryKey: assessmentKeys.all })
    queryClient.removeQueries({ queryKey: studentKeys.all })
    navigate("/forbidden", { replace: true })
  }, [navigate, queryClient])

  return (
    <PageContainer>
      <PageHeader
        title={t("records.sessionsTitle")}
        description={t("records.sessionsDescription")}
        actions={
          <Button onClick={() => setEditor("new")}>
            {t("records.newSession")}
          </Button>
        }
      />
      <section aria-label={t("records.sessionStatistics")} className="mb-6">
        {!rangeValid ? (
          <p role="status" className="text-muted-foreground">
            {t("records.invalidDateRange")}
          </p>
        ) : statistics.isError ? (
          <RecordError
            error={statistics.error}
            onRetry={() => void statistics.refetch()}
            onForbidden={onForbidden}
          />
        ) : statistics.isPending || statistics.isFetching ? (
          <LoadingState />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
            <Metric
              title={t("records.totalSessions")}
              value={statistics.data?.numberOfSessions}
            />
            <Metric
              title={t("records.individualSessions")}
              value={statistics.data?.numberOfIndividualSessions}
            />
            <Metric
              title={t("records.groupSessions")}
              value={statistics.data?.numberOfGroupSessions}
            />
            <Metric
              title={t("records.uniqueParticipants")}
              value={statistics.data?.numberOfUniqueParticipants}
            />
            <Metric
              title={t("records.participantSessionAssociations")}
              value={statistics.data?.totalParticipantSessionAssociations}
            />
          </div>
        )}
        <p className="text-muted-foreground mt-2 text-xs">
          {t("records.statisticsScope")}
        </p>
      </section>
      <section
        aria-label={t("records.filters")}
        className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-3"
      >
        <DateFilter
          id="session-from"
          label={t("records.fromDate")}
          value={fromDate}
          onChange={(value) => {
            setFromDate(value)
            setPage(0)
          }}
        />
        <DateFilter
          id="session-to"
          label={t("records.toDate")}
          value={toDate}
          onChange={(value) => {
            setToDate(value)
            setPage(0)
          }}
        />
        <div className="space-y-1.5">
          <Label htmlFor="session-activity-filter">
            {t("records.activityType")}
          </Label>
          <select
            id="session-activity-filter"
            className={selectClass}
            value={activityType}
            onChange={(event) => {
              setActivityType(event.target.value as ActivityType | "")
              setPage(0)
            }}
          >
            <option value="">{t("records.allActivityTypes")}</option>
            {activityTypes.map((item) => (
              <option key={item} value={item}>
                {t(`records.activityTypes.${item}`)}
              </option>
            ))}
          </select>
        </div>
      </section>
      {!rangeValid && (
        <p role="alert" className="text-destructive mb-3 text-sm">
          {t("records.invalidDateRange")}
        </p>
      )}
      {archiveError && (
        <p role="alert" className="text-destructive mb-3 text-sm">
          {archiveError}
        </p>
      )}
      {!rangeValid ? (
        <p role="status" className="text-muted-foreground">
          {t("records.invalidDateRange")}
        </p>
      ) : result.isError ? (
        <RecordError
          error={result.error}
          onRetry={() => void result.refetch()}
          onForbidden={onForbidden}
        />
      ) : (
        <DataTable
          columns={columns}
          data={rows}
          rowCount={result.data?.totalElements ?? rows.length}
          pagination={{ pageIndex: page, pageSize }}
          onPaginationChange={(next) => {
            setPage(next.pageIndex)
            setPageSize(next.pageSize)
          }}
          sorting={[]}
          onSortingChange={() => undefined}
          columnFilters={[]}
          onColumnFiltersChange={() => undefined}
          loading={!rangeValid || result.isPending || result.isFetching}
          hasNextPage={
            result.data?.number != null && result.data.totalPages != null
              ? result.data.number + 1 < result.data.totalPages
              : false
          }
          emptyTitle={t("records.noSessions")}
          renderRowActions={(row) => (
            <div className="flex flex-wrap gap-2">
              <Button
                size="sm"
                variant="outline"
                onClick={() => setSelectedId(row.original.id)}
              >
                {t("records.details")}
              </Button>
              {row.original.responsibleSpecialistId === user?.id &&
                !row.original.archivedAt && (
                  <>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => setEditor(row.original)}
                    >
                      {t("records.edit")}
                    </Button>
                    <ConfirmationDialog
                      trigger={
                        <Button size="sm" variant="destructive">
                          {t("records.archive")}
                        </Button>
                      }
                      title={t("records.archiveSessionTitle")}
                      description={t("records.archiveSessionDescription")}
                      destructive
                      onConfirm={() =>
                        archive.mutate(row.original.id ?? "", {
                          onError: (error) => {
                            if (
                              error instanceof ApiError &&
                              error.kind === "forbidden"
                            )
                              onForbidden()
                            else setArchiveError(t("records.archiveError"))
                          },
                        })
                      }
                    />
                  </>
                )}
            </div>
          )}
        />
      )}
      <SessionDetailDialog
        sessionId={selectedId}
        onClose={() => setSelectedId(undefined)}
        onForbidden={onForbidden}
      />
      <Dialog open={Boolean(editor)} onOpenChange={() => undefined}>
        <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
          <DialogHeader>
            <DialogTitle>
              {editor === "new"
                ? t("records.newSession")
                : t("records.editSession")}
            </DialogTitle>
            <DialogDescription>
              {t("records.sessionConfidentiality")}
            </DialogDescription>
          </DialogHeader>
          {editor && (
            <SessionEditor
              key={editor === "new" ? "new" : editor.id}
              session={editor === "new" ? undefined : editor}
              onClose={() => setEditor(undefined)}
              onForbidden={onForbidden}
            />
          )}
        </DialogContent>
      </Dialog>
    </PageContainer>
  )
}

export function SessionDetailDialog({
  sessionId,
  onClose,
  onForbidden,
}: {
  sessionId?: string
  onClose: () => void
  onForbidden: () => void
}) {
  const { t, i18n } = useTranslation("common")
  const detail = useProfessionalSession(sessionId)
  useEffect(() => {
    if (detail.error instanceof ApiError && detail.error.kind === "forbidden")
      onForbidden()
  }, [detail.error, onForbidden])
  return (
    <Dialog
      open={Boolean(sessionId)}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{t("records.sessionDetail")}</DialogTitle>
          <DialogDescription>
            {t("records.sessionConfidentiality")}
          </DialogDescription>
        </DialogHeader>
        {(detail.isPending || detail.isFetching) && <LoadingState />}
        {detail.isError && (
          <ErrorState title={t("records.detailUnavailable")} />
        )}
        {detail.data && !detail.isError && !detail.isFetching && (
          <div className="space-y-3 text-sm">
            <p>
              {formatDate(detail.data.sessionDate, i18n.language)} ·{" "}
              {detail.data.startTime?.slice(0, 5)} ·{" "}
              {t(`records.sessionTypes.${detail.data.sessionType}`)} ·{" "}
              {t(`records.activityTypes.${detail.data.activityType}`)}
            </p>
            <Detail label={t("records.topic")} value={detail.data.topic} />
            <Detail
              label={t("records.durationMinutes")}
              value={String(detail.data.durationMinutes ?? "—")}
            />
            <Detail label={t("records.subject")} value={detail.data.subject} />
            <Detail
              label={t("records.teacherName")}
              value={detail.data.teacherName}
            />
            <Detail
              label={t("records.description")}
              value={detail.data.description}
            />
            <Detail
              label={t("records.professionalObservations")}
              value={detail.data.professionalObservations}
            />
            <section className="space-y-1">
              <h3 className="font-medium">{t("records.participantCount")}</h3>
              <ul className="list-disc space-y-1 pl-5">
                {(detail.data.participants ?? []).map((participant) => (
                  <li key={participant.id}>
                    {[
                      formatStudentName(
                        participant.lastName,
                        participant.firstName,
                      ),
                      participant.registrationCode,
                    ]
                      .filter(Boolean)
                      .join(" · ")}
                  </li>
                ))}
              </ul>
              {(detail.data.participants?.length ?? 0) === 0 && (
                <p>{String(detail.data.participantIds?.length ?? 0)}</p>
              )}
            </section>
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}

function Metric({ title, value }: { title: string; value?: number }) {
  return (
    <Card>
      <CardHeader className="pb-2">
        <CardTitle className="text-sm font-medium">{title}</CardTitle>
      </CardHeader>
      <CardContent>
        <p className="text-2xl font-semibold tabular-nums">{value ?? "—"}</p>
      </CardContent>
    </Card>
  )
}

function Detail({ label, value }: { label: string; value?: string }) {
  return (
    <section className="space-y-1">
      <h3 className="font-medium">{label}</h3>
      <p className="bg-muted/40 rounded-md p-3 whitespace-pre-wrap">
        {value || "—"}
      </p>
    </section>
  )
}

function RecordError({
  error,
  onRetry,
  onForbidden,
}: {
  error: unknown
  onRetry: () => void
  onForbidden: () => void
}) {
  const { t } = useTranslation("common")
  useEffect(() => {
    if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
  }, [error, onForbidden])
  return (
    <ErrorState
      title={t(
        error instanceof ApiError && error.kind === "forbidden"
          ? "states.forbiddenTitle"
          : "records.loadError",
      )}
      onRetry={onRetry}
    />
  )
}

function DateFilter({
  id,
  label,
  value,
  onChange,
}: {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
}) {
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        type="date"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </div>
  )
}

function formatDate(value?: string, locale = "ro") {
  if (!value) return "—"
  const date = new Date(`${value}T12:00:00`)
  return Number.isNaN(date.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale).format(date)
}

const selectClass =
  "border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
