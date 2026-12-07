import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import { useAuth } from "@/features/auth/AuthProvider"
import type {
  ActivityType,
  CreateSessionInput,
  ProfessionalSession,
  SessionType,
  UpdateSessionInput,
} from "@/features/sessions/sessionApi"
import {
  useCreateSessionMutation,
  useUpdateSessionMutation,
} from "@/features/sessions/sessionQueries"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { formatStudentName } from "@/shared/lib/personName"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import { Textarea } from "@/shared/ui/textarea"

const sessionTypes: SessionType[] = ["INDIVIDUAL", "GROUP"]
const activityTypes: ActivityType[] = [
  "PSYCHOLOGICAL_COUNSELING",
  "PSYCHOPEDAGOGICAL_ACTIVITY",
  "COGNITIVE_STIMULATION",
  "SPECIALIZED_INTERVENTION",
  "EDUCATIONAL_ACTIVITY",
  "ASSISTED_LESSON",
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

function participantLabel(participant: {
  firstName?: string | null
  lastName?: string | null
  registrationCode?: string | null
}) {
  return [
    formatStudentName(participant.lastName, participant.firstName),
    participant.registrationCode,
  ]
    .filter(Boolean)
    .join(" · ")
}

const schema = z.object({
  sessionType: z.enum(sessionTypes),
  activityType: z.enum(activityTypes),
  sessionDate: z
    .string()
    .date()
    .refine((date) => date <= dateToday()),
  startTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d(:[0-5]\d)?$/),
  durationMinutes: z.coerce.number().int().positive(),
  subject: z.string().trim().max(120).optional(),
  teacherName: z.string().trim().max(160).optional(),
  topic: z.string().trim().min(1).max(300),
  description: z.string().trim().min(1).max(50_000),
  professionalObservations: z.string().trim().max(50_000).optional(),
})

function hasValidParticipantSelection(
  sessionType: SessionType,
  participantIds: string[],
) {
  const countIsValid =
    sessionType === "INDIVIDUAL"
      ? participantIds.length === 1
      : participantIds.length >= 2
  return countIsValid && new Set(participantIds).size === participantIds.length
}

type SessionFormInput = z.input<typeof schema>
type SessionValues = z.output<typeof schema>

