import { useQueryClient } from "@tanstack/react-query"
import type { ColumnDef, PaginationState } from "@tanstack/react-table"
import { useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import { PermissionGuard } from "@/features/auth/RouteGuards"
import { stageDossierStudent } from "@/features/dossier/dossierNavigation"
import {
  type Student,
  type StudentStatus,
} from "@/features/students/studentApi"
import { StudentEditor } from "@/features/students/StudentEditor"
import {
  studentKeys,
  useArchiveStudentMutation,
  useStudent,
  useStudentClasses,
  useStudents,
} from "@/features/students/studentQueries"
import {
  StudentAssessmentHistory,
  StudentSessionHistory,
} from "@/features/students/StudentRecordHistoryTabs"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
import { formatStudentName } from "@/shared/lib/personName"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Checkbox } from "@/shared/ui/checkbox"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs"

const defaultPageSize = 25
export function StudentManagementPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const statuses: StudentStatus[] =
    user?.role === "PSYCHOLOGIST" ? ["CES", "AT_RISK", "NORMAL"] : ["CES"]
  const [search, setSearch] = useState("")
  const [query, setQuery] = useState("")
  const [status, setStatus] = useState<StudentStatus | "">("")
  const [classId, setClassId] = useState("")
  const [includeArchived, setIncludeArchived] = useState(false)
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(defaultPageSize)
  const [selectedId, setSelectedId] = useState<string>()
  const [editor, setEditor] = useState<Student | "new">()
  const [archiveError, setArchiveError] = useState<string>()
  const result = useStudents({
    query: query || undefined,
    status: status || undefined,
    classId: classId || undefined,
    includeArchived,
    page,
    size: pageSize,
  })
  const classResult = useStudentClasses()
  const classes =
    classResult.data?.pages.flatMap((item) => item.content ?? []) ?? []
  const archive = useArchiveStudentMutation()
  const client = useQueryClient()
  const navigate = useNavigate()

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setQuery(search.trim())
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [search])

  useEffect(() => {
    const totalPages = result.data?.totalPages
    if (totalPages == null) return
    const lastPage = Math.max(0, totalPages - 1)
    // Server mutations can shrink the result set below the controlled page index.
    // eslint-disable-next-line react-hooks/set-state-in-effect -- reconcile controlled page when server total shrinks
    if (page > lastPage) setPage(lastPage)
  }, [page, result.data?.totalPages])

  const columns = useMemo<ColumnDef<Student>[]>(
    () => [
      {
        accessorKey: "registrationCode",
        header: t("students.registrationCode"),
        enableSorting: false,
      },
      {
        id: "studentName",
        header: t("students.name"),
        enableSorting: false,
        cell: ({ row }) =>
          formatStudentName(row.original.lastName, row.original.firstName),
      },
      {
        accessorKey: "dateOfBirth",
        header: t("students.dateOfBirth"),
        enableSorting: false,
        cell: ({ row }) => formatDate(row.original.dateOfBirth, i18n.language),
      },
      {
        id: "schoolClass",
        header: t("students.schoolClass"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.schoolClassName ?? t("students.noSchoolClass"),
      },
      {
        accessorKey: "status",
        header: t("students.status"),
        enableSorting: false,
        cell: ({ row }) => <StudentStatusBadge status={row.original.status} />,
      },
      {
        accessorKey: "archivedAt",
        header: t("students.recordStatus"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.archivedAt ? (
            <Badge variant="secondary">{t("students.archived")}</Badge>
          ) : (
            <Badge variant="outline">{t("students.active")}</Badge>
          ),
      },
    ],
    [i18n.language, t],
  )

  const students = result.data?.content ?? []
  const rowCount = result.data?.totalElements ?? students.length
  const pagination: PaginationState = { pageIndex: page, pageSize }
  return (
    <PermissionGuard permission="professionalRecords">
      <PageContainer>
        <PageHeader
          title={t("students.title")}
          description={t("students.description")}
          actions={
            <Button onClick={() => setEditor("new")}>
              {t("students.create")}
            </Button>
          }
        />
        <section
          aria-label={t("students.filters")}
          className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-4"
        >
          <div className="space-y-1.5">
            <Label htmlFor="student-search">{t("students.search")}</Label>
            <Input
              id="student-search"
              maxLength={100}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder={t("students.searchHint")}
              autoComplete="off"
            />
          </div>
          <div className="space-y-1.5">
            <Label htmlFor="student-status-filter">
              {t("students.status")}
            </Label>
            <select
              id="student-status-filter"
              className={selectClass}
              value={user?.role === "PSYCHOLOGIST" ? status : "CES"}
              onChange={(event) => {
                setStatus(event.target.value as StudentStatus | "")
                setPage(0)
              }}
            >
              {user?.role === "PSYCHOLOGIST" && (
                <option value="">{t("students.allStatuses")}</option>
              )}
              {statuses.map((item) => (
                <option key={item} value={item}>
                  {t(`students.statuses.${item}`)}
                </option>
              ))}
            </select>
          </div>
          <div className="space-y-1.5">
            <Label htmlFor="student-class-filter">
              {t("students.schoolClass")}
            </Label>
            <select
              id="student-class-filter"
              className={selectClass}
              value={classId}
              onChange={(event) => {
                setClassId(event.target.value)
                setPage(0)
              }}
            >
              <option value="">{t("students.allClasses")}</option>
              {classes.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name} · {item.academicYear}
                </option>
              ))}
            </select>
            {classResult.hasNextPage && (
              <Button
                size="sm"
                variant="link"
                disabled={classResult.isFetchingNextPage}
                onClick={() => void classResult.fetchNextPage()}
              >
                {t("students.loadMoreClasses")}
              </Button>
            )}
            {classResult.isError && (
              <div role="alert" className="text-destructive text-sm">
                <p>{t("students.classesError")}</p>
                <Button
                  size="sm"
                  variant="link"
                  onClick={() => void classResult.refetch()}
                >
                  {t("actions.retry")}
                </Button>
              </div>
            )}
          </div>
          <div className="flex items-end gap-2 pb-2">
            <Checkbox
              id="include-archived"
              checked={includeArchived}
              onCheckedChange={(checked) => {
                setIncludeArchived(checked === true)
                setPage(0)
              }}
            />
            <Label htmlFor="include-archived">
              {t("students.includeArchived")}
            </Label>
          </div>
        </section>
        <p className="text-muted-foreground mb-3 text-sm" aria-live="polite">
          {t("students.serverOrdering")}
        </p>
        {archiveError && (
          <p role="alert" className="text-destructive mb-3 text-sm">
            {archiveError}
          </p>
        )}
        {result.isError ? (
          <StudentQueryError
            error={result.error}
            onRetry={() => void result.refetch()}
          />
        ) : (
          <DataTable
            columns={columns}
            data={students}
            rowCount={rowCount}
            pagination={pagination}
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
              result.data?.number != null &&
              result.data.totalPages != null &&
              result.data.number + 1 < result.data.totalPages
            }
            emptyTitle={
              query || status || classId
                ? t("students.noFilterResults")
                : includeArchived
                  ? t("students.noStudents")
                  : user?.role === "PSYCHOLOGIST"
                    ? t("students.noStudents")
                    : t("students.noAssignedStudents")
            }
            renderRowActions={(row) => (
              <div className="flex flex-wrap gap-2">
                {row.original.assignedToCurrentUser !== false && (
                  <>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setSelectedId(row.original.id)}
                    >
                      {t("students.details")}
                    </Button>
                    {!row.original.archivedAt && (
                      <>
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setEditor(row.original)}
                        >
                          {t("students.edit")}
                        </Button>
                        <ConfirmationDialog
                          trigger={
                            <Button variant="destructive" size="sm">
                              {t("students.archive")}
                            </Button>
                          }
                          title={t("students.archiveTitle")}
                          description={t("students.archiveDescription")}
                          destructive
                          onConfirm={() => {
                            setArchiveError(undefined)
                            if (!row.original.id) return
                            archive.mutate(row.original.id, {
                              onError: (error) => {
                                if (
                                  error instanceof ApiError &&
                                  error.kind === "forbidden"
                                ) {
                                  void client.removeQueries({
                                    queryKey: studentKeys.all,
                                  })
                                  navigate("/forbidden", { replace: true })
                                } else if (
                                  error instanceof ApiError &&
                                  error.kind === "conflict"
                                ) {
                                  setArchiveError(t("students.conflictError"))
                                } else {
                                  setArchiveError(t("students.archiveError"))
                                }
                              },
                            })
                          }}
                        />
                      </>
                    )}
                  </>
                )}
              </div>
            )}
          />
        )}
        <StudentDetailDialog
          studentId={selectedId}
          onClose={() => setSelectedId(undefined)}
          onViewDossier={(studentId) => {
            setSelectedId(undefined)
            stageDossierStudent(studentId)
            navigate("/dossier")
          }}
          onEdit={(student) => {
            setSelectedId(undefined)
            setEditor(student)
          }}
        />
        <Dialog open={Boolean(editor)} onOpenChange={() => undefined}>
          <DialogContent
            className="max-h-[90vh] overflow-y-auto"
            showCloseButton={false}
          >
            <DialogHeader>
              <DialogTitle>
                {editor === "new" ? t("students.create") : t("students.edit")}
              </DialogTitle>
              <DialogDescription>
                {t("students.formDescription")}
              </DialogDescription>
            </DialogHeader>
            {editor && (
              <StudentEditor
                key={editor === "new" ? "new" : editor.id}
                student={editor === "new" ? undefined : editor}
                classes={classes}
                hasMoreClasses={Boolean(classResult.hasNextPage)}
                loadingMoreClasses={classResult.isFetchingNextPage}
                onLoadMoreClasses={() => void classResult.fetchNextPage()}
                onClose={() => setEditor(undefined)}
              />
            )}
          </DialogContent>
        </Dialog>
      </PageContainer>
    </PermissionGuard>
  )
}

