import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import type { ReactNode } from "react"
import { useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"
import { z } from "zod"

import type {
  Student,
  StudentClass,
  StudentCreateInput,
  StudentUpdateInput,
} from "@/features/students/studentApi"
import {
  useCreateStudentMutation,
  useUpdateStudentMutation,
} from "@/features/students/studentQueries"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

const statusValues = ["CES", "AT_RISK", "NORMAL"] as const
const today = () => {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Chisinau",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date())
  const values = Object.fromEntries(
    parts.map(({ type, value }) => [type, value]),
  )
  return `${values.year}-${values.month}-${values.day}`
}

const studentFields = z.object({
  firstName: z.string().trim().min(1).max(100),
  lastName: z.string().trim().min(1).max(100),
  dateOfBirth: z
    .string()
    .date()
    .refine((value) => value <= today()),
  status: z.enum(statusValues),
  schoolClassId: z.string().optional(),
})
const createStudentSchema = studentFields.extend({
  registrationCode: z.string().trim().min(1).max(64),
})
type StudentFormValues = z.infer<typeof createStudentSchema>

export function StudentEditor({
  student,
  classes,
  onLoadMoreClasses,
  hasMoreClasses,
  loadingMoreClasses,
  onClose,
}: {
  student?: Student
  classes: StudentClass[]
  onLoadMoreClasses: () => void
  hasMoreClasses: boolean
  loadingMoreClasses: boolean
  onClose: () => void
}) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const create = useCreateStudentMutation()
  const update = useUpdateStudentMutation()
  const mutation = student ? update : create
  const [requestError, setRequestError] = useState<string>()
  const form = useForm<StudentFormValues>({
    resolver: zodResolver(createStudentSchema),
    defaultValues: {
      registrationCode: student?.registrationCode ?? "",
      firstName: student?.firstName ?? "",
      lastName: student?.lastName ?? "",
      dateOfBirth: student?.dateOfBirth ?? "",
      status: student?.status ?? "NORMAL",
      schoolClassId: student?.schoolClassId ?? "",
    },
  })

  const close = () => {
    if (form.formState.isDirty && !window.confirm(t("students.discardChanges")))
      return
    onClose()
  }
  const submit = form.handleSubmit((values) => {
    setRequestError(undefined)
    const { schoolClassId, registrationCode, ...common } = values
    if (student?.id) {
      const input: StudentUpdateInput = {
        ...common,
        status: values.status,
        schoolClassId: schoolClassId || undefined,
      }
      update.mutate(
        { id: student.id, input },
        {
          onSuccess: onClose,
          onError: (error) => showServerError(error),
        },
      )
    } else {
      const input: StudentCreateInput = {
        ...common,
        registrationCode,
        status: values.status,
        schoolClassId: schoolClassId || undefined,
      }
      create.mutate(input, {
        onSuccess: onClose,
        onError: (error) => showServerError(error),
      })
    }
  })

  function showServerError(error: unknown) {
    if (!(error instanceof ApiError)) {
      setRequestError(t("students.networkError"))
      return
    }
    if (error.kind === "forbidden") {
      void client.removeQueries({ queryKey: studentKeys.all })
      navigate("/forbidden", { replace: true })
      return
    }
    if (
      error.kind === "conflict" &&
      error.code === "REGISTRATION_CODE_EXISTS"
    ) {
      form.setError("registrationCode", {
        type: "server",
        message: t("students.registrationDuplicate"),
      })
      return
    }
    if (error.kind === "validation") {
      for (const fieldError of error.fieldErrors) {
        if (
          fieldError.field === "registrationCode" ||
          fieldError.field === "firstName" ||
          fieldError.field === "lastName" ||
          fieldError.field === "dateOfBirth" ||
          fieldError.field === "status" ||
          fieldError.field === "schoolClassId"
        ) {
          form.setError(fieldError.field, {
            type: "server",
            message: t("students.invalidField"),
          })
        }
      }
      setRequestError(t("students.validationError"))
      return
    }
    if (error.kind === "conflict") {
      setRequestError(t("students.conflictError"))
      return
    }
    setRequestError(t("students.saveError"))
  }

  const saving = mutation.isPending
  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      {!student && (
        <Field
          id="student-registration-code"
          label={t("students.registrationCode")}
          error={form.formState.errors.registrationCode?.message}
        >
          <Input
            id="student-registration-code"
            maxLength={64}
            aria-invalid={Boolean(form.formState.errors.registrationCode)}
            autoComplete="off"
            {...form.register("registrationCode")}
          />
        </Field>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          id="student-first-name"
          label={t("students.firstName")}
          error={form.formState.errors.firstName?.message}
        >
          <Input
            id="student-first-name"
            maxLength={100}
            aria-invalid={Boolean(form.formState.errors.firstName)}
            {...form.register("firstName")}
          />
        </Field>
        <Field
          id="student-last-name"
          label={t("students.lastName")}
          error={form.formState.errors.lastName?.message}
        >
          <Input
            id="student-last-name"
            maxLength={100}
            aria-invalid={Boolean(form.formState.errors.lastName)}
            {...form.register("lastName")}
          />
        </Field>
      </div>
      <Field
        id="student-date-of-birth"
        label={t("students.dateOfBirth")}
        error={form.formState.errors.dateOfBirth?.message}
      >
        <Input
          id="student-date-of-birth"
          type="date"
          max={today()}
          aria-invalid={Boolean(form.formState.errors.dateOfBirth)}
          {...form.register("dateOfBirth")}
        />
      </Field>
      <Field
        id="student-status"
        label={t("students.status")}
        error={form.formState.errors.status?.message}
      >
        <select
          id="student-status"
          className="border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
          aria-invalid={Boolean(form.formState.errors.status)}
          {...form.register("status")}
        >
          {statusValues.map((status) => (
            <option key={status} value={status}>
              {t(`students.statuses.${status}`)}
            </option>
          ))}
        </select>
      </Field>
      <Field
        id="student-school-class"
        label={t("students.schoolClass")}
        error={form.formState.errors.schoolClassId?.message}
      >
        <select
          id="student-school-class"
          className="border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
          aria-invalid={Boolean(form.formState.errors.schoolClassId)}
          {...form.register("schoolClassId")}
        >
          <option value="">{t("students.noSchoolClass")}</option>
          {classes.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name} · {item.academicYear}
            </option>
          ))}
        </select>
        {hasMoreClasses && (
          <Button
            type="button"
            size="sm"
            variant="outline"
            className="mt-2"
            disabled={loadingMoreClasses}
            onClick={onLoadMoreClasses}
          >
            {t(
              loadingMoreClasses
                ? "students.loadingClasses"
                : "students.loadMoreClasses",
            )}
          </Button>
        )}
      </Field>
      {requestError && (
        <p role="alert" className="text-destructive text-sm">
          {requestError}
        </p>
      )}
      <DialogFooter>
        <Button
          type="button"
          variant="outline"
          onClick={close}
          disabled={saving}
        >
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={saving}>
          {t(saving ? "students.saving" : "actions.confirm")}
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
  children: ReactNode
}) {
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error && (
        <p role="alert" className="text-destructive text-sm">
          {error}
        </p>
      )}
    </div>
  )
}
