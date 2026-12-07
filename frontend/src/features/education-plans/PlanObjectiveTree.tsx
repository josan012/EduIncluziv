import { zodResolver } from "@hookform/resolvers/zod"
import {
  ChevronDown,
  ChevronRight,
  CirclePlus,
  History,
  PencilLine,
} from "lucide-react"
import { useEffect, useId, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type {
  EducationPlan,
  Objective,
  ObjectiveKind,
  ProgressEntry,
} from "@/features/education-plans/educationPlanApi"
import {
  useAddProgressMutation,
  useObjectiveProgress,
} from "@/features/education-plans/educationPlanQueries"
import { ObjectiveEditor } from "@/features/education-plans/ObjectiveEditor"
import { ApiError } from "@/shared/api/normalizeApiError"
import { FormField } from "@/shared/components/FormField"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Textarea } from "@/shared/ui/textarea"

const progressSchema = z.object({
  observedOn: z.string().date(),
  observation: z.string().trim().min(1).max(50_000),
  evidenceDescription: z.string().max(10_000).optional(),
})
type ProgressValues = z.infer<typeof progressSchema>

export function PlanObjectiveTree({
  plan,
  objectives,
  canEdit,
  canRecordProgress,
  onForbidden,
  onNotFound,
}: {
  plan: EducationPlan
  objectives: Objective[]
  canEdit: boolean
  canRecordProgress: boolean
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t } = useTranslation("common")
  const [editor, setEditor] = useState<
    | { kind?: ObjectiveKind; parentId?: string; objective?: Objective }
    | undefined
  >()

  return (
    <section aria-labelledby="plan-objectives-heading" className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="plan-objectives-heading" className="text-lg font-semibold">
          {t("educationPlans.objectives")}
        </h2>
        {canEdit && (
          <div className="flex flex-wrap gap-2">
            <Button
              variant="outline"
              onClick={() => setEditor({ kind: "GROUP" })}
            >
              <CirclePlus aria-hidden="true" />
              {t("educationPlans.addGroup")}
            </Button>
            <Button onClick={() => setEditor({ kind: "INDIVIDUAL" })}>
              <CirclePlus aria-hidden="true" />
              {t("educationPlans.addObjective")}
            </Button>
          </div>
        )}
      </div>
      {objectives.length === 0 ? (
        <p className="text-muted-foreground rounded-md border border-dashed p-6 text-sm">
          {t("educationPlans.noObjectives")}
        </p>
      ) : (
        <ul
          aria-label={t("educationPlans.objectiveHierarchy")}
          className="space-y-3"
        >
          {objectives.map((objective) => (
            <ObjectiveNode
              key={objective.id ?? `${objective.kind}-${objective.title}`}
              plan={plan}
              objective={objective}
              canEdit={canEdit}
              canRecordProgress={canRecordProgress}
              onAddChild={(parentId, kind) => setEditor({ parentId, kind })}
              onEdit={(item) =>
                setEditor({ kind: item.kind ?? "INDIVIDUAL", objective: item })
              }
              onForbidden={onForbidden}
              onNotFound={onNotFound}
            />
          ))}
        </ul>
      )}
      <Dialog
        open={Boolean(editor)}
        onOpenChange={(open) => !open && setEditor(undefined)}
      >
        <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-xl">
          <DialogHeader>
            <DialogTitle>
              {editor?.objective
                ? t("educationPlans.editObjective")
                : t("educationPlans.newObjective")}
            </DialogTitle>
            <DialogDescription>
              {t("educationPlans.objectiveFormDescription")}
            </DialogDescription>
          </DialogHeader>
          {editor && (
            <ObjectiveEditor
              planId={plan.id ?? ""}
              objective={editor.objective}
              parentId={editor.parentId}
              kind={editor.kind}
              onClose={() => setEditor(undefined)}
              onForbidden={onForbidden}
              onNotFound={onNotFound}
            />
          )}
        </DialogContent>
      </Dialog>
    </section>
  )
}

