import { useQueryClient } from "@tanstack/react-query"
import type { ColumnDef, PaginationState } from "@tanstack/react-table"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import type {
  EducationPlan,
  EducationPlanListParams,
  EducationPlanStatus,
} from "@/features/education-plans/educationPlanApi"
import { EducationPlanEditor } from "@/features/education-plans/EducationPlanEditor"
import {
  educationPlanKeys,
  useEducationPlan,
  useEducationPlanObjectives,
  useEducationPlans,
  usePlanTransitionMutation,
} from "@/features/education-plans/educationPlanQueries"
import { PlanObjectiveTree } from "@/features/education-plans/PlanObjectiveTree"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { ApiError } from "@/shared/api/normalizeApiError"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/shared/ui/alert-dialog"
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

const statuses: EducationPlanStatus[] = [
  "DRAFT",
  "PENDING_APPROVAL",
  "ACTIVE",
  "COMPLETED",
  "ARCHIVED",
]

export function EducationPlansPage() {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [selectedStudent, setSelectedStudent] = useState<StudentOption[]>([])
  const [academicYear, setAcademicYear] = useState("")
  const [status, setStatus] = useState<EducationPlanStatus | "">("")
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(25)
  const [selectedId, setSelectedId] = useState<string>()
  const [editor, setEditor] = useState<EducationPlan | "new">()
  const academicYearValid =
    !academicYear ||
    (/^\d{4}-\d{4}$/.test(academicYear) &&
      Number(academicYear.slice(5)) === Number(academicYear.slice(0, 4)) + 1)
  const params: EducationPlanListParams = {
    studentId: selectedStudent[0]?.id,
    academicYear: academicYear || undefined,
    status: status || undefined,
    page,
    size: pageSize,
  }
  const list = useEducationPlans(params, academicYearValid)
  const plans = list.data?.content ?? []
  const selectedPlan = useEducationPlan(selectedId)
  const objectiveQuery = useEducationPlanObjectives(
    selectedId,
    Boolean(selectedPlan.data),
  )
  const onForbidden = useCallback(() => {
    queryClient.removeQueries({ queryKey: educationPlanKeys.all })
    navigate("/forbidden", { replace: true })
  }, [navigate, queryClient])
  const onNotFound = useCallback(() => {
    queryClient.removeQueries({ queryKey: educationPlanKeys.all })
    navigate("/not-found", { replace: true })
  }, [navigate, queryClient])

  useEffect(() => {
    const totalPages = list.data?.totalPages
    if (totalPages == null) return
    // Reconcile a controlled server page when a filter reduces the available range.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (page > Math.max(0, totalPages - 1)) setPage(Math.max(0, totalPages - 1))
  }, [list.data?.totalPages, page])

  useEffect(() => {
    const selectedResourceNotFound =
      (selectedPlan.error instanceof ApiError &&
        selectedPlan.error.kind === "notFound") ||
      (objectiveQuery.error instanceof ApiError &&
        objectiveQuery.error.kind === "notFound")
    if (selectedResourceNotFound) {
      onNotFound()
    } else if (
      (list.error instanceof ApiError && list.error.kind === "forbidden") ||
      (selectedPlan.error instanceof ApiError &&
        selectedPlan.error.kind === "forbidden") ||
      (objectiveQuery.error instanceof ApiError &&
        objectiveQuery.error.kind === "forbidden")
    ) {
      onForbidden()
    }
  }, [
    list.error,
    selectedPlan.error,
    objectiveQuery.error,
    onForbidden,
    onNotFound,
  ])

  const columns = useMemo<ColumnDef<EducationPlan>[]>(
    () => [
      {
        accessorKey: "title",
        header: t("educationPlans.title"),
        enableSorting: false,
        cell: ({ row }) => (
          <span className="font-medium">{row.original.title}</span>
        ),
      },
      {
        accessorKey: "planType",
        header: t("educationPlans.type"),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.planType
            ? t(`educationPlans.types.${row.original.planType}`)
            : t("educationPlans.valueUnavailable"),
      },
      {
        accessorKey: "academicYear",
        header: t("educationPlans.academicYear"),
        enableSorting: false,
      },
      {
        accessorKey: "status",
        header: t("educationPlans.status"),
        enableSorting: false,
        cell: ({ row }) => <PlanStatusBadge status={row.original.status} />,
      },
    ],
    [t],
  )

  if (selectedId) {
    if (
      selectedPlan.error instanceof ApiError &&
      (selectedPlan.error.kind === "forbidden" ||
        selectedPlan.error.kind === "notFound")
    ) {
      return null
    }
    if (
      objectiveQuery.error instanceof ApiError &&
      (objectiveQuery.error.kind === "forbidden" ||
        objectiveQuery.error.kind === "notFound")
    ) {
      return null
    }
    if (selectedPlan.isError) {
      return (
        <PageContainer>
          <PageHeader
            title={t("educationPlans.titlePage")}
            actions={
              <Button
                variant="outline"
                onClick={() => setSelectedId(undefined)}
              >
                {t("actions.back")}
              </Button>
            }
          />
          {selectedPlan.error instanceof ApiError &&
          selectedPlan.error.kind === "notFound" ? (
            <p role="status" className="text-muted-foreground">
              {t("educationPlans.notFound")}
            </p>
          ) : (
            <ErrorState
              description={t("educationPlans.loadError")}
              onRetry={() => void selectedPlan.refetch()}
            />
          )}
        </PageContainer>
      )
    }
    if (
      selectedPlan.isPending ||
      selectedPlan.isFetching ||
      !selectedPlan.data ||
      objectiveQuery.isPending ||
      objectiveQuery.isFetching
    ) {
      return (
        <PageContainer>
          <LoadingState />
        </PageContainer>
      )
    }
    if (objectiveQuery.isError) {
      return (
        <PageContainer>
          <PageHeader
            title={selectedPlan.data.title ?? t("educationPlans.titlePage")}
            actions={
              <Button
                variant="outline"
                onClick={() => setSelectedId(undefined)}
              >
                {t("actions.back")}
              </Button>
            }
          />
          <ErrorState
            description={t("educationPlans.objectivesLoadError")}
            onRetry={() => void objectiveQuery.refetch()}
          />
        </PageContainer>
      )
    }
    return (
      <EducationPlanDetail
        plan={selectedPlan.data}
        objectives={objectiveQuery.data ?? []}
        userId={user?.id}
        onBack={() => setSelectedId(undefined)}
        onForbidden={onForbidden}
        onNotFound={onNotFound}
      />
    )
  }

  if (list.error instanceof ApiError && list.error.kind === "forbidden") {
    return null
  }

  return (
    <PageContainer>
      <PageHeader
        title={t("educationPlans.titlePage")}
        description={t("educationPlans.pageDescription")}
        actions={
          <Button onClick={() => setEditor("new")}>
            {t("educationPlans.createPlan")}
          </Button>
        }
      />
      <section
        aria-label={t("educationPlans.filters")}
        className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-3"
      >
        <AuthorizedStudentPicker
          selected={selectedStudent}
          onForbidden={onForbidden}
          onChange={(items) => {
            setSelectedStudent(items)
            setPage(0)
          }}
          id="education-plan-filter-student"
        />
        <div className="space-y-1.5">
          <Label htmlFor="education-plan-year-filter">
            {t("educationPlans.academicYear")}
          </Label>
          <Input
            id="education-plan-year-filter"
            value={academicYear}
            maxLength={9}
            placeholder="2026-2027"
            onChange={(event) => {
              setAcademicYear(event.target.value)
              setPage(0)
            }}
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="education-plan-status-filter">
            {t("educationPlans.status")}
          </Label>
          <select
            id="education-plan-status-filter"
            className={selectClass}
            value={status}
            onChange={(event) => {
              setStatus(event.target.value as EducationPlanStatus | "")
              setPage(0)
            }}
          >
            <option value="">{t("educationPlans.allStatuses")}</option>
            {statuses.map((item) => (
              <option key={item} value={item}>
                {t(`educationPlans.statuses.${item}`)}
              </option>
            ))}
          </select>
        </div>
      </section>
      {!academicYearValid && (
        <p role="alert" className="text-destructive mb-3 text-sm">
          {t("educationPlans.academicYearFormat")}
        </p>
      )}
      {!academicYearValid ? (
        <p role="status" className="text-muted-foreground">
          {t("educationPlans.academicYearFormat")}
        </p>
      ) : list.isError ? (
        <ErrorState
          description={t("educationPlans.loadError")}
          onRetry={() => void list.refetch()}
        />
      ) : (
        <DataTable
          columns={columns}
          data={plans}
          rowCount={list.data?.totalElements ?? plans.length}
          pagination={{ pageIndex: page, pageSize } satisfies PaginationState}
          onPaginationChange={(next) => {
            setPage(next.pageIndex)
            setPageSize(next.pageSize)
          }}
          sorting={[]}
          onSortingChange={() => undefined}
          columnFilters={[]}
          onColumnFiltersChange={() => undefined}
          loading={list.isPending || list.isFetching}
          hasNextPage={
            list.data?.number != null && list.data.totalPages != null
              ? list.data.number + 1 < list.data.totalPages
              : false
          }
          emptyTitle={t("educationPlans.noPlans")}
          emptyDescription={t("educationPlans.noPlansDescription")}
          renderRowActions={(row) => (
            <Button
              size="sm"
              variant="outline"
              onClick={() => setSelectedId(row.original.id)}
              disabled={!row.original.id}
            >
              {t("actions.details")}
            </Button>
          )}
        />
      )}
      <Dialog
        open={Boolean(editor)}
        onOpenChange={(open) => !open && setEditor(undefined)}
      >
        <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-2xl">
          <DialogHeader>
            <DialogTitle>
              {editor === "new"
                ? t("educationPlans.createPlan")
                : t("educationPlans.editPlan")}
            </DialogTitle>
            <DialogDescription>
              {t("educationPlans.formDescription")}
            </DialogDescription>
          </DialogHeader>
          {editor && (
            <EducationPlanEditor
              plan={editor === "new" ? undefined : editor}
              onClose={() => setEditor(undefined)}
              onForbidden={onForbidden}
              onNotFound={onNotFound}
            />
          )}
        </DialogContent>
      </Dialog>
    </PageContainer>
  )
}

