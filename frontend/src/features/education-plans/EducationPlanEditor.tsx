import { zodResolver } from "@hookform/resolvers/zod"
import { useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import { useAuth } from "@/features/auth/AuthProvider"
import type {
  EducationPlan,
  EducationPlanInput,
} from "@/features/education-plans/educationPlanApi"
import {
  useCreateEducationPlanMutation,
  useUpdateEducationPlanMutation,
} from "@/features/education-plans/educationPlanQueries"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { ApiError } from "@/shared/api/normalizeApiError"
import { FormField } from "@/shared/components/FormField"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Textarea } from "@/shared/ui/textarea"

const planTypes = ["INDIVIDUAL_EDUCATIONAL", "ANNUAL_PROFESSIONAL"] as const
const planSchema = z
  .object({
    planType: z.enum(planTypes),
    title: z.string().trim().min(1).max(200),
    description: z.string().max(50_000).optional(),
    academicYear: z
      .string()
      .regex(/^\d{4}-\d{4}$/)
      .refine(
        (value) => Number(value.slice(5)) === Number(value.slice(0, 4)) + 1,
        { message: "invalidAcademicYear" },
      ),
    startDate: z.string().date(),
    endDate: z.string().date(),
  })
  .refine((value) => value.startDate <= value.endDate, {
    path: ["endDate"],
    message: "invalidRange",
  })

type PlanFormValues = z.infer<typeof planSchema>