function ObjectiveNode({
  plan,
  objective,
  canEdit,
  canRecordProgress,
  onAddChild,
  onEdit,
  onForbidden,
  onNotFound,
}: {
  plan: EducationPlan
  objective: Objective
  canEdit: boolean
  canRecordProgress: boolean
  onAddChild: (parentId: string, kind?: ObjectiveKind) => void
  onEdit: (objective: Objective) => void
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t, i18n } = useTranslation("common")
  const [expanded, setExpanded] = useState(true)
  const [showHistory, setShowHistory] = useState(false)
  const [progressDialog, setProgressDialog] = useState(false)
  const childrenId = useId()
  const children = objective.children ?? []
  const objectiveId = objective.id
  const history = useObjectiveProgress(showHistory ? objectiveId : undefined)
  useEffect(() => {
    if (
      history.error instanceof ApiError &&
      history.error.kind === "forbidden"
    ) {
      onForbidden()
    } else if (
      history.error instanceof ApiError &&
      history.error.kind === "notFound"
    ) {
      onNotFound()
    }
  }, [history.error, onForbidden, onNotFound])
  const entries =
    history.data?.pages.flatMap((page) => page.content ?? []) ?? []
  const date = objective.dueDate
    ? formatDate(objective.dueDate, i18n.language)
    : undefined

  return (
    <li className="min-w-0 rounded-md border p-3 sm:p-4">
      <div className="flex min-w-0 flex-wrap items-start gap-2">
        {children.length > 0 ? (
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="size-8 shrink-0"
            aria-label={t(
              expanded
                ? "educationPlans.collapseGroup"
                : "educationPlans.expandGroup",
              {
                title: objective.title ?? "",
              },
            )}
            aria-expanded={expanded}
            aria-controls={childrenId}
            onClick={() => setExpanded((value) => !value)}
          >
            {expanded ? (
              <ChevronDown aria-hidden="true" />
            ) : (
              <ChevronRight aria-hidden="true" />
            )}
          </Button>
        ) : (
          <span className="size-8 shrink-0" aria-hidden="true" />
        )}
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <h3 className="font-medium break-words">{objective.title}</h3>
            <span className="bg-muted rounded px-2 py-0.5 text-xs">
              {t(
                `educationPlans.objectiveKinds.${objective.kind ?? "INDIVIDUAL"}`,
              )}
            </span>
            {date && (
              <span className="text-muted-foreground text-sm">
                {t("educationPlans.dueDateValue", { date })}
              </span>
            )}
          </div>
          {objective.description && (
            <p className="text-muted-foreground mt-2 text-sm break-words whitespace-pre-wrap">
              {objective.description}
            </p>
          )}
        </div>
        <div className="flex flex-wrap gap-1">
          {canEdit && objective.id && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => onEdit(objective)}
            >
              <PencilLine aria-hidden="true" />
              {t("actions.edit")}
            </Button>
          )}
          {canEdit && objective.id && objective.kind === "GROUP" && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => onAddChild(objective.id!)}
            >
              <CirclePlus aria-hidden="true" />
              {t("educationPlans.addChild")}
            </Button>
          )}
          {objective.id && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              aria-expanded={showHistory}
              onClick={() => setShowHistory((value) => !value)}
            >
              <History aria-hidden="true" />
              {t("educationPlans.progressHistory")}
            </Button>
          )}
          {canRecordProgress && objective.id && (
            <Button
              type="button"
              size="sm"
              onClick={() => setProgressDialog(true)}
            >
              {t("educationPlans.recordProgress")}
            </Button>
          )}
        </div>
      </div>
      {showHistory && (
        <div className="mt-3 border-t pt-3">
          <h4 className="mb-2 font-medium">
            {t("educationPlans.progressHistory")}
          </h4>
          {history.isError ? (
            <p role="alert" className="text-destructive text-sm">
              {t("educationPlans.historyLoadError")}
            </p>
          ) : history.isPending ? (
            <p role="status" className="text-muted-foreground text-sm">
              {t("states.loading")}
            </p>
          ) : entries.length === 0 ? (
            <p className="text-muted-foreground text-sm">
              {t("educationPlans.noProgress")}
            </p>
          ) : (
            <ol className="space-y-3">
              {entries.map((entry) => (
                <ProgressHistoryItem
                  key={entry.id ?? `${entry.observedOn}-${entry.recordedAt}`}
                  entry={entry}
                  locale={i18n.language}
                />
              ))}
            </ol>
          )}
          {history.hasNextPage && (
            <Button
              type="button"
              variant="link"
              disabled={history.isFetchingNextPage}
              onClick={() => void history.fetchNextPage()}
            >
              {t(
                history.isFetchingNextPage
                  ? "states.loading"
                  : "actions.loadMore",
              )}
            </Button>
          )}
        </div>
      )}
      {children.length > 0 && (
        <ul
          id={childrenId}
          hidden={!expanded}
          className="mt-3 ml-3 space-y-2 border-l pl-3 sm:ml-6 sm:pl-4"
        >
          {children.map((child) => (
            <ObjectiveNode
              key={child.id ?? `${child.kind}-${child.title}`}
              plan={plan}
              objective={child}
              canEdit={canEdit}
              canRecordProgress={canRecordProgress}
              onAddChild={onAddChild}
              onEdit={onEdit}
              onForbidden={onForbidden}
              onNotFound={onNotFound}
            />
          ))}
        </ul>
      )}
      <Dialog open={progressDialog} onOpenChange={setProgressDialog}>
        <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-xl">
          <DialogHeader>
            <DialogTitle>{t("educationPlans.recordProgressTitle")}</DialogTitle>
            <DialogDescription>{objective.title}</DialogDescription>
          </DialogHeader>
          {objectiveId && (
            <ProgressEntryEditor
              objectiveId={objectiveId}
              plan={plan}
              onClose={() => setProgressDialog(false)}
              onForbidden={onForbidden}
              onNotFound={onNotFound}
            />
          )}
        </DialogContent>
      </Dialog>
    </li>
  )
}

