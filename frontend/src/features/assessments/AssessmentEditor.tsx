import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type {
  Assessment,
  AssessmentType,
  CreateAssessmentInput,
  UpdateAssessmentInput,
} from "@/features/assessments/assessmentApi"
import {
  useCreateAssessmentMutation,
  usePreviousAssessments,
  useUpdateAssessmentMutation,
} from "@/features/assessments/assessmentQueries"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import { Textarea } from "@/shared/ui/textarea"

const assessmentTypes: AssessmentType[] = [
  "INITIAL",
  "PSYCHOLOGICAL",
  "PSYCHOPEDAGOGICAL",
  "STAP",
  "STAP_REASSESSMENT",
  "PERIODIC",
]

const dateToday = () => {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Chisinau",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date())
  const record = Object.fromEntries(
    parts.map((part) => [part.type, part.value]),
  )
  return `${record.year}-${record.month}-${record.day}`
}

const schema = z
  .object({
    studentId: z.string().min(1),
    assessmentType: z.enum(assessmentTypes),
    assessmentDate: z
      .string()
      .date()
      .refine((date) => date <= dateToday()),
    results: z.string().trim().min(1).max(50_000),
    professionalObservations: z.string().trim().max(50_000).optional(),
    recommendations: z.string().trim().max(50_000).optional(),
    previousAssessmentId: z.string().optional(),
    nextAssessmentDate: z.union([z.literal(""), z.string().date()]).optional(),
  })
  .superRefine((values, context) => {
    if (
      values.assessmentType === "STAP_REASSESSMENT" &&
      !values.previousAssessmentId
    ) {
      context.addIssue({
        code: "custom",
        path: ["previousAssessmentId"],
        message: "Required",
      })
    }
    if (
      values.nextAssessmentDate &&
      values.nextAssessmentDate <= values.assessmentDate
    ) {
      context.addIssue({
        code: "custom",
        path: ["nextAssessmentDate"],
        message: "Invalid date range",
      })
    }
  })

type AssessmentValues = z.infer<typeof schema>