function EducationPlanDetail({
  plan,
  objectives,
  userId,
  onBack,
  onForbidden,
  onNotFound,
}: {
  plan: EducationPlan
  objectives: NonNullable<ReturnType<typeof useEducationPlanObjectives>["data"]>
  userId?: string
  onBack: () => void
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t, i18n } = useTranslation("common")
  const transition = usePlanTransitionMutation()
  const [pendingAction, setPendingAction] = useState<
    "SUBMIT_FOR_APPROVAL" | "COMPLETE" | "ARCHIVE" | undefined
  >()
  const [transitionError, setTransitionError] = useState<string>()
  const [editOpen, setEditOpen] = useState(false)
  const owner = Boolean(userId && plan.responsibleSpecialistId === userId)
  const canEdit = owner && plan.status === "DRAFT"
  const canRecordProgress = owner && plan.status === "ACTIVE"
  const actions = transitionActions(plan.status, owner)
  const title = plan.title ?? t("educationPlans.titlePage")

  async function runTransition() {
    if (!pendingAction || !plan.id || plan.version == null) return
    setTransitionError(undefined)
    try {
      await transition.mutateAsync({
        id: plan.id,
        input: { action: pendingAction, version: plan.version },
      })
      setPendingAction(undefined)
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") {
        if (error.code === "PLAN_APPROVAL_POLICY_UNCONFIGURED") {
          setTransitionError(t("educationPlans.approvalPolicyBlocked"))
        } else {
          onForbidden()
        }
      } else if (error instanceof ApiError && error.kind === "notFound") {
        onNotFound()
      } else if (error instanceof ApiError && error.kind === "conflict") {
        if (error.code === "CONCURRENT_UPDATE") {
          setTransitionError(t("educationPlans.transitionStaleVersion"))
        } else {
          setTransitionError(t("educationPlans.transitionStateConflict"))
        }
      } else {
        setTransitionError(t("educationPlans.transitionError"))
      }
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title={title}
        description={t("educationPlans.planDetails")}
        actions={
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" onClick={onBack}>
              {t("actions.back")}
            </Button>
            {canEdit && (
              <Button variant="outline" onClick={() => setEditOpen(true)}>
                {t("actions.edit")}
              </Button>
            )}
            {actions.map((action) => (
              <Button
                key={action}
                disabled={plan.version == null}
                variant={action === "ARCHIVE" ? "outline" : "default"}
                onClick={() => setPendingAction(action)}
              >
                {t(`educationPlans.actions.${action}`)}
              </Button>
            ))}
          </div>
        }
      />
      <section
        aria-label={t("educationPlans.lifecycle")}
        className="mb-6 rounded-lg border p-4"
      >
        <div className="flex flex-wrap items-center gap-3">
          <PlanStatusBadge status={plan.status} />
          <span className="text-sm">
            {t("educationPlans.academicYear")}: {plan.academicYear}
          </span>
          <span className="text-sm">
            {formatDate(plan.startDate, i18n.language)} –{" "}
            {formatDate(plan.endDate, i18n.language)}
          </span>
          <span className="text-muted-foreground text-xs">
            {t("educationPlans.version", { version: plan.version ?? "—" })}
          </span>
        </div>
        <p className="text-muted-foreground mt-3 text-sm">
          {t(
            `educationPlans.types.${plan.planType ?? "INDIVIDUAL_EDUCATIONAL"}`,
          )}
        </p>
        {plan.description && (
          <p className="mt-3 text-sm break-words whitespace-pre-wrap">
            {plan.description}
          </p>
        )}
        {plan.status === "PENDING_APPROVAL" && (
          <p
            className="bg-warning/15 mt-4 rounded-md p-3 text-sm"
            role="status"
          >
            {t("educationPlans.pendingPolicyNote")}
          </p>
        )}
      </section>
      <PlanObjectiveTree
        plan={plan}
        objectives={objectives}
        canEdit={canEdit}
        canRecordProgress={canRecordProgress}
        onForbidden={onForbidden}
        onNotFound={onNotFound}
      />
      <AlertDialog
        open={Boolean(pendingAction)}
        onOpenChange={(open) => !open && setPendingAction(undefined)}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              {pendingAction &&
                t(`educationPlans.confirm.${pendingAction}.title`)}
            </AlertDialogTitle>
            <AlertDialogDescription>
              {pendingAction &&
                t(`educationPlans.confirm.${pendingAction}.description`)}
            </AlertDialogDescription>
            {transitionError && (
              <p role="alert" className="text-destructive text-sm">
                {transitionError}
              </p>
            )}
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={transition.isPending}>
              {t("actions.cancel")}
            </AlertDialogCancel>
            <AlertDialogAction
              disabled={transition.isPending}
              onClick={(event) => {
                event.preventDefault()
                void runTransition()
              }}
            >
              {transition.isPending
                ? t("states.loading")
                : t("actions.confirm")}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
      <Dialog open={editOpen} onOpenChange={setEditOpen}>
        <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-2xl">
          <DialogHeader>
            <DialogTitle>{t("educationPlans.editPlan")}</DialogTitle>
            <DialogDescription>
              {t("educationPlans.formDescription")}
            </DialogDescription>
          </DialogHeader>
          <EducationPlanEditor
            plan={plan}
            onClose={() => setEditOpen(false)}
            onForbidden={onForbidden}
            onNotFound={onNotFound}
          />
        </DialogContent>
      </Dialog>
    </PageContainer>
  )
}

