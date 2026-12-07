import { useQueryClient } from "@tanstack/react-query"
import type { ColumnDef, PaginationState } from "@tanstack/react-table"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import type {
  Assessment,
  AssessmentListParams,
  AssessmentType,
} from "@/features/assessments/assessmentApi"
import { AssessmentEditor } from "@/features/assessments/AssessmentEditor"
import {
  assessmentKeys,
  useArchiveAssessmentMutation,
  useAssessment,
  useAssessments,
} from "@/features/assessments/assessmentQueries"
import { useAuth } from "@/features/auth/AuthProvider"
import { sessionKeys } from "@/features/sessions/sessionQueries"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

const assessmentTypes: AssessmentType[] = [
  "INITIAL",
  "PSYCHOLOGICAL",
  "PSYCHOPEDAGOGICAL",
  "STAP",
  "STAP_REASSESSMENT",
  "PERIODIC",
]

export function AssessmentManagementPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [student, setStudent] = useState<StudentOption[]>([])
  const [type, setType] = useState<AssessmentType | "">("")
  const [fromDate, setFromDate] = useState("")
  const [toDate, setToDate] = useState("")
  const [includeArchived, setIncludeArchived] = useState(false)
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(25)
  const [selectedId, setSelectedId] = useState<string>()
  const [editor, setEditor] = useState<Assessment | "new">()
  const [archiveError, setArchiveError] = useState<string>()
  const params: AssessmentListParams = {
    studentId: student[0]?.id,
    type: type || undefined,
    fromDate: fromDate || undefined,
    toDate: toDate || undefined,
    includeArchived,
    page,
    size: pageSize,
  }
  const rangeValid = !fromDate || !toDate || fromDate <= toDate
  const result = useAssessments(params, rangeValid)
  const archive = useArchiveAssessmentMutation()
  const rows = result.data?.content ?? []
  const columns = useMemo<ColumnDef<Assessment>[]>(
    () => [
      {
        accessorKey: "assessmentDate",
        header: t("records.assessmentDate"),
        enableSorting: false,
        cell: ({ row }) =>
          formatDate(row.original.assessmentDate, i18n.language),
      },
      {
        accessorKey: "assessmentType",
        header: t("records.assessmentType"),
        enableSorting: false,
        cell: ({ row }) => (
          <Badge variant="secondary">
            {t(`records.assessmentTypes.${row.original.assessmentType}`)}
          </Badge>
        ),
      },
      {
        accessorKey: "studentId",
        header: t("records.studentReferenceLabel"),
        enableSorting: false,
        cell: ({ row }) => shortId(row.original.studentId),
      },
      {
        id: "archived",
        header: t("records.recordStatus"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.archivedAt ? (
            <Badge variant="secondary">{t("status.archived")}</Badge>
          ) : (
            <Badge variant="outline">{t("status.active")}</Badge>
          ),
      },
    ],
    [i18n.language, t],
  )
  useEffect(() => {
    const totalPages = result.data?.totalPages
    if (totalPages == null) return
    // Keep controlled server pagination valid when an archived record shrinks the result.
    // eslint-disable-next-line react-hooks/set-state-in-effect -- reconcile the controlled index after server totals change
    if (page > Math.max(0, totalPages - 1)) setPage(Math.max(0, totalPages - 1))
  }, [page, result.data?.totalPages])

  const onForbidden = useCallback(() => {
    queryClient.removeQueries({ queryKey: assessmentKeys.all })
    queryClient.removeQueries({ queryKey: sessionKeys.all })
    queryClient.removeQueries({ queryKey: studentKeys.all })
    navigate("/forbidden", { replace: true })
  }, [navigate, queryClient])

  return (
    <PageContainer>
      <PageHeader
        title={t("records.assessmentsTitle")}
        description={t("records.assessmentsDescription")}
        actions={
          <Button onClick={() => setEditor("new")}>
            {t("records.newAssessment")}
          </Button>
        }
      />
      <section
        aria-label={t("records.filters")}
        className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-5"
      >
        <AuthorizedStudentPicker
          selected={student}
          onChange={(items) => {
            setStudent(items)
            setPage(0)
          }}
          id="assessment-student-filter"
        />
        <div className="space-y-1.5">
          <Label htmlFor="assessment-type-filter">
            {t("records.assessmentType")}
          </Label>
          <select
            id="assessment-type-filter"
            className={selectClass}
            value={type}
            onChange={(event) => {
              setType(event.target.value as AssessmentType | "")
              setPage(0)
            }}
          >
            <option value="">{t("records.allAssessmentTypes")}</option>
            {assessmentTypes.map((item) => (
              <option key={item} value={item}>
                {t(`records.assessmentTypes.${item}`)}
              </option>
            ))}
          </select>
        </div>
        <DateFilter
          id="assessment-from"
          label={t("records.fromDate")}
          value={fromDate}
          onChange={(value) => {
            setFromDate(value)
            setPage(0)
          }}
        />
        <DateFilter
          id="assessment-to"
          label={t("records.toDate")}
          value={toDate}
          onChange={(value) => {
            setToDate(value)
            setPage(0)
          }}
        />
        <label className="flex items-center gap-2 self-end pb-2 text-sm">
          <input
            type="checkbox"
            checked={includeArchived}
            onChange={(event) => {
              setIncludeArchived(event.target.checked)
              setPage(0)
            }}
          />
          {t("records.includeArchived")}
        </label>
      </section>
      {fromDate && toDate && fromDate > toDate && (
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
          pagination={{ pageIndex: page, pageSize } satisfies PaginationState}
          onPaginationChange={(next) => {
            setPage(next.pageIndex)
            setPageSize(next.pageSize)
          }}
          sorting={[]}
          onSortingChange={() => undefined}
          columnFilters={[]}
          onColumnFiltersChange={() => undefined}
          loading={result.isPending || result.isFetching}
          hasNextPage={
            result.data?.number != null && result.data.totalPages != null
              ? result.data.number + 1 < result.data.totalPages
              : false
          }
          emptyTitle={t("records.noAssessments")}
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
                      title={t("records.archiveAssessmentTitle")}
                      description={t("records.archiveAssessmentDescription")}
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
      <AssessmentDetailDialog
        assessmentId={selectedId}
        onClose={() => setSelectedId(undefined)}
      />
      <Dialog open={Boolean(editor)} onOpenChange={() => undefined}>
        <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
          <DialogHeader>
            <DialogTitle>
              {editor === "new"
                ? t("records.newAssessment")
                : t("records.editAssessment")}
            </DialogTitle>
            <DialogDescription>
              {t("records.assessmentConfidentiality")}
            </DialogDescription>
          </DialogHeader>
          {editor && (
            <AssessmentEditor
              key={editor === "new" ? "new" : editor.id}
              assessment={editor === "new" ? undefined : editor}
              onClose={() => setEditor(undefined)}
              onForbidden={onForbidden}
            />
          )}
        </DialogContent>
      </Dialog>
    </PageContainer>
  )
}

export function AssessmentDetailDialog({
  assessmentId,
  onClose,
}: {
  assessmentId?: string
  onClose: () => void
}) {
  const { t, i18n } = useTranslation("common")
  const detail = useAssessment(assessmentId)
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  useEffect(() => {
    if (
      !(detail.error instanceof ApiError) ||
      detail.error.kind !== "forbidden"
    )
      return
    queryClient.removeQueries({ queryKey: assessmentKeys.all })
    queryClient.removeQueries({ queryKey: sessionKeys.all })
    queryClient.removeQueries({ queryKey: studentKeys.all })
    navigate("/forbidden", { replace: true })
  }, [detail.error, navigate, queryClient])
  return (
    <Dialog
      open={Boolean(assessmentId)}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{t("records.assessmentDetail")}</DialogTitle>
          <DialogDescription>
            {t("records.assessmentConfidentiality")}
          </DialogDescription>
        </DialogHeader>
        {(detail.isPending || detail.isFetching) && <LoadingState />}
        {detail.isError && (
          <ErrorState title={t("records.detailUnavailable")} />
        )}
        {detail.data && !detail.isError && !detail.isFetching && (
          <div className="space-y-4">
            <p>
              {t(`records.assessmentTypes.${detail.data.assessmentType}`)} ·{" "}
              {formatDate(detail.data.assessmentDate, i18n.language)}
            </p>
            <ConfidentialField
              label={t("records.resultsRequired")}
              value={detail.data.results}
            />
            <ConfidentialField
              label={t("records.professionalObservations")}
              value={detail.data.professionalObservations}
            />
            <ConfidentialField
              label={t("records.recommendations")}
              value={detail.data.recommendations}
            />
            {detail.data.previousAssessmentId && (
              <p className="text-sm">
                {t("records.previousAssessment")}:{" "}
                {shortId(detail.data.previousAssessmentId)}
              </p>
            )}
            {detail.data.nextAssessmentDate && (
              <p className="text-sm">
                {t("records.nextAssessmentDate")}:{" "}
                {formatDate(detail.data.nextAssessmentDate, i18n.language)}
              </p>
            )}
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}

function ConfidentialField({
  label,
  value,
}: {
  label: string
  value?: string
}) {
  return (
    <section className="space-y-1">
      <h3 className="font-medium">{label}</h3>
      <p className="bg-muted/40 rounded-md p-3 text-sm whitespace-pre-wrap">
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
  useEffect(() => {
    if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
  }, [error, onForbidden])
  const { t } = useTranslation("common")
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

function shortId(id?: string) {
  return id ? id.slice(0, 8) : "—"
}

const selectClass =
  "border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