function StudentDetailDialog({
  studentId,
  onClose,
  onViewDossier,
  onEdit,
}: {
  studentId?: string
  onClose: () => void
  onViewDossier: (studentId: string) => void
  onEdit: (student: Student) => void
}) {
  const { t, i18n } = useTranslation("common")
  const detail = useStudent(studentId)
  const client = useQueryClient()
  useEffect(() => {
    if (!(detail.error instanceof ApiError) || detail.error.kind !== "notFound")
      return
    void client.removeQueries({ queryKey: studentKeys.detail(studentId ?? "") })
  }, [client, detail.error, studentId])
  return (
    <Dialog
      open={Boolean(studentId)}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{t("students.detailTitle")}</DialogTitle>
          <DialogDescription>{t("students.detailPrivacy")}</DialogDescription>
        </DialogHeader>
        {(detail.isPending || detail.isFetching) && <LoadingState />}
        {detail.isError && (
          <StudentQueryError
            error={detail.error}
            onRetry={() => void detail.refetch()}
          />
        )}
        {detail.data && !detail.isError && !detail.isFetching && (
          <Tabs defaultValue="general" className="min-w-0">
            <TabsList className="grid h-auto w-full grid-cols-3">
              <TabsTrigger value="general">{t("students.general")}</TabsTrigger>
              <TabsTrigger value="assessments">
                {t("records.assessmentHistory")}
              </TabsTrigger>
              <TabsTrigger value="sessions">
                {t("records.sessionHistory")}
              </TabsTrigger>
            </TabsList>
            <TabsContent value="general" className="space-y-3 pt-4 text-sm">
              <Detail
                label={t("students.registrationCode")}
                value={detail.data.registrationCode}
              />
              <Detail
                label={t("students.firstName")}
                value={detail.data.firstName}
              />
              <Detail
                label={t("students.lastName")}
                value={detail.data.lastName}
              />
              <Detail
                label={t("students.dateOfBirth")}
                value={formatDate(detail.data.dateOfBirth, i18n.language)}
              />
              <div className="flex items-center justify-between gap-3">
                <span className="text-muted-foreground">
                  {t("students.status")}
                </span>
                <StudentStatusBadge status={detail.data.status} />
              </div>
              <Detail
                label={t("students.schoolClass")}
                value={
                  detail.data.schoolClassName
                    ? `${detail.data.schoolClassName} · ${detail.data.academicYear ?? ""}`
                    : t("students.noSchoolClass")
                }
              />
              {detail.data.archivedAt && (
                <Detail
                  label={t("students.archivedAt")}
                  value={formatTimestamp(detail.data.archivedAt, i18n.language)}
                />
              )}
              {!detail.data.archivedAt && (
                <Button
                  onClick={() => {
                    if (detail.data) onEdit(detail.data)
                  }}
                >
                  {t("students.edit")}
                </Button>
              )}
              {detail.data.id && !detail.data.archivedAt && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => {
                    if (detail.data?.id) onViewDossier(detail.data.id)
                  }}
                >
                  {t("dossier.open")}
                </Button>
              )}
            </TabsContent>
            <TabsContent value="assessments" className="pt-4">
              <StudentAssessmentHistory studentId={detail.data.id ?? ""} />
            </TabsContent>
            <TabsContent value="sessions" className="pt-4">
              <StudentSessionHistory studentId={detail.data.id ?? ""} />
            </TabsContent>
          </Tabs>
        )}
      </DialogContent>
    </Dialog>
  )
}

