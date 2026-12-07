import { useQueryClient } from "@tanstack/react-query"
import type { ReactNode } from "react"
import { useCallback, useState } from "react"
import { useTranslation } from "react-i18next"
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts"

import { auditKeys, useAuditEvents } from "@/features/audit/auditQueries"
import type { DashboardResponse } from "@/features/dashboard/dashboardApi"
import { useDashboard } from "@/features/dashboard/dashboardQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer, PageHeader } from "@/shared/components"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { formatTimestamp } from "@/shared/lib/dateTime"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/shared/ui/card"
import { Skeleton } from "@/shared/ui/skeleton"

const professionalRoles = [
  "PSYCHOLOGIST",
  "PSYCHOPEDAGOGUE",
  "SUPPORT_TEACHER",
] as const
const allRoles = ["ADMIN", ...professionalRoles, "NO_ROLE"] as const
function StatisticCard({ label, value }: { label: string; value: number }) {
  return (
    <Card>
      <CardHeader className="pb-2">
        <CardDescription>{label}</CardDescription>
        <CardTitle className="text-3xl tabular-nums">{value}</CardTitle>
      </CardHeader>
    </Card>
  )
}

function ChartCard({
  title,
  description,
  rows,
  label,
}: {
  title: string
  description: string
  rows: { label: string; value: number }[]
  label: string
}) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>{title}</CardTitle>
        <CardDescription>{description}</CardDescription>
      </CardHeader>
      <CardContent className="space-y-4">
        {rows.length > 0 ? (
          <div className="h-64 w-full" aria-hidden="true">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart
                data={rows}
                accessibilityLayer={false}
                margin={{ top: 8, right: 12, bottom: 8, left: 0 }}
              >
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 12 }} />
                <YAxis allowDecimals={false} width={38} />
                <Tooltip />
                <Bar
                  dataKey="value"
                  fill="var(--color-primary)"
                  radius={[4, 4, 0, 0]}
                />
              </BarChart>
            </ResponsiveContainer>
          </div>
        ) : (
          <EmptyState title={title} description={description} />
        )}
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <caption className="sr-only">
              {title} — {label}
            </caption>
            <thead>
              <tr className="border-b">
                <th scope="col" className="py-2 pr-4 font-medium">
                  {label}
                </th>
                <th scope="col" className="py-2 text-right font-medium">
                  <span className="sr-only">{description}</span>
                  <span aria-hidden="true">#</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.label} className="border-b last:border-0">
                  <th scope="row" className="py-2 pr-4 font-normal">
                    {row.label}
                  </th>
                  <td className="py-2 text-right tabular-nums">{row.value}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </CardContent>
    </Card>
  )
}

function DashboardSection({
  title,
  children,
}: {
  title: string
  children: ReactNode
}) {
  return (
    <section aria-label={title} className="space-y-4">
      <h2 className="text-lg font-semibold">{title}</h2>
      {children}
    </section>
  )
}

function DashboardSkeleton() {
  const { t } = useTranslation("common")
  return (
    <div
      role="status"
      aria-label={t("dashboard.loading")}
      className="space-y-8"
    >
      <span className="sr-only">{t("dashboard.loading")}</span>
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {Array.from({ length: 3 }, (_, index) => (
          <Skeleton key={index} className="h-28" />
        ))}
      </div>
      <Skeleton className="h-80 w-full" />
      <Skeleton className="h-64 w-full" />
    </div>
  )
}

function DashboardEmptyState({
  title,
  description,
}: {
  title: string
  description: string
}) {
  return <EmptyState title={title} description={description} />
}

function ActivitySummary({ value }: { value: number }) {
  const { t } = useTranslation("common")
  return <StatisticCard label={t("dashboard.assignedStudents")} value={value} />
}

function formatAppointment(value?: string, timeZone?: string, locale?: string) {
  return formatTimestamp(value, locale ?? "ro", timeZone || "Europe/Chisinau")
}

function formatAppointmentRange(
  startsAt?: string,
  endsAt?: string,
  timeZone?: string,
  locale?: string,
) {
  const start = formatAppointment(startsAt, timeZone, locale)
  if (!start) return undefined
  const end = formatAppointment(endsAt, timeZone, locale)
  return end ? `${start} – ${end}` : start
}

