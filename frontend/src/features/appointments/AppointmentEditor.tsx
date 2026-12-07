import { zodResolver } from "@hookform/resolvers/zod"
import { DateTime } from "luxon"
import { useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type {
  Appointment,
  AppointmentActivity,
  CreateAppointmentInput,
} from "@/features/appointments/appointmentApi"
import {
  useCreateAppointment,
  useUpdateAppointment,
} from "@/features/appointments/appointmentQueries"
import {
  fromBackendAppointmentTime,
  INSTITUTIONAL_ZONE,
  isValidInstitutionalLocalTime,
  toBackendLocalDateTime,
} from "@/features/appointments/appointmentTime"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { ApiError } from "@/shared/api/normalizeApiError"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import { Textarea } from "@/shared/ui/textarea"

const zone = INSTITUTIONAL_ZONE
const activities: AppointmentActivity[] = [
  "PSYCHOLOGICAL_COUNSELING",
  "PSYCHOPEDAGOGICAL_ACTIVITY",
  "COGNITIVE_STIMULATION",
  "SPECIALIZED_INTERVENTION",
  "EDUCATIONAL_ACTIVITY",
  "ASSISTED_LESSON",
  "PERSONAL",
]
const schema = z
  .object({
    studentId: z.string().optional(),
    activityType: z.enum(activities),
    title: z.string().trim().min(1).max(200),
    startsAt: z.string().min(1),
    endsAt: z.string().min(1),
    location: z.string().max(200).optional(),
    observations: z.string().max(50_000).optional(),
    recurrenceEndDate: z.string().optional(),
  })
  .superRefine((value, ctx) => {
    const start = DateTime.fromISO(value.startsAt, { zone: "UTC" })
    const end = DateTime.fromISO(value.endsAt, { zone: "UTC" })
    if (
      !isValidInstitutionalLocalTime(value.startsAt) ||
      !isValidInstitutionalLocalTime(value.endsAt) ||
      !start.isValid ||
      !end.isValid ||
      end <= start ||
      end.diff(start, "days").days > 1
    )
      ctx.addIssue({
        code: "custom",
        path: ["endsAt"],
        message: "Invalid time range",
      })
    if (value.recurrenceEndDate) {
      const endDate = DateTime.fromISO(value.recurrenceEndDate, {
        zone,
      }).startOf("day")
      if (
        !endDate.isValid ||
        endDate < start.startOf("day") ||
        endDate > start.startOf("day").plus({ years: 1 })
      )
        ctx.addIssue({
          code: "custom",
          path: ["recurrenceEndDate"],
          message: "Invalid recurrence boundary",
        })
    }
  })
type Values = z.infer<typeof schema>
export function AppointmentEditor({
  appointment,
  initialStart,
  onClose,
  onForbidden,
}: {
  appointment?: Appointment
  initialStart?: string
  onClose: () => void
  onForbidden: () => void
}) {
  const { t } = useTranslation("common")
  const [student, setStudent] = useState<StudentOption[]>(
    appointment?.studentId
      ? [
          {
            id: appointment.studentId,
            label: t("records.studentReference", { id: appointment.studentId }),
          },
        ]
      : [],
  )
  const [error, setError] = useState<string>()
  const [repeatWeekly, setRepeatWeekly] = useState(false)
  const create = useCreateAppointment()
  const update = useUpdateAppointment()
  const mutation = appointment ? update : create
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      studentId: appointment?.studentId ?? "",
      activityType: appointment?.activityType ?? "PERSONAL",
      title: appointment?.title ?? "",
      startsAt:
        fromBackendAppointmentTime(appointment?.startsAt) || initialStart || "",
      endsAt:
        fromBackendAppointmentTime(appointment?.endsAt) ||
        (initialStart
          ? DateTime.fromISO(initialStart)
              .plus({ minutes: 30 })
              .toFormat("yyyy-MM-dd'T'HH:mm")
          : ""),
      location: appointment?.location ?? "",
      observations: appointment?.observations ?? "",
      recurrenceEndDate: "",
    },
  })
  const startsAt = useWatch({ control: form.control, name: "startsAt" })
  const endMin = startsAt || undefined
  const submit = form.handleSubmit((values) => {
    setError(undefined)
    const common = {
      studentId: values.studentId || undefined,
      activityType: values.activityType,
      title: values.title,
      startsAt: toBackendLocalDateTime(values.startsAt),
      endsAt: toBackendLocalDateTime(values.endsAt),
      location: values.location || undefined,
      observations: values.observations || undefined,
    }
    const onError = (reason: unknown) => {
      if (reason instanceof ApiError && reason.kind === "forbidden") {
        onForbidden()
        return
      }
      if (reason instanceof ApiError && reason.kind === "validation")
        for (const item of reason.fieldErrors) {
          if (
            [
              "activityType",
              "title",
              "startsAt",
              "endsAt",
              "location",
              "observations",
              "studentId",
            ].includes(item.field)
          )
            form.setError(item.field as keyof Values, {
              type: "server",
              message: t("records.fieldError"),
            })
        }
      const conflictMessage =
        reason instanceof ApiError && reason.kind === "conflict"
          ? reason.code === "APPOINTMENT_CONFLICT"
            ? t("records.appointmentConflict")
            : reason.code === "CONCURRENT_UPDATE"
              ? t("records.appointmentStale")
              : reason.code === "APPOINTMENT_CANCELLED"
                ? t("records.appointmentAlreadyCancelled")
                : undefined
          : undefined
      setError(conflictMessage ?? t("records.saveError"))
    }
    if (appointment?.id) {
      if (appointment.version == null) {
        setError(t("records.versionUnavailable"))
        return
      }
      update.mutate(
        {
          id: appointment.id,
          input: { ...common, version: appointment.version },
        },
        { onSuccess: onClose, onError },
      )
    } else {
      const input: CreateAppointmentInput = {
        ...common,
        recurrence: values.recurrenceEndDate
          ? { endDate: values.recurrenceEndDate }
          : undefined,
      }
      create.mutate(input, {
        onSuccess: onClose,
        onError,
      })
    }
  })
  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <div>
        <AuthorizedStudentPicker
          id="appointment-student"
          ariaDescribedBy={
            form.formState.errors.studentId
              ? "appointment-student-error"
              : undefined
          }
          selected={student}
          onChange={(items) => {
            setStudent(items)
            form.setValue("studentId", items[0]?.id ?? "", {
              shouldValidate: true,
            })
          }}
        />
        {form.formState.errors.studentId && (
          <p
            id="appointment-student-error"
            role="alert"
            className="text-destructive text-sm"
          >
            {t("records.fieldError")}
          </p>
        )}
        <p className="text-muted-foreground text-sm">
          {t("records.personalAppointmentHint")}
        </p>
      </div>
      <div className="space-y-1">
        <Label htmlFor="appointment-activity">
          {t("records.activityType")}
        </Label>
        <select
          id="appointment-activity"
          className="border-input bg-background h-9 w-full rounded-md border px-3"
          {...form.register("activityType")}
        >
          {activities.map((item) => (
            <option key={item} value={item}>
              {t(`records.activityTypes.${item}`)}
            </option>
          ))}
        </select>
      </div>
      <div className="space-y-1">
        <Label htmlFor="appointment-title">
          {t("records.appointmentTitle")}
        </Label>
        <Input
          id="appointment-title"
          maxLength={200}
          aria-invalid={Boolean(form.formState.errors.title)}
          {...form.register("title")}
        />
        {form.formState.errors.title && (
          <p role="alert" className="text-destructive text-sm">
            {t("records.fieldError")}
          </p>
        )}
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <div className="space-y-1">
          <Label htmlFor="appointment-start">{t("records.startsAt")}</Label>
          <Input
            id="appointment-start"
            type="datetime-local"
            step={1}
            aria-invalid={Boolean(form.formState.errors.startsAt)}
            aria-describedby={
              form.formState.errors.startsAt
                ? "appointment-start-error"
                : undefined
            }
            {...form.register("startsAt")}
          />
          {form.formState.errors.startsAt && (
            <p
              id="appointment-start-error"
              role="alert"
              className="text-destructive text-sm"
            >
              {t("records.fieldError")}
            </p>
          )}
        </div>
        <div className="space-y-1">
          <Label htmlFor="appointment-end">{t("records.endsAt")}</Label>
          <Input
            id="appointment-end"
            type="datetime-local"
            min={endMin}
            step={1}
            aria-invalid={Boolean(form.formState.errors.endsAt)}
            aria-describedby={
              form.formState.errors.endsAt ? "appointment-end-error" : undefined
            }
            {...form.register("endsAt")}
          />
          {form.formState.errors.endsAt && (
            <p
              id="appointment-end-error"
              role="alert"
              className="text-destructive text-sm"
            >
              {t("records.fieldError")}
            </p>
          )}
        </div>
      </div>
      {!appointment && (
        <div className="space-y-2">
          <label className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={repeatWeekly}
              onChange={(event) => {
                setRepeatWeekly(event.target.checked)
                if (!event.target.checked)
                  form.setValue("recurrenceEndDate", "")
              }}
            />
            {t("records.repeatWeekly")}
          </label>
          {repeatWeekly && (
            <>
              <Label htmlFor="appointment-recurrence">
                {t("records.recurrenceEnd")}
              </Label>
              <Input
                id="appointment-recurrence"
                type="date"
                min={startsAt.slice(0, 10) || undefined}
                max={
                  startsAt
                    ? (DateTime.fromISO(startsAt)
                        .plus({ years: 1 })
                        .toISODate() ?? undefined)
                    : undefined
                }
                aria-invalid={Boolean(form.formState.errors.recurrenceEndDate)}
                aria-describedby={
                  form.formState.errors.recurrenceEndDate
                    ? "appointment-recurrence-error"
                    : undefined
                }
                {...form.register("recurrenceEndDate")}
              />
              {form.formState.errors.recurrenceEndDate && (
                <p
                  id="appointment-recurrence-error"
                  role="alert"
                  className="text-destructive text-sm"
                >
                  {t("records.fieldError")}
                </p>
              )}
              <p className="text-muted-foreground text-sm">
                {t("records.weeklyRecurrenceHint")}
              </p>
            </>
          )}
        </div>
      )}
      <div className="space-y-1">
        <Label htmlFor="appointment-location">{t("records.location")}</Label>
        <Input
          id="appointment-location"
          maxLength={200}
          {...form.register("location")}
        />
      </div>
      <div className="space-y-1">
        <Label htmlFor="appointment-observations">
          {t("records.observations")}
        </Label>
        <Textarea
          id="appointment-observations"
          maxLength={50_000}
          rows={3}
          {...form.register("observations")}
        />
      </div>
      {error && (
        <p role="alert" className="text-destructive text-sm">
          {error}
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