function transitionActions(
  status: EducationPlan["status"],
  owner: boolean,
): Array<"SUBMIT_FOR_APPROVAL" | "COMPLETE" | "ARCHIVE"> {
  if (!owner) return []
  if (status === "DRAFT") return ["SUBMIT_FOR_APPROVAL"]
  if (status === "ACTIVE") return ["COMPLETE"]
  if (status === "COMPLETED") return ["ARCHIVE"]
  // APPROVE and RETURN_FOR_REVISION fail closed with
  // PLAN_APPROVAL_POLICY_UNCONFIGURED; pending plans intentionally expose no such actions.
  return []
}

function PlanStatusBadge({ status }: { status: EducationPlan["status"] }) {
  const { t } = useTranslation("common")
  const variants = {
    DRAFT: "secondary",
    PENDING_APPROVAL: "warning",
    ACTIVE: "success",
    COMPLETED: "success",
    ARCHIVED: "secondary",
  } as const
  if (!status)
    return (
      <Badge variant="outline">{t("educationPlans.valueUnavailable")}</Badge>
    )
  return (
    <Badge
      variant={
        variants[status] === "warning" || variants[status] === "success"
          ? "outline"
          : "secondary"
      }
      className={
        variants[status] === "warning"
          ? "bg-warning text-warning-foreground border-transparent"
          : variants[status] === "success"
            ? "bg-success text-success-foreground border-transparent"
            : undefined
      }
      aria-label={`${t("educationPlans.status")}: ${t(`educationPlans.statuses.${status}`)}`}
    >
      {t(`educationPlans.statuses.${status}`)}
    </Badge>
  )
}

function formatDate(value: string | undefined, locale: string) {
  if (!value) return "—"
  const [year = 1970, month = 1, day = 1] = value.split("-").map(Number)
  return new Intl.DateTimeFormat(locale, {
    dateStyle: "medium",
    timeZone: "UTC",
  }).format(new Date(Date.UTC(year, month - 1, day)))
}

const selectClass =
  "border-input bg-background ring-offset-background focus-visible:ring-ring h-10 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-none"