function ProgressEntryEditor({
  objectiveId,
  plan,
  onClose,
  onForbidden,
  onNotFound,
}: {
  objectiveId: string
  plan: EducationPlan
  onClose: () => void
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t } = useTranslation("common")
  const addProgress = useAddProgressMutation()
  const [requestError, setRequestError] = useState<string>()
  const form = useForm<ProgressValues>({
    resolver: zodResolver(progressSchema),
    defaultValues: { observedOn: "", observation: "", evidenceDescription: "" },
  })
  const submit = form.handleSubmit((values) => {
    setRequestError(undefined)
    addProgress.mutate(
      {
        id: objectiveId,
        input: {
          observedOn: values.observedOn,
          observation: values.observation,
          evidenceDescription: values.evidenceDescription || undefined,
        },
      },
      {
        onSuccess: onClose,
        onError: (error) => {
          if (!(error instanceof ApiError)) {
            setRequestError(t("educationPlans.networkError"))
          } else if (error.kind === "forbidden") {
            onForbidden()
          } else if (error.kind === "notFound") {
            onNotFound()
          } else if (error.code === "PROGRESS_DATE_OUTSIDE_PLAN") {
            form.setError("observedOn", {
              type: "server",
              message: t("educationPlans.progressDateOutsidePlan"),
            })
          } else if (error.kind === "conflict") {
            setRequestError(t("educationPlans.progressConflict"))
          } else {
            setRequestError(t("educationPlans.saveError"))
          }
        },
      },
    )
  })
  const invalid = form.formState.errors
  const observedOnError = invalid.observedOn
    ? invalid.observedOn.type === "server" && invalid.observedOn.message
      ? invalid.observedOn.message
      : t("educationPlans.invalidField")
    : undefined

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <FormField
        id="progress-observed-on"
        label={t("educationPlans.observedOn")}
        error={observedOnError}
        required
      >
        <Input
          type="date"
          min={plan.startDate}
          max={plan.endDate}
          {...form.register("observedOn")}
        />
      </FormField>
      <FormField
        id="progress-observation"
        label={t("educationPlans.observation")}
        error={
          invalid.observation ? t("educationPlans.invalidField") : undefined
        }
        required
      >
        <Textarea
          maxLength={50_000}
          rows={6}
          {...form.register("observation")}
        />
      </FormField>
      <FormField
        id="progress-evidence"
        label={t("educationPlans.evidenceDescription")}
        error={
          invalid.evidenceDescription
            ? t("educationPlans.invalidField")
            : undefined
        }
      >
        <Textarea
          maxLength={10_000}
          rows={3}
          {...form.register("evidenceDescription")}
        />
      </FormField>
      {requestError && (
        <p role="alert" className="text-destructive text-sm">
          {requestError}
        </p>
      )}
      <DialogFooter>
        <Button
          type="button"
          variant="outline"
          onClick={onClose}
          disabled={addProgress.isPending}
        >
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={addProgress.isPending}>
          {addProgress.isPending ? t("states.loading") : t("actions.save")}
        </Button>
      </DialogFooter>
    </form>
  )
}

function ProgressHistoryItem({
  entry,
  locale,
}: {
  entry: ProgressEntry
  locale: string
}) {
  const { t } = useTranslation("common")
  return (
    <li className="bg-muted/50 rounded-md p-3">
      <p className="text-sm font-medium">
        {entry.observedOn
          ? formatDate(entry.observedOn, locale)
          : t("educationPlans.dateUnavailable")}
      </p>
      <p className="mt-2 text-sm break-words whitespace-pre-wrap">
        {entry.observation}
      </p>
      {entry.evidenceDescription && (
        <p className="text-muted-foreground mt-2 text-sm break-words whitespace-pre-wrap">
          <span className="font-medium">
            {t("educationPlans.evidenceDescription")}:{" "}
          </span>
          {entry.evidenceDescription}
        </p>
      )}
    </li>
  )
}

function formatDate(value: string, locale: string) {
  const [year = 1970, month = 1, day = 1] = value.split("-").map(Number)
  return new Intl.DateTimeFormat(locale, {
    dateStyle: "medium",
    timeZone: "UTC",
  }).format(new Date(Date.UTC(year, month - 1, day)))
}