function StudentStatusBadge({ status }: { status?: StudentStatus }) {
  const { t } = useTranslation("common")
  const variant = status === "NORMAL" ? "outline" : "secondary"
  return (
    <Badge variant={variant}>
      {status ? t(`students.statuses.${status}`) : t("students.statusUnknown")}
    </Badge>
  )
}

function StudentQueryError({
  error,
  onRetry,
}: {
  error: unknown
  onRetry: () => void
}) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  useEffect(() => {
    if (!(error instanceof ApiError)) return
    if (error.kind === "forbidden") {
      void client.removeQueries({ queryKey: studentKeys.all })
      navigate("/forbidden", { replace: true })
    }
  }, [client, error, navigate])
  if (error instanceof ApiError && error.kind === "notFound") {
    return (
      <ErrorState
        title={t("students.unavailableTitle")}
        description={t("students.unavailableDescription")}
      />
    )
  }
  if (error instanceof ApiError && error.kind === "forbidden") {
    return (
      <ErrorState
        title={t("states.forbiddenTitle")}
        description={t("states.forbiddenDescription")}
      />
    )
  }
  return <ErrorState description={t("students.loadError")} onRetry={onRetry} />
}

function Detail({ label, value }: { label: string; value?: string }) {
  return (
    <div className="flex flex-wrap justify-between gap-2">
      <span className="text-muted-foreground">{label}</span>
      <span>{value || "—"}</span>
    </div>
  )
}

function formatDate(value: string | undefined, locale: string) {
  if (!value) return "—"
  const parsed = new Date(`${value}T12:00:00`)
  return Number.isNaN(parsed.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale).format(parsed)
}

function formatTimestamp(value: string, locale: string) {
  return formatDateTime(value, locale) ?? "—"
}

const selectClass =
  "border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