function UpcomingAppointments({ data }: { data: DashboardResponse }) {
  const { t, i18n } = useTranslation("common")
  if (data.dashboardType !== "professional") return null
  const appointments = data.upcomingAppointments ?? []
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("dashboard.upcomingAppointments")}</CardTitle>
        <CardDescription>{t("dashboard.upcomingDescription")}</CardDescription>
      </CardHeader>
      <CardContent>
        {appointments.length === 0 ? (
          <DashboardEmptyState
            title={t("dashboard.noAppointments")}
            description={t("dashboard.noAppointmentsDescription")}
          />
        ) : (
          <ul className="divide-y">
            {appointments.map((appointment, index) => (
              <li
                key={appointment.id ?? `${appointment.startsAt}-${index}`}
                className="py-3 first:pt-0 last:pb-0"
              >
                <p className="font-medium">
                  {appointment.title ?? t("dashboard.untitledAppointment")}
                </p>
                <p className="text-muted-foreground text-sm">
                  {formatAppointmentRange(
                    appointment.startsAt,
                    appointment.endsAt,
                    appointment.timeZoneId,
                    i18n.language,
                  ) ?? t("dashboard.dateUnavailable")}
                  {appointment.location ? ` · ${appointment.location}` : ""}
                </p>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

function RecentActivityList() {
  const { t, i18n } = useTranslation("common")
  const queryClient = useQueryClient()
  const [serverDenied, setServerDenied] = useState(false)
  const onForbidden = useCallback(() => {
    setServerDenied(true)
    queryClient.removeQueries({ queryKey: auditKeys.all })
  }, [queryClient])
  const query = useAuditEvents(
    { page: 0, size: 5 },
    { enabled: !serverDenied, onForbidden },
  )
  const events = query.data?.content ?? []
  const date = (value?: string) => {
    if (!value) return t("audit.dateUnavailable")
    return formatTimestamp(value, i18n.language) ?? t("audit.dateUnavailable")
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("dashboard.recentAdministrativeActivity")}</CardTitle>
        <CardDescription>
          {t("dashboard.recentAdministrativeActivityDescription")}
        </CardDescription>
      </CardHeader>
      <CardContent>
        {serverDenied ||
        (query.error instanceof ApiError && query.error.status === 403) ? (
          <p className="text-muted-foreground text-sm" role="status">
            {t("audit.forbidden")}
          </p>
        ) : query.isPending ? (
          <LoadingState label={t("dashboard.activityLoading")} />
        ) : query.isError ? (
          <ErrorState
            description={t("dashboard.activityUnavailable")}
            onRetry={() => void query.refetch()}
          />
        ) : events.length === 0 ? (
          <DashboardEmptyState
            title={t("dashboard.noRecentActivity")}
            description={t("dashboard.noRecentActivityDescription")}
          />
        ) : (
          <ul className="divide-y">
            {events.map((event, index) => (
              <li
                key={event.id ?? `${event.occurredAt}-${index}`}
                className="space-y-1 py-3 first:pt-0 last:pb-0"
              >
                <p className="font-medium">
                  {event.action ?? t("audit.unknown")}
                </p>
                <p className="text-muted-foreground text-sm">
                  {event.resourceType ?? t("audit.unknown")} ·{" "}
                  {date(event.occurredAt)}
                  {event.actorUserId
                    ? ` · …${event.actorUserId.slice(-6)}`
                    : ""}
                </p>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

function AdminDashboard({
  data,
}: {
  data: Extract<DashboardResponse, { dashboardType: "administrator" }>
}) {
  const { t } = useTranslation("common")
  const counts = data.accountsByRole ?? {}
  const rows = allRoles.map((role) => ({
    label: t(`admin.roles.${role}`),
    value: counts[role] ?? 0,
  }))
  return (
    <div className="space-y-8">
      <DashboardSection title={t("dashboard.accountOverview")}>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          <StatisticCard
            label={t("dashboard.registeredAccounts")}
            value={data.registeredAccounts ?? 0}
          />
          <StatisticCard
            label={t("dashboard.awaitingRoleAssignment")}
            value={data.awaitingRoleAssignment ?? 0}
          />
          <StatisticCard
            label={t("dashboard.suspendedAccounts")}
            value={data.suspendedAccounts ?? 0}
          />
        </div>
      </DashboardSection>
      <DashboardSection title={t("dashboard.accountsByRole")}>
        <div className="max-w-3xl">
          <ChartCard
            title={t("dashboard.accountsByRole")}
            description={t("dashboard.accountsByRoleDescription")}
            rows={rows}
            label={t("dashboard.role")}
          />
        </div>
      </DashboardSection>
      <DashboardSection title={t("dashboard.administrativeActivitySection")}>
        <div className="max-w-4xl">
          <RecentActivityList />
        </div>
      </DashboardSection>
    </div>
  )
}

function ProfessionalDashboard({
  data,
}: {
  data: Extract<DashboardResponse, { dashboardType: "professional" }>
}) {
  const { t } = useTranslation("common")
  const students = data.students
  const statusRows = students
    ? [
        { label: t("students.statuses.CES"), value: students.ces ?? 0 },
        { label: t("students.statuses.AT_RISK"), value: students.atRisk ?? 0 },
        { label: t("students.statuses.NORMAL"), value: students.normal ?? 0 },
      ]
    : []
  return (
    <div className="space-y-8">
      <DashboardSection title={t("dashboard.professionalOverview")}>
        {students ? (
          <div className="grid gap-4 lg:grid-cols-[minmax(14rem,1fr)_2fr]">
            <ActivitySummary value={students.assignedTotal ?? 0} />
            <ChartCard
              title={t("dashboard.studentCategories")}
              description={t("dashboard.studentCategoriesDescription")}
              rows={statusRows}
              label={t("dashboard.category")}
            />
          </div>
        ) : (
          <DashboardEmptyState
            title={t("dashboard.metricsUnavailable")}
            description={t("dashboard.metricsUnavailableDescription")}
          />
        )}
      </DashboardSection>
      <DashboardSection title={t("dashboard.scheduleSection")}>
        <UpcomingAppointments data={data} />
      </DashboardSection>
    </div>
  )
}

export function DashboardPage() {
  const { t } = useTranslation("common")
  const dashboard = useDashboard()

  if (dashboard.isPending)
    return (
      <PageContainer>
        <PageHeader
          title={t("dashboard.title")}
          description={t("dashboard.description")}
        />
        <DashboardSkeleton />
      </PageContainer>
    )
  if (dashboard.isError) {
    return (
      <PageContainer>
        <PageHeader
          title={t("dashboard.title")}
          description={t("dashboard.description")}
        />
        <ErrorState
          description={t("dashboard.loadError")}
          onRetry={() => void dashboard.refetch()}
        />
      </PageContainer>
    )
  }

  const data = dashboard.data
  return (
    <PageContainer>
      <PageHeader
        title={
          data.role === "ADMIN"
            ? t("dashboard.adminTitle")
            : t("dashboard.professionalTitle")
        }
        description={t("dashboard.description")}
      />
      {data.dashboardType === "administrator" ? (
        <AdminDashboard data={data} />
      ) : (
        <ProfessionalDashboard data={data} />
      )}
    </PageContainer>
  )
}