export function EducationPlanEditor({
  plan,
  onClose,
  onForbidden,
  onNotFound,
}: {
  plan?: EducationPlan
  onClose: () => void
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const create = useCreateEducationPlanMutation()
  const update = useUpdateEducationPlanMutation()
  const [student, setStudent] = useState<StudentOption[]>([])
  const [requestError, setRequestError] = useState<string>()
  const form = useForm<PlanFormValues>({
    resolver: zodResolver(planSchema),
    defaultValues: {
      planType: plan?.planType ?? "INDIVIDUAL_EDUCATIONAL",
      title: plan?.title ?? "",
      description: plan?.description ?? "",
      academicYear: plan?.academicYear ?? "",
      startDate: plan?.startDate ?? "",
      endDate: plan?.endDate ?? "",
    },
  })
  const selectedPlanType = useWatch({ control: form.control, name: "planType" })

  const submit = form.handleSubmit((values) => {
    setRequestError(undefined)
    if (plan?.id) {
      if (plan.version == null) {
        setRequestError(t("educationPlans.missingVersion"))
        return
      }
      update.mutate(
        {
          id: plan.id,
          input: {
            ...values,
            description: values.description || undefined,
            version: plan.version,
          },
        },
        {
          onSuccess: onClose,
          onError: showError,
        },
      )
      return
    }
    const studentId = student[0]?.id
    if (!studentId) {
      setRequestError(t("educationPlans.selectStudent"))
      return
    }
    const input: EducationPlanInput = {
      ...values,
      studentId,
      description: values.description || undefined,
    }
    create.mutate(input, { onSuccess: onClose, onError: showError })
  })

  function showError(error: unknown) {
    if (!(error instanceof ApiError)) {
      setRequestError(t("educationPlans.networkError"))
      return
    }
    if (error.kind === "forbidden") {
      onForbidden()
      return
    }
    if (error.kind === "notFound") {
      onNotFound()
      return
    }
    if (error.kind === "validation") {
      if (error.code === "INVALID_ACADEMIC_YEAR") {
        form.setError("academicYear", {
          type: "server",
          message: t("educationPlans.academicYearFormat"),
        })
        setRequestError(t("educationPlans.validationError"))
        return
      }
      if (error.code === "INVALID_PLAN_DATES") {
        form.setError("endDate", {
          type: "server",
          message: t("educationPlans.invalidDateRange"),
        })
        setRequestError(t("educationPlans.validationError"))
        return
      }
      const supportedFields = [
        "planType",
        "title",
        "description",
        "academicYear",
        "startDate",
        "endDate",
      ] as const
      for (const item of error.fieldErrors) {
        if (
          supportedFields.includes(
            item.field as (typeof supportedFields)[number],
          )
        ) {
          form.setError(item.field as (typeof supportedFields)[number], {
            type: "server",
            message: t("educationPlans.invalidField"),
          })
        }
      }
      setRequestError(t("educationPlans.validationError"))
      return
    }
    if (error.kind === "conflict") {
      setRequestError(
        error.code === "CONCURRENT_UPDATE"
          ? t("educationPlans.staleVersion")
          : t("educationPlans.conflict"),
      )
      return
    }
    setRequestError(t("educationPlans.saveError"))
  }

  const saving = create.isPending || update.isPending
  const fieldError = (name: keyof PlanFormValues) =>
    form.formState.errors[name]?.type === "server" &&
    form.formState.errors[name]?.message
      ? form.formState.errors[name]?.message
      : form.formState.errors[name]?.message === "invalidRange"
        ? t("educationPlans.invalidDateRange")
        : form.formState.errors[name]?.message === "invalidAcademicYear"
          ? t("educationPlans.academicYearFormat")
          : form.formState.errors[name]
            ? t("educationPlans.invalidField")
            : undefined
  const owner = plan?.responsibleSpecialistId === user?.id

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      {!plan && (
        <>
          <AuthorizedStudentPicker
            selected={student}
            onChange={setStudent}
            onForbidden={onForbidden}
            id="education-plan-student"
            ariaDescribedBy="education-plan-student-note"
          />
          <p
            id="education-plan-student-note"
            className="text-muted-foreground text-sm"
          >
            {t("educationPlans.studentScopeNote")}
          </p>
        </>
      )}
      <FormField
        id="education-plan-type"
        label={t("educationPlans.type")}
        error={fieldError("planType")}
        required
      >
        <select
          id="education-plan-type"
          className={selectClass}
          aria-invalid={Boolean(form.formState.errors.planType)}
          {...form.register("planType")}
        >
          {planTypes.map((type) => (
            <option key={type} value={type}>
              {t(`educationPlans.types.${type}`)}
            </option>
          ))}
        </select>
      </FormField>
      {selectedPlanType === "ANNUAL_PROFESSIONAL" && !plan && (
        <p className="text-muted-foreground text-sm">
          {t("educationPlans.annualPlanScopeNote")}
        </p>
      )}
      <FormField
        id="education-plan-title"
        label={t("educationPlans.title")}
        error={fieldError("title")}
        required
      >
        <Input
          id="education-plan-title"
          maxLength={200}
          aria-invalid={Boolean(form.formState.errors.title)}
          {...form.register("title")}
        />
      </FormField>
      <FormField
        id="education-plan-description"
        label={t("educationPlans.description")}
        error={fieldError("description")}
      >
        <Textarea
          id="education-plan-description"
          maxLength={50_000}
          rows={5}
          aria-invalid={Boolean(form.formState.errors.description)}
          {...form.register("description")}
        />
      </FormField>
      <div className="grid gap-4 sm:grid-cols-3">
        <FormField
          id="education-plan-academic-year"
          label={t("educationPlans.academicYear")}
          error={fieldError("academicYear")}
          required
        >
          <Input
            id="education-plan-academic-year"
            placeholder="2026-2027"
            maxLength={9}
            aria-invalid={Boolean(form.formState.errors.academicYear)}
            {...form.register("academicYear")}
          />
        </FormField>
        <FormField
          id="education-plan-start-date"
          label={t("educationPlans.startDate")}
          error={fieldError("startDate")}
          required
        >
          <Input
            id="education-plan-start-date"
            type="date"
            aria-invalid={Boolean(form.formState.errors.startDate)}
            {...form.register("startDate")}
          />
        </FormField>
        <FormField
          id="education-plan-end-date"
          label={t("educationPlans.endDate")}
          error={fieldError("endDate")}
          required
        >
          <Input
            id="education-plan-end-date"
            type="date"
            aria-invalid={Boolean(form.formState.errors.endDate)}
            {...form.register("endDate")}
          />
        </FormField>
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
          onClick={onClose}
          disabled={saving}
        >
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={saving || (plan != null && !owner)}>
          {saving ? t("states.loading") : t("actions.save")}
        </Button>
      </DialogFooter>
    </form>
  )
}

const selectClass =
  "border-input bg-background ring-offset-background focus-visible:ring-ring h-10 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-none"