export function SessionEditor({
  session,
  onClose,
  onForbidden,
}: {
  session?: ProfessionalSession
  onClose: () => void
  onForbidden: () => void
}) {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const initialSessionType = session?.sessionType ?? "INDIVIDUAL"
  const [selectedType, setSelectedType] =
    useState<SessionType>(initialSessionType)
  const [participants, setParticipants] = useState<StudentOption[]>(() => {
    const summaries = session?.participants ?? []
    if (summaries.length > 0) {
      return summaries.map((student) => ({
        id: student.id ?? "",
        label: participantLabel(student),
      }))
    }
    return (session?.participantIds ?? []).map((id, index) => ({
      id,
      label: t("records.existingParticipant", { number: index + 1 }),
    }))
  })
  const create = useCreateSessionMutation()
  const update = useUpdateSessionMutation()
  const queryClient = useQueryClient()
  const mutation = session ? update : create
  const [requestError, setRequestError] = useState<string>()
  const [participantError, setParticipantError] = useState(false)
  const form = useForm<SessionFormInput, unknown, SessionValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      sessionType: initialSessionType,
      activityType: session?.activityType ?? "EDUCATIONAL_ACTIVITY",
      sessionDate: session?.sessionDate ?? "",
      startTime: session?.startTime?.slice(0, 5) ?? "",
      durationMinutes: session?.durationMinutes ?? 45,
      subject: session?.subject ?? "",
      teacherName: session?.teacherName ?? "",
      topic: session?.topic ?? "",
      description: session?.description ?? "",
      professionalObservations: session?.professionalObservations ?? "",
    },
  })
  const submit = form.handleSubmit(
    (values) => {
      setRequestError(undefined)
      const participantIds = participants.map((participant) => participant.id)
      if (!hasValidParticipantSelection(selectedType, participantIds)) {
        setParticipantError(true)
        return
      }
      setParticipantError(false)

      const shared = {
        sessionType: selectedType,
        activityType: values.activityType,
        sessionDate: values.sessionDate,
        startTime:
          values.startTime.length === 5
            ? `${values.startTime}:00`
            : values.startTime,
        durationMinutes: values.durationMinutes,
        subject: values.subject || undefined,
        teacherName: values.teacherName || undefined,
        topic: values.topic,
        description: values.description,
        professionalObservations: values.professionalObservations || undefined,
        participantIds,
      }
      if (session?.id) {
        if (session.version == null) {
          setRequestError(t("records.versionUnavailable"))
          return
        }
        const input: UpdateSessionInput = {
          ...shared,
          version: session.version,
        }
        update.mutate(
          { id: session.id, input },
          { onSuccess: onClose, onError: handleError },
        )
      } else {
        const input: CreateSessionInput = shared
        create.mutate(input, { onSuccess: onClose, onError: handleError })
      }
    },
    (errors) => {
      const participantIds = participants.map((participant) => participant.id)
      if (!hasValidParticipantSelection(selectedType, participantIds)) {
        setParticipantError(true)
      }
      setRequestError(t("records.validation"))
      const firstInvalidField = Object.keys(errors)[0]
      const fieldIds: Record<string, string> = {
        sessionType: "session-type",
        activityType: "session-activity",
        sessionDate: "session-date",
        startTime: "session-start",
        durationMinutes: "session-duration",
        subject: "session-subject",
        teacherName: "session-teacher",
        topic: "session-topic",
        description: "session-description",
        professionalObservations: "session-observations",
      }
      if (firstInvalidField && fieldIds[firstInvalidField]) {
        document.getElementById(fieldIds[firstInvalidField])?.focus()
      }
    },
  )

  function handleError(error: unknown) {
    if (error instanceof ApiError && error.kind === "forbidden") {
      onForbidden()
      return
    }
    if (error instanceof ApiError && error.kind === "notFound") {
      if (session) {
        onForbidden()
        return
      } else if (error.code === "STUDENT_NOT_FOUND") {
        setParticipants([])
        setParticipantError(true)
        queryClient.removeQueries({ queryKey: studentKeys.all })
        setRequestError(t("records.studentUnavailable"))
        return
      }
    }
    if (error instanceof ApiError && error.kind === "validation") {
      const fields = new Set([
        "sessionType",
        "activityType",
        "sessionDate",
        "startTime",
        "durationMinutes",
        "subject",
        "teacherName",
        "topic",
        "description",
        "professionalObservations",
      ])
      for (const item of error.fieldErrors) {
        if (item.field === "participantIds") setParticipantError(true)
        if (fields.has(item.field)) {
          form.setError(item.field as keyof SessionValues, {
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

  const maxSelection = selectedType === "INDIVIDUAL" ? 1 : 100
  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          id="session-type"
          label={t("records.sessionType")}
          error={
            participantError ? t("records.participantCountError") : undefined
          }
        >
          <select
            id="session-type"
            className={selectClass}
            aria-invalid={Boolean(participantError)}
            aria-describedby={
              participantError ? "session-type-error" : undefined
            }
            value={selectedType}
            onChange={(event) => {
              const nextType = event.target.value as SessionType
              setSelectedType(nextType)
              setParticipantError(false)
              form.setValue("sessionType", nextType, {
                shouldDirty: true,
                shouldValidate: true,
              })
            }}
          >
            {sessionTypes.map((type) => (
              <option key={type} value={type}>
                {t(`records.sessionTypes.${type}`)}
              </option>
            ))}
          </select>
        </Field>
        <Field
          id="session-activity"
          label={t("records.activityType")}
          error={form.formState.errors.activityType?.message}
        >
          <select
            id="session-activity"
            className={selectClass}
            aria-invalid={Boolean(form.formState.errors.activityType)}
            aria-describedby={
              form.formState.errors.activityType
                ? "session-activity-error"
                : undefined
            }
            {...form.register("activityType")}
          >
            {activityTypes.map((activity) => (
              <option key={activity} value={activity}>
                {t(`records.activityTypes.${activity}`)}
              </option>
            ))}
          </select>
        </Field>
      </div>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field
          id="session-date"
          label={t("records.sessionDate")}
          error={form.formState.errors.sessionDate?.message}
        >
          <Input
            id="session-date"
            type="date"
            max={dateToday()}
            aria-invalid={Boolean(form.formState.errors.sessionDate)}
            aria-describedby={
              form.formState.errors.sessionDate
                ? "session-date-error"
                : undefined
            }
            {...form.register("sessionDate")}
          />
        </Field>
        <Field
          id="session-start"
          label={t("records.startTime")}
          error={form.formState.errors.startTime?.message}
        >
          <Input
            id="session-start"
            type="time"
            aria-invalid={Boolean(form.formState.errors.startTime)}
            aria-describedby={
              form.formState.errors.startTime
                ? "session-start-error"
                : undefined
            }
            {...form.register("startTime")}
          />
        </Field>
        <Field
          id="session-duration"
          label={t("records.durationMinutes")}
          error={form.formState.errors.durationMinutes?.message}
        >
          <Input
            id="session-duration"
            type="number"
            min={1}
            step={1}
            aria-invalid={Boolean(form.formState.errors.durationMinutes)}
            aria-describedby={
              form.formState.errors.durationMinutes
                ? "session-duration-error"
                : undefined
            }
            {...form.register("durationMinutes")}
          />
        </Field>
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          id="session-subject"
          label={t("records.subject")}
          error={form.formState.errors.subject?.message}
        >
          <Input
            id="session-subject"
            maxLength={120}
            aria-invalid={Boolean(form.formState.errors.subject)}
            aria-describedby={
              form.formState.errors.subject
                ? "session-subject-error"
                : undefined
            }
            {...form.register("subject")}
          />
        </Field>
        <Field
          id="session-teacher"
          label={t("records.teacherName")}
          error={form.formState.errors.teacherName?.message}
        >
          <Input
            id="session-teacher"
            maxLength={160}
            aria-invalid={Boolean(form.formState.errors.teacherName)}
            aria-describedby={
              form.formState.errors.teacherName
                ? "session-teacher-error"
                : undefined
            }
            {...form.register("teacherName")}
          />
        </Field>
      </div>
      <Field
        id="session-topic"
        label={t("records.topic")}
        error={form.formState.errors.topic?.message}
      >
        <Input
          id="session-topic"
          maxLength={300}
          aria-invalid={Boolean(form.formState.errors.topic)}
          aria-describedby={
            form.formState.errors.topic ? "session-topic-error" : undefined
          }
          {...form.register("topic")}
        />
      </Field>
      <Field
        id="session-description"
        label={t("records.description")}
        error={form.formState.errors.description?.message}
      >
        <Textarea
          id="session-description"
          maxLength={50_000}
          rows={5}
          aria-invalid={Boolean(form.formState.errors.description)}
          aria-describedby={
            form.formState.errors.description
              ? "session-description-error"
              : undefined
          }
          {...form.register("description")}
        />
      </Field>
      <Field
        id="session-observations"
        label={t("records.professionalObservations")}
        error={form.formState.errors.professionalObservations?.message}
      >
        <Textarea
          id="session-observations"
          maxLength={50_000}
          rows={4}
          aria-invalid={Boolean(form.formState.errors.professionalObservations)}
          aria-describedby={
            form.formState.errors.professionalObservations
              ? "session-observations-error"
              : undefined
          }
          {...form.register("professionalObservations")}
        />
      </Field>
      <AuthorizedStudentPicker
        selected={participants}
        assignedOnly={user?.role !== "PSYCHOLOGIST"}
        maxSelection={maxSelection}
        id="session-participants"
        ariaDescribedBy={
          participantError ? "session-participants-error" : undefined
        }
        onChange={(items) => {
          setParticipants(items)
          setParticipantError(false)
          setRequestError(undefined)
        }}
      />
      <p className="text-muted-foreground text-sm" role="status">
        {t("records.selectedParticipantCount", { count: participants.length })}
      </p>
      {participantError && (
        <p
          id="session-participants-error"
          role="alert"
          className="text-destructive text-sm"
        >
          {t("records.participantCountError")}
        </p>
      )}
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
