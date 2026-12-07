import enGbLocale from "@fullcalendar/core/locales/en-gb"
import roLocale from "@fullcalendar/core/locales/ro"
import ruLocale from "@fullcalendar/core/locales/ru"
import dayGridPlugin from "@fullcalendar/daygrid"
import interactionPlugin from "@fullcalendar/interaction"
import listPlugin from "@fullcalendar/list"
import luxonPlugin from "@fullcalendar/luxon3"
import FullCalendar from "@fullcalendar/react"
import timeGridPlugin from "@fullcalendar/timegrid"
import { useQueryClient } from "@tanstack/react-query"
import { DateTime } from "luxon"
import { useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import type { Appointment } from "@/features/appointments/appointmentApi"
import { AppointmentEditor } from "@/features/appointments/AppointmentEditor"
import {
  appointmentKeys,
  useAppointment,
  useAppointments,
  useCancelAppointment,
} from "@/features/appointments/appointmentQueries"
import {
  fromBackendAppointmentTime,
  INSTITUTIONAL_ZONE,
  toCalendarAppointmentTime,
} from "@/features/appointments/appointmentTime"
import { useAuth } from "@/features/auth/AuthProvider"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatTimestamp } from "@/shared/lib/dateTime"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"

const initialWeekRange = () => {
  const start = DateTime.now().setZone(INSTITUTIONAL_ZONE).startOf("week")
  return {
    fromDate: start.toISODate()!,
    toDate: start.plus({ days: 6 }).toISODate()!,
  }
}
function displayDate(value: string | undefined, locale: string) {
  const local = fromBackendAppointmentTime(value)
  const timestamp = local
    ? DateTime.fromISO(local, { zone: "UTC" }).toJSDate().toISOString()
    : undefined
  return formatTimestamp(timestamp, locale, "UTC") ?? "—"
}
function lastIncludedDate(exclusiveEnd: Date) {
  return DateTime.fromJSDate(exclusiveEnd, { zone: INSTITUTIONAL_ZONE })
    .minus({ days: 1 })
    .toISODate()!
}
const localeMap = { ro: roLocale, en: enGbLocale, ru: ruLocale }

