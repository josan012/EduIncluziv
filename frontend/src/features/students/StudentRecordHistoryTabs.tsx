import { useQueryClient } from "@tanstack/react-query"
import { useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { AssessmentDetailDialog } from "@/features/assessments/AssessmentManagementPage"
import {
  assessmentKeys,
  useStudentAssessmentHistory,
} from "@/features/assessments/assessmentQueries"
import { SessionDetailDialog } from "@/features/sessions/SessionManagementPage"
import {
  sessionKeys,
  useStudentSessionHistory,
} from "@/features/sessions/sessionQueries"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { Button } from "@/shared/ui/button"

export function StudentAssessmentHistory({ studentId }: { studentId: string }) {
  const { t, i18n } = useTranslation("common")
  const [page, setPage] = useState(0)
  const [selectedId, setSelectedId] = useState<string>()
  const result = useStudentAssessmentHistory(studentId, page)
  useHistoryAccess(result.error)
  const assessments = result.data?.content ?? []
  return (
    <section
      className="space-y-3"
      aria-label={t("records.studentAssessmentHistory")}
    >
      <p className="text-muted-foreground text-sm">
        {t("records.historySummaryOnly")}
      </p>
      {result.isPending || result.isFetching ? (
        <LoadingState />
      ) : result.isError ? (
        <ErrorState
          title={t("records.historyError")}
          onRetry={() => void result.refetch()}
        />
      ) : assessments.length === 0 ? (
        <EmptyState title={t("records.noAssessmentHistory")} />
      ) : (
        <div className="divide-y rounded-md border">
          {assessments.map((assessment) => (
            <div
              key={assessment.id}
              className="flex flex-wrap items-center justify-between gap-3 p-3"
            >
              <div>
                <p className="font-medium">
                  {t(`records.assessmentTypes.${assessment.assessmentType}`)}
                </p>
                <p className="text-muted-foreground text-sm">
                  {formatDate(assessment.assessmentDate, i18n.language)}
                </p>
              </div>
              <Button
                size="sm"
                variant="outline"
                onClick={() => setSelectedId(assessment.id)}
              >
                {t("records.details")}
              </Button>
            </div>
          ))}
        </div>
      )}
      <HistoryPager
        page={page}
        totalPages={result.data?.totalPages}
        onPage={setPage}
      />
      <AssessmentDetailDialog
        assessmentId={selectedId}
        onClose={() => setSelectedId(undefined)}
      />
    </section>
  )
}

export function StudentSessionHistory({ studentId }: { studentId: string }) {
  const { t, i18n } = useTranslation("common")
  const [page, setPage] = useState(0)
  const [selectedId, setSelectedId] = useState<string>()
  const result = useStudentSessionHistory(studentId, page)
  const onForbidden = useHistoryAccess(result.error)
  const sessions = result.data?.content ?? []
  return (
    <section
      className="space-y-3"
      aria-label={t("records.studentSessionHistory")}
    >
      <p className="text-muted-foreground text-sm">
        {t("records.historySummaryOnly")}
      </p>
      {result.isPending || result.isFetching ? (
        <LoadingState />
      ) : result.isError ? (
        <ErrorState
          title={t("records.historyError")}
          onRetry={() => void result.refetch()}
        />
      ) : sessions.length === 0 ? (
        <EmptyState title={t("records.noSessionHistory")} />
      ) : (
        <div className="divide-y rounded-md border">
          {sessions.map((session) => (
            <div
              key={session.id}
              className="flex flex-wrap items-center justify-between gap-3 p-3"
            >
              <div>
                <p className="font-medium">{session.topic}</p>
                <p className="text-muted-foreground text-sm">
                  {formatDate(session.sessionDate, i18n.language)} ·{" "}
                  {t(`records.sessionTypes.${session.sessionType}`)} ·{" "}
                  {session.participantIds?.length ?? 0}{" "}
                  {t("records.participantCountShort")}
                </p>
              </div>
              <Button
                size="sm"
                variant="outline"
                onClick={() => setSelectedId(session.id)}
              >
                {t("records.details")}
              </Button>
            </div>
          ))}
        </div>
      )}
      <HistoryPager
        page={page}
        totalPages={result.data?.totalPages}
        onPage={setPage}
      />
      <SessionDetailDialog
        sessionId={selectedId}
        onClose={() => setSelectedId(undefined)}
        onForbidden={() => {
          setSelectedId(undefined)
          onForbidden()
        }}
      />
    </section>
  )
}

function useHistoryAccess(error: unknown) {
  const client = useQueryClient()
  const navigate = useNavigate()
  const onForbidden = useCallback(() => {
    client.removeQueries({ queryKey: assessmentKeys.all })
    client.removeQueries({ queryKey: sessionKeys.all })
    client.removeQueries({ queryKey: studentKeys.all })
    navigate("/forbidden", { replace: true })
  }, [client, navigate])
  useEffect(() => {
    if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
  }, [error, onForbidden])
  return onForbidden
}

function HistoryPager({
  page,
  totalPages,
  onPage,
}: {
  page: number
  totalPages?: number
  onPage: (page: number) => void
}) {
  const { t } = useTranslation("common")
  const pages = totalPages ?? 0
  if (pages <= 1) return null
  return (
    <div className="flex items-center justify-between gap-2">
      <Button
        size="sm"
        variant="outline"
        disabled={page <= 0}
        onClick={() => onPage(Math.max(0, page - 1))}
      >
        {t("actions.previous")}
      </Button>
      <span aria-live="polite" className="text-muted-foreground text-sm">
        {t("forms.pageOf", { current: page + 1, total: pages })}
      </span>
      <Button
        size="sm"
        variant="outline"
        disabled={page + 1 >= pages}
        onClick={() => onPage(Math.min(pages - 1, page + 1))}
      >
        {t("actions.next")}
      </Button>
    </div>
  )
}

function formatDate(value?: string, locale = "ro") {
  if (!value) return "—"
  const date = new Date(`${value}T12:00:00`)
  return Number.isNaN(date.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale).format(date)
}