export function AssessmentEditor({
  assessment,
  onClose,
  onForbidden,
}: {
  assessment?: Assessment
  onClose: () => void
  onForbidden: () => void
}) {
  const { t } = useTranslation("common")
  const [student, setStudent] = useState<StudentOption[]>(
    !assessment?.studentId
      ? []
      : [
          {
            id: assessment.studentId,
            label: t("records.studentReference", {
              id: assessment.studentId,
            }),
          },
        ],
  )
  const create = useCreateAssessmentMutation()
  const update = useUpdateAssessmentMutation()
  const queryClient = useQueryClient()
  const mutation = assessment ? update : create
  const [requestError, setRequestError] = useState<string>()
  const form = useForm<AssessmentValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      studentId: assessment?.studentId ?? "",
      assessmentType: assessment?.assessmentType ?? "INITIAL",
      assessmentDate: assessment?.assessmentDate ?? "",
      results: assessment?.results ?? "",
      professionalObservations: assessment?.professionalObservations ?? "",
      recommendations: assessment?.recommendations ?? "",
      previousAssessmentId: assessment?.previousAssessmentId ?? "",
      nextAssessmentDate: assessment?.nextAssessmentDate ?? "",
    },
  })
  const watchedDate = useWatch({
    control: form.control,
    name: "assessmentDate",
  })
  const watchedType = useWatch({
    control: form.control,
    name: "assessmentType",
  })
  const studentId = assessment?.studentId ?? student[0]?.id
  const previous = usePreviousAssessments(
    studentId,
    watchedType === "STAP_REASSESSMENT",
  )
  const priorItems =
    previous.data?.pages.flatMap((page) => page.content ?? []) ?? []
  const allowedPrevious = priorItems.filter(
    (item) =>
      item.id !== assessment?.id &&
      (item.assessmentDate ?? "") < watchedDate &&
      (watchedType !== "STAP_REASSESSMENT" ||
        item.assessmentType === "STAP" ||
        item.assessmentType === "STAP_REASSESSMENT"),
  )

  const submit = form.handleSubmit((values) => {
    setRequestError(undefined)
    const optionalDate = values.nextAssessmentDate || undefined
    const optionalPrevious = values.previousAssessmentId || undefined
    if (assessment?.id) {
      if (assessment.version == null) {
        setRequestError(t("records.versionUnavailable"))
        return
      }
      const input: UpdateAssessmentInput = {
        assessmentType: values.assessmentType,
        assessmentDate: values.assessmentDate,
        results: values.results,
        professionalObservations: values.professionalObservations || undefined,
        recommendations: values.recommendations || undefined,
        previousAssessmentId: optionalPrevious,
        nextAssessmentDate: optionalDate,
        version: assessment.version,
      }
      update.mutate(
        { id: assessment.id, input },
        { onSuccess: onClose, onError: handleError },
      )
    } else {
      const input: CreateAssessmentInput = {
        studentId: values.studentId,
        assessmentType: values.assessmentType,
        assessmentDate: values.assessmentDate,
        results: values.results,
        professionalObservations: values.professionalObservations || undefined,
        recommendations: values.recommendations || undefined,
        previousAssessmentId: optionalPrevious,
        nextAssessmentDate: optionalDate,
      }
      create.mutate(input, {
        onSuccess: onClose,
        onError: handleError,
      })
    }
  })

  function handleError(error: unknown) {
    if (error instanceof ApiError && error.kind === "forbidden") {
      onForbidden()
      return
    }
    if (error instanceof ApiError && error.kind === "notFound") {
      if (assessment) {
        onForbidden()
      } else {
        setStudent([])
        form.setValue("studentId", "", { shouldValidate: true })
        form.setError("studentId", {
          type: "server",
          message: t("records.fieldError"),
        })
        queryClient.removeQueries({ queryKey: studentKeys.all })
        setRequestError(t("records.studentUnavailable"))
      }
      return
    }
    if (error instanceof ApiError && error.kind === "validation") {
      const fields = new Set([
        "assessmentType",
        "assessmentDate",
        "results",
        "professionalObservations",
        "recommendations",
        "previousAssessmentId",
        "nextAssessmentDate",
      ])
      for (const item of error.fieldErrors) {
        if (fields.has(item.field)) {
          form.setError(item.field as keyof AssessmentValues, {
            type: "server",
            message: t("records.fieldError"),
          })
        }
      }
    }
    setRequestError(
      error instanceof ApiError && error.kind === "conflict"
        ? t("records.conflict")
        : error instanceof ApiError && error.kind === "validation"
          ? t("records.validation")
          : t("records.saveError"),
    )
  }

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      {!assessment && (
        <div>
          <AuthorizedStudentPicker
            id="assessment-student"
            selected={student}
            ariaDescribedBy={
              form.formState.errors.studentId
                ? "assessment-student-error"
                : undefined
            }
            onChange={(items) => {
              setStudent(items)
              form.setValue("studentId", items[0]?.id ?? "", {
                shouldValidate: true,
                shouldDirty: true,
              })
              form.setValue("previousAssessmentId", "")
            }}
          />
          {form.formState.errors.studentId && (
            <p
              id="assessment-student-error"
              role="alert"
              className="text-destructive pt-1 text-sm"
            >
              {t("records.fieldError")}
            </p>
          )}
        </div>
      )}
      <Field
        id="assessment-type"
        label={t("records.assessmentType")}
        error={form.formState.errors.assessmentType?.message}
      >
        <select
          id="assessment-type"
          className={selectClass}
          aria-describedby={
            form.formState.errors.assessmentType
              ? "assessment-type-error"
              : undefined
          }
          aria-invalid={Boolean(form.formState.errors.assessmentType)}
          {...form.register("assessmentType", {
            onChange: (event) => {
              if (event.target.value !== "STAP_REASSESSMENT")
                form.setValue("previousAssessmentId", "")
            },
          })}
        >
          {assessmentTypes.map((type) => (
            <option key={type} value={type}>
              {t(`records.assessmentTypes.${type}`)}
            </option>
          ))}
        </select>
      </Field>
      <Field
        id="assessment-date"
        label={t("records.assessmentDate")}
        error={form.formState.errors.assessmentDate?.message}
      >
        <Input
          id="assessment-date"
          type="date"
          max={dateToday()}
          aria-invalid={Boolean(form.formState.errors.assessmentDate)}
          aria-describedby={
            form.formState.errors.assessmentDate
              ? "assessment-date-error"
              : undefined
          }
          {...form.register("assessmentDate")}
        />
      </Field>
      {watchedType === "STAP_REASSESSMENT" && (
        <Field
          id="assessment-previous"
          label={t("records.previousAssessment")}
          error={form.formState.errors.previousAssessmentId?.message}
        >
          <select
            id="assessment-previous"
            className={selectClass}
            aria-invalid={Boolean(form.formState.errors.previousAssessmentId)}
            aria-describedby={
              form.formState.errors.previousAssessmentId
                ? "assessment-previous-error"
                : undefined
            }
            {...form.register("previousAssessmentId")}
          >
            <option value="">{t("records.selectPreviousAssessment")}</option>
            {allowedPrevious.map((item) => (
              <option key={item.id} value={item.id}>
                {t(`records.assessmentTypes.${item.assessmentType}`)} ·{" "}
                {item.assessmentDate}
              </option>
            ))}
          </select>
          {previous.hasNextPage && (
            <Button
              type="button"
              size="sm"
              variant="link"
              disabled={previous.isFetchingNextPage}
              onClick={() => void previous.fetchNextPage()}
            >
              {t("actions.loadMore")}
            </Button>
          )}
          {previous.isError && (
            <p role="alert" className="text-destructive text-sm">
              {t("records.historyError")}
            </p>
          )}
        </Field>
      )}
      <Field
        id="assessment-results"
        label={t("records.resultsRequired")}
        error={form.formState.errors.results?.message}
      >
        <Textarea
          id="assessment-results"
          maxLength={50_000}
          rows={6}
          aria-invalid={Boolean(form.formState.errors.results)}
          aria-describedby={
            form.formState.errors.results
              ? "assessment-results-error"
              : undefined
          }
          {...form.register("results")}
        />
      </Field>
      <Field
        id="assessment-observations"
        label={t("records.professionalObservations")}
        error={form.formState.errors.professionalObservations?.message}
      >
        <Textarea
          id="assessment-observations"
          maxLength={50_000}
          rows={4}
          aria-invalid={Boolean(form.formState.errors.professionalObservations)}
          aria-describedby={
            form.formState.errors.professionalObservations
              ? "assessment-observations-error"
              : undefined
          }
          {...form.register("professionalObservations")}
        />
      </Field>
      <Field
        id="assessment-recommendations"
        label={t("records.recommendations")}
        error={form.formState.errors.recommendations?.message}
      >
        <Textarea
          id="assessment-recommendations"
          maxLength={50_000}
          rows={4}
          aria-invalid={Boolean(form.formState.errors.recommendations)}
          aria-describedby={
            form.formState.errors.recommendations
              ? "assessment-recommendations-error"
              : undefined
          }
          {...form.register("recommendations")}
        />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          id="assessment-next-date"
          label={t("records.nextAssessmentDate")}
          error={form.formState.errors.nextAssessmentDate?.message}
        >
          <Input
            id="assessment-next-date"
            type="date"
            min={watchedDate}
            aria-invalid={Boolean(form.formState.errors.nextAssessmentDate)}
            aria-describedby={
              form.formState.errors.nextAssessmentDate
                ? "assessment-next-date-error"
                : undefined
            }
            {...form.register("nextAssessmentDate")}
          />
        </Field>
      </div>
      {requestError && (
        <p role="alert" className="text-destructive text-sm">
          {requestError}
        </p>
      )}
      <DialogFooter>
        <Button
          type="button"
          variant="outline"
          disabled={mutation.isPending}
          onClick={onClose}
        >
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={mutation.isPending}>
          {t(mutation.isPending ? "records.saving" : "actions.confirm")}
        </Button>
      </DialogFooter>
    </form>
  )
}

function Field({
  id,
  label,
  error,
  children,
}: {
  id: string
  label: string
  error?: string
  children: React.ReactNode
}) {
  const { t } = useTranslation("common")
  const errorId = `${id}-error`
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error && (
        <p id={errorId} role="alert" className="text-destructive text-sm">
          {t("records.fieldError")}
        </p>
      )}
    </div>
  )
}

const selectClass =
  "border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