export function CalendarPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const client = useQueryClient()
  const [range, setRange] = useState(initialWeekRange)
  const [includeCancelled, setIncludeCancelled] = useState(false)
  const [selectedId, setSelectedId] = useState<string>()
  const [editor, setEditor] = useState<Appointment | "new">()
  const [initialStart, setInitialStart] = useState<string>()
  const [cancelError, setCancelError] = useState<string>()
  const appointments = useAppointments({ ...range, includeCancelled })
  const detail = useAppointment(selectedId)
  const cancel = useCancelAppointment()
  const onForbidden = useCallback(() => {
    client.removeQueries({ queryKey: appointmentKeys.all })
    client.removeQueries({ queryKey: ["students"] })
    navigate("/forbidden", { replace: true })
  }, [client, navigate])
  useEffect(() => {
    if (
      [appointments.error, detail.error].some(
        (error) => error instanceof ApiError && error.kind === "forbidden",
      )
    )
      onForbidden()
  }, [appointments.error, detail.error, onForbidden])
  const locale =
    (localeMap as Record<string, typeof enGbLocale>)[
      i18n.language.split("-")[0] ?? "en"
    ] ?? enGbLocale
  const events = (appointments.data?.appointments ?? []).map((item) => ({
    id: item.id ?? "",
    title: item.title ?? t("records.appointmentTitle"),
    start: toCalendarAppointmentTime(item.startsAt),
    end: toCalendarAppointmentTime(item.endsAt),
    backgroundColor: item.status === "CANCELLED" ? "var(--muted)" : undefined,
    borderColor: item.status === "CANCELLED" ? "var(--border)" : undefined,
    textColor:
      item.status === "CANCELLED" ? "var(--muted-foreground)" : undefined,
    extendedProps: { status: item.status, activityType: item.activityType },
  }))
  const createAt = (date: Date) => {
    const start = DateTime.fromJSDate(date, { zone: INSTITUTIONAL_ZONE }).set({
      second: 0,
      millisecond: 0,
    })
    const rounded =
      start.minute < 30
        ? start.set({ minute: 30 })
        : start.plus({ hour: 1 }).set({ minute: 0 })
    setInitialStart(rounded.toFormat("yyyy-MM-dd'T'HH:mm"))
    setEditor("new")
  }
  const onError = (error: unknown) => {
    if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
  }
  return (
    <PageContainer>
      <PageHeader
        title={t("records.calendarTitle")}
        description={t("records.calendarDescription")}
        actions={
          <Button
            onClick={() =>
              createAt(DateTime.now().setZone(INSTITUTIONAL_ZONE).toJSDate())
            }
          >
            {t("records.newAppointment")}
          </Button>
        }
      />
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <p role="status" className="font-medium">
          {t("records.institutionalZone", { zone: INSTITUTIONAL_ZONE })} ·{" "}
          {displayDate(range.fromDate, i18n.language)}
        </p>
        <label className="flex items-center gap-2 text-sm">
          <input
            type="checkbox"
            checked={includeCancelled}
            onChange={(event) => setIncludeCancelled(event.target.checked)}
          />
          {t("records.includeCancelled")}
        </label>
      </div>
      {appointments.isError ? (
        <ErrorState
          description={t("states.errorDescription")}
          onRetry={() => void appointments.refetch()}
        />
      ) : appointments.isPending ? (
        <LoadingState />
      ) : (
        <>
          {appointments.data?.truncated && (
            <p role="status" className="text-muted-foreground mb-3 text-sm">
              {t("records.appointmentRangeLimit")}
            </p>
          )}
          <div className="calendar-shell bg-card rounded-md border p-2 sm:p-4">
            <FullCalendar
              plugins={[
                dayGridPlugin,
                timeGridPlugin,
                listPlugin,
                interactionPlugin,
                luxonPlugin,
              ]}
              timeZone={INSTITUTIONAL_ZONE}
              locale={locale}
              initialView="timeGridWeek"
              headerToolbar={{
                left: "prev,next today",
                center: "title",
                right: "timeGridDay,timeGridWeek,dayGridMonth,listWeek",
              }}
              buttonIcons={false}
              buttonText={{
                prev: t("records.previous"),
                next: t("records.next"),
                today: t("records.today"),
                day: t("records.day"),
                week: t("records.week"),
                month: t("records.month"),
                list: t("records.list"),
              }}
              height="auto"
              nowIndicator
              selectable
              selectMirror={false}
              slotMinTime="07:00:00"
              slotMaxTime="21:00:00"
              events={events}
              eventClick={(info) => setSelectedId(info.event.id)}
              dateClick={(info) => createAt(info.date)}
              datesSet={(info) => {
                const fromDate = DateTime.fromJSDate(info.start, {
                  zone: INSTITUTIONAL_ZONE,
                }).toISODate()!
                const toDate = lastIncludedDate(info.end)
                if (fromDate !== range.fromDate || toDate !== range.toDate)
                  setRange({ fromDate, toDate })
              }}
              eventContent={(info) => (
                <span className="block overflow-hidden text-ellipsis">
                  <strong>{info.timeText}</strong> {info.event.title}{" "}
                  {info.event.extendedProps.status === "CANCELLED"
                    ? `· ${t("records.cancelled")}`
                    : ""}
                </span>
              )}
            />
          </div>
        </>
      )}
      <Dialog
        open={Boolean(selectedId)}
        onOpenChange={(open) => {
          if (!open) setSelectedId(undefined)
        }}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>
              {detail.data?.title ?? t("records.appointmentDetails")}
            </DialogTitle>
            <DialogDescription>
              {t("records.appointmentDetailsDescription")}
            </DialogDescription>
          </DialogHeader>
          {detail.isPending ? (
            <LoadingState />
          ) : detail.isError ? (
            <ErrorState
              description={t("states.errorDescription")}
              onRetry={() => void detail.refetch()}
            />
          ) : (
            detail.data && (
              <div className="space-y-3 text-sm">
                <p>
                  <strong>{t("records.startsAt")}:</strong>{" "}
                  {displayDate(detail.data.startsAt, i18n.language)}
                </p>
                <p>
                  <strong>{t("records.endsAt")}:</strong>{" "}
                  {displayDate(detail.data.endsAt, i18n.language)}
                </p>
                <p>
                  <strong>{t("records.activityType")}:</strong>{" "}
                  {t(`records.activityTypes.${detail.data.activityType}`)}
                </p>
                <p>
                  <strong>{t("records.recordStatus")}:</strong>{" "}
                  {t(`records.appointmentStatuses.${detail.data.status}`)}
                </p>
                <p>
                  <strong>{t("records.location")}:</strong>{" "}
                  {detail.data.location || "—"}
                </p>
                {detail.data.observations && (
                  <p className="whitespace-pre-wrap">
                    <strong>{t("records.observations")}:</strong>{" "}
                    {detail.data.observations}
                  </p>
                )}
                {detail.data.responsibleSpecialistId === user?.id &&
                  detail.data.status === "SCHEDULED" && (
                    <div className="flex flex-wrap gap-2">
                      <Button
                        variant="outline"
                        onClick={() => {
                          setEditor(detail.data)
                          setSelectedId(undefined)
                        }}
                      >
                        {t("records.edit")}
                      </Button>
                      <ConfirmationDialog
                        trigger={
                          <Button variant="destructive">
                            {t("records.cancelAppointment")}
                          </Button>
                        }
                        title={t("records.cancelAppointment")}
                        description={t("records.cancelAppointmentDescription")}
                        destructive
                        onConfirm={() => {
                          setCancelError(undefined)
                          cancel.mutate(detail.data!.id ?? "", {
                            onSuccess: () => setSelectedId(undefined),
                            onError: (error) => {
                              onError(error)
                              setCancelError(
                                error instanceof ApiError &&
                                  error.kind === "conflict" &&
                                  error.code === "APPOINTMENT_CANCELLED"
                                  ? t("records.appointmentAlreadyCancelled")
                                  : error instanceof ApiError &&
                                      error.kind === "conflict" &&
                                      error.code === "APPOINTMENT_CONFLICT"
                                    ? t("records.appointmentConflict")
                                    : t("records.saveError"),
                              )
                            },
                          })
                        }}
                      />
                    </div>
                  )}
                {cancelError && (
                  <p role="alert" className="text-destructive text-sm">
                    {cancelError}
                  </p>
                )}
              </div>
            )
          )}
        </DialogContent>
      </Dialog>
      <Dialog
        open={Boolean(editor)}
        onOpenChange={(open) => {
          if (!open) {
            setEditor(undefined)
            setInitialStart(undefined)
          }
        }}
      >
        <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
          <DialogHeader>
            <DialogTitle>
              {editor === "new"
                ? t("records.newAppointment")
                : t("records.editAppointment")}
            </DialogTitle>
            <DialogDescription>
              {t("records.appointmentFormDescription")}
            </DialogDescription>
          </DialogHeader>
          {editor && (
            <AppointmentEditor
              key={editor === "new" ? (initialStart ?? "new") : editor.id}
              appointment={editor === "new" ? undefined : editor}
              initialStart={initialStart}
              onClose={() => {
                setEditor(undefined)
                setInitialStart(undefined)
              }}
              onForbidden={onForbidden}
            />
          )}
        </DialogContent>
      </Dialog>
    </PageContainer>
  )
}
