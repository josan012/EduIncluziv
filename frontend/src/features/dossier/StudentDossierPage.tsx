import { useQueryClient } from "@tanstack/react-query"
import { type ReactNode, useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import {
  assessmentKeys,
  useAssessment,
} from "@/features/assessments/assessmentQueries"
import type { DocumentMetadata } from "@/features/documents/documentApi"
import {
  documentApi,
  savePrivateDocument,
} from "@/features/documents/documentApi"
import {
  documentKeys,
  useDocumentMetadata,
} from "@/features/documents/documentQueries"
import {
  DocumentScanStatusBadge,
  DocumentStatusBadge,
} from "@/features/documents/DocumentStatusIndicators"
import {
  clearDossierStudent,
  peekDossierStudent,
} from "@/features/dossier/dossierNavigation"
import {
  dossierKeys,
  useStudentDossier,
} from "@/features/dossier/dossierQueries"
import {
  educationPlanKeys,
  useEducationPlan,
} from "@/features/education-plans/educationPlanQueries"
import {
  sessionKeys,
  useProfessionalSession,
} from "@/features/sessions/sessionQueries"
import type { components } from "@/shared/api/generated/schema"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { formatStudentName } from "@/shared/lib/personName"
import { Alert, AlertDescription } from "@/shared/ui/alert"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"

type Assessment = components["schemas"]["AssessmentResponse"]
type ProfessionalSession = components["schemas"]["ProfessionalSessionResponse"]
type EducationPlan = components["schemas"]["EducationPlanResponse"]
type DossierActivity = components["schemas"]["DossierActivityItem"]

type DossierRecord =
  | { kind: "assessment"; id: string }
  | { kind: "session"; id: string }
  | { kind: "plan"; id: string }
  | { kind: "document"; id: string }

export function StudentDossierPage() {
  const { t, i18n } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [studentId] = useState<string | undefined>(peekDossierStudent)
  const [page, setPage] = useState(0)
  const [selectedRecord, setSelectedRecord] = useState<DossierRecord>()
  const [downloadingId, setDownloadingId] = useState<string>()
  const [downloadError, setDownloadError] = useState(false)
  const dossier = useStudentDossier(studentId, page)

  useEffect(() => {
    clearDossierStudent()
  }, [])

  useEffect(
    () => () => client.removeQueries({ queryKey: dossierKeys.all }),
    [client],
  )

  useEffect(() => {
    if (!selectedRecord) return
    const queryKey = recordDetailKey(selectedRecord)
    return () => {
      client.removeQueries({ queryKey, exact: true })
    }
  }, [client, selectedRecord])

  const clearProtectedData = useCallback(() => {
    const roots = new Set([
      "student-dossier",
      "students",
      "assessments",
      "professional-sessions",
      "education-plans",
      "documents",
    ])
    client.removeQueries({
      predicate: (query) =>
        typeof query.queryKey[0] === "string" && roots.has(query.queryKey[0]),
    })
  }, [client])

  const onForbidden = useCallback(() => {
    clearProtectedData()
    navigate("/forbidden", { replace: true })
  }, [clearProtectedData, navigate])

  const onNotFound = useCallback(() => {
    clearProtectedData()
    navigate("/not-found", { replace: true })
  }, [clearProtectedData, navigate])

  useEffect(() => {
    if (!(dossier.error instanceof ApiError)) return
    if (dossier.error.kind === "forbidden") onForbidden()
    else if (dossier.error.kind === "notFound") onNotFound()
  }, [dossier.error, onForbidden, onNotFound])

  const data = dossier.data
  const assessments = data?.assessments?.items ?? []
  const sessions = data?.sessions?.items ?? []
  const plans = data?.educationPlans?.items ?? []
  const documents = data?.documents?.items ?? []
  const activity = data?.activity ?? []
  const hasMore = Boolean(
    data?.assessments?.hasMore ||
    data?.sessions?.hasMore ||
    data?.educationPlans?.hasMore ||
    data?.documents?.hasMore,
  )

  function closeRecord() {
    if (selectedRecord) {
      const key = recordDetailKey(selectedRecord)
      client.removeQueries({ queryKey: key, exact: true })
    }
    setSelectedRecord(undefined)
  }

  async function downloadDocument(document: DocumentMetadata) {
    if (
      !document.id ||
      document.status !== "AVAILABLE" ||
      document.scanStatus !== "CLEAN"
    )
      return
    setDownloadingId(document.id)
    setDownloadError(false)
    try {
      const downloaded = await documentApi.download(document.id)
      savePrivateDocument(downloaded, document.originalFilename ?? "document")
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
      else if (error instanceof ApiError && error.kind === "notFound")
        onNotFound()
      else setDownloadError(true)
    } finally {
      setDownloadingId(undefined)
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title={t("dossier.title")}
        description={t("dossier.description")}
        actions={
          <Button
            type="button"
            variant="outline"
            onClick={() => navigate("/students", { replace: true })}
          >
            {t("actions.back")}
          </Button>
        }
      />
      {!studentId && (
        <EmptyState
          title={t("dossier.noSelection")}
          description={t("dossier.selectFromRegistry")}
        />
      )}
      {studentId && (dossier.isPending || dossier.isFetching) && (
        <LoadingState />
      )}
      {studentId && dossier.isError && (
        <ErrorState
          description={t("dossier.loadError")}
          onRetry={() => void dossier.refetch()}
        />
      )}
      {data?.student && !dossier.isError && !dossier.isFetching && (
        <div className="space-y-5">
          <Card>
            <CardHeader>
              <CardTitle>{t("dossier.generalInformation")}</CardTitle>
            </CardHeader>
            <CardContent className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
              <SummaryValue
                label={t("students.name")}
                value={formatStudentName(
                  data.student.lastName,
                  data.student.firstName,
                )}
              />
              <SummaryValue
                label={t("students.registrationCode")}
                value={data.student.registrationCode}
              />
              <SummaryValue
                label={t("students.dateOfBirth")}
                value={formatDate(data.student.dateOfBirth, i18n.language)}
              />
              <SummaryValue
                label={t("students.schoolClass")}
                value={data.student.schoolClassName}
              />
              <SummaryValue
                label={t("educationPlans.academicYear")}
                value={data.student.academicYear}
              />
              <div className="space-y-1">
                <p className="text-muted-foreground">{t("students.status")}</p>
                <Badge variant="outline">
                  {data.student.status
                    ? t(`students.statuses.${data.student.status}`)
                    : t("students.statusUnknown")}
                </Badge>
              </div>
            </CardContent>
          </Card>

          <Alert>
            <AlertDescription>
              {t("dossier.boundedSectionsNotice")}
            </AlertDescription>
          </Alert>
          {downloadError && (
            <p role="alert" className="text-destructive text-sm">
              {t("documents.downloadError")}
            </p>
          )}

          <div className="grid min-w-0 gap-4 xl:grid-cols-2">
            <DossierSection title={t("dossier.assessments")}>
              <SectionList
                empty={t("dossier.noAssessments")}
                count={data.assessments?.totalItems}
                items={assessments}
                render={(assessment) => (
                  <SummaryRow
                    key={assessment.id}
                    title={
                      assessment.assessmentType
                        ? t(
                            `records.assessmentTypes.${assessment.assessmentType}`,
                          )
                        : t("dossier.record")
                    }
                    subtitle={formatDate(
                      assessment.assessmentDate,
                      i18n.language,
                    )}
                    action={
                      assessment.id ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            setSelectedRecord({
                              kind: "assessment",
                              id: assessment.id!,
                            })
                          }
                        >
                          {t("dossier.openDetails")}
                        </Button>
                      ) : undefined
                    }
                  />
                )}
              />
            </DossierSection>

            <DossierSection title={t("dossier.sessions")}>
              <SectionList
                empty={t("dossier.noSessions")}
                count={data.sessions?.totalItems}
                items={sessions}
                render={(session) => (
                  <SummaryRow
                    key={session.id}
                    title={
                      session.sessionType
                        ? t(`records.sessionTypes.${session.sessionType}`)
                        : t("dossier.record")
                    }
                    subtitle={`${formatDate(session.sessionDate, i18n.language)} · ${session.activityType ? t(`records.activityTypes.${session.activityType}`) : t("dossier.record")}`}
                    action={
                      session.id ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            setSelectedRecord({
                              kind: "session",
                              id: session.id!,
                            })
                          }
                        >
                          {t("dossier.openDetails")}
                        </Button>
                      ) : undefined
                    }
                  />
                )}
              />
            </DossierSection>

            <DossierSection title={t("dossier.educationPlans")}>
              <SectionList
                empty={t("dossier.noPlans")}
                count={data.educationPlans?.totalItems}
                items={plans}
                render={(plan) => (
                  <SummaryRow
                    key={plan.id}
                    title={plan.title ?? t("dossier.record")}
                    subtitle={`${plan.academicYear ?? "—"} · ${plan.status ? t(`educationPlans.statuses.${plan.status}`) : t("dossier.record")}`}
                    action={
                      plan.id ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            setSelectedRecord({ kind: "plan", id: plan.id! })
                          }
                        >
                          {t("dossier.openDetails")}
                        </Button>
                      ) : undefined
                    }
                  />
                )}
              />
            </DossierSection>

            <DossierSection
              title={t("dossier.documents")}
              action={
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => navigate("/documents")}
                >
                  {t("dossier.manageDocuments")}
                </Button>
              }
            >
              <SectionList
                empty={t("dossier.noDocuments")}
                count={data.documents?.totalItems}
                items={documents}
                render={(document) => (
                  <SummaryRow
                    key={document.id}
                    title={document.originalFilename ?? t("dossier.record")}
                    subtitle={
                      document.category
                        ? t(`documents.categories.${document.category}`)
                        : t("dossier.record")
                    }
                    status={
                      <div className="flex flex-wrap gap-1">
                        <DocumentStatusBadge status={document.status} />
                        <DocumentScanStatusBadge status={document.scanStatus} />
                      </div>
                    }
                    action={
                      document.id ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            setSelectedRecord({
                              kind: "document",
                              id: document.id!,
                            })
                          }
                        >
                          {t("dossier.openDetails")}
                        </Button>
                      ) : undefined
                    }
                  />
                )}
              />
            </DossierSection>

            <DossierSection title={t("dossier.recentActivity")}>
              {activity.length === 0 ? (
                <p className="text-muted-foreground text-sm">
                  {t("dossier.noActivity")}
                </p>
              ) : (
                <ol className="divide-y">
                  {activity.map((item, index) => (
                    <ActivityRow
                      key={`${item.resourceType}-${item.resourceId ?? index}`}
                      item={item}
                      assessments={assessments}
                      sessions={sessions}
                      plans={plans}
                      documents={documents}
                      onOpen={setSelectedRecord}
                    />
                  ))}
                </ol>
              )}
              <p className="text-muted-foreground pt-2 text-xs">
                {t("dossier.activityBoundedNote")}
              </p>
            </DossierSection>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 border-t pt-4">
            <Button
              type="button"
              size="sm"
              variant="outline"
              disabled={page <= 0 || dossier.isFetching}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              {t("actions.previous")}
            </Button>
            <span aria-live="polite" className="text-muted-foreground text-sm">
              {t("dossier.sectionPage", { page: page + 1, size: 10 })}
            </span>
            <Button
              type="button"
              size="sm"
              variant="outline"
              disabled={!hasMore || dossier.isFetching}
              onClick={() => setPage((current) => current + 1)}
            >
              {t("dossier.nextSections")}
            </Button>
          </div>
        </div>
      )}

      <DossierRecordDetailDialog
        record={selectedRecord}
        downloadingId={downloadingId}
        onClose={closeRecord}
        onForbidden={onForbidden}
        onNotFound={onNotFound}
        onDownload={downloadDocument}
      />
    </PageContainer>
  )
}

function DossierSection({
  title,
  action,
  children,
}: {
  title: string
  action?: ReactNode
  children: ReactNode
}) {
  return (
    <Card className="min-w-0">
      <CardHeader className="flex-row items-center justify-between gap-2">
        <CardTitle>{title}</CardTitle>
        {action}
      </CardHeader>
      <CardContent>{children}</CardContent>
    </Card>
  )
}

function SectionList<T>({
  empty,
  count,
  items,
  render,
}: {
  empty: string
  count?: number
  items: T[]
  render: (item: T) => React.ReactNode
}) {
  const { t } = useTranslation("common")
  if (items.length === 0)
    return <p className="text-muted-foreground text-sm">{empty}</p>
  return (
    <>
      <p className="text-muted-foreground mb-2 text-xs">
        {t("dossier.loadedOf", {
          loaded: items.length,
          total: count ?? items.length,
        })}
      </p>
      <ol className="divide-y">{items.map(render)}</ol>
    </>
  )
}

function SummaryRow({
  title,
  subtitle,
  status,
  action,
}: {
  title: string
  subtitle: string
  status?: ReactNode
  action?: ReactNode
}) {
  return (
    <li className="flex min-w-0 flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0">
      <div className="min-w-0 space-y-1">
        <p className="text-sm font-medium break-words">{title}</p>
        <p className="text-muted-foreground text-xs">{subtitle}</p>
        {status}
      </div>
      {action}
    </li>
  )
}

function ActivityRow({
  item,
  assessments,
  sessions,
  plans,
  documents,
  onOpen,
}: {
  item: DossierActivity
  assessments: Assessment[]
  sessions: ProfessionalSession[]
  plans: EducationPlan[]
  documents: DocumentMetadata[]
  onOpen: (record: DossierRecord) => void
}) {
  const { t, i18n } = useTranslation("common")
  const type = item.resourceType
  const id = item.resourceId
  let record: DossierRecord | undefined
  if (
    id &&
    type === "ASSESSMENT" &&
    assessments.some((value) => value.id === id)
  )
    record = { kind: "assessment", id }
  else if (
    id &&
    type === "SESSION" &&
    sessions.some((value) => value.id === id)
  )
    record = { kind: "session", id }
  else if (
    id &&
    type === "EDUCATION_PLAN" &&
    plans.some((value) => value.id === id)
  )
    record = { kind: "plan", id }
  else if (
    id &&
    type === "DOCUMENT" &&
    documents.some((value) => value.id === id)
  )
    record = { kind: "document", id }

  const label =
    type === "ASSESSMENT"
      ? t("dossier.activityTypes.ASSESSMENT")
      : type === "SESSION"
        ? t("dossier.activityTypes.SESSION")
        : type === "EDUCATION_PLAN"
          ? t("dossier.activityTypes.EDUCATION_PLAN")
          : type === "DOCUMENT"
            ? t("dossier.activityTypes.DOCUMENT")
            : t("dossier.activityTypes.OTHER")

  return (
    <li className="flex flex-wrap items-center justify-between gap-2 py-3 first:pt-0 last:pb-0">
      <div>
        <p className="text-sm font-medium">{label}</p>
        <p className="text-muted-foreground text-xs">
          {formatDate(item.date, i18n.language)}
        </p>
      </div>
      {record && (
        <Button
          type="button"
          size="sm"
          variant="outline"
          onClick={() => {
            if (record) onOpen(record)
          }}
        >
          {t("dossier.openDetails")}
        </Button>
      )}
    </li>
  )
}

function SummaryValue({ label, value }: { label: string; value?: string }) {
  return (
    <div className="min-w-0 space-y-1">
      <p className="text-muted-foreground">{label}</p>
      <p className="font-medium break-words">{value || "—"}</p>
    </div>
  )
}

function DossierRecordDetailDialog({
  record,
  downloadingId,
  onClose,
  onForbidden,
  onNotFound,
  onDownload,
}: {
  record?: DossierRecord
  downloadingId?: string
  onClose: () => void
  onForbidden: () => void
  onNotFound: () => void
  onDownload: (document: DocumentMetadata) => void
}) {
  const { t, i18n } = useTranslation("common")
  const assessment = useAssessment(
    record?.kind === "assessment" ? record.id : undefined,
  )
  const session = useProfessionalSession(
    record?.kind === "session" ? record.id : undefined,
  )
  const plan = useEducationPlan(record?.kind === "plan" ? record.id : undefined)
  const document = useDocumentMetadata(
    record?.kind === "document" ? record.id : undefined,
  )
  const activeQuery =
    record?.kind === "assessment"
      ? assessment
      : record?.kind === "session"
        ? session
        : record?.kind === "plan"
          ? plan
          : record?.kind === "document"
            ? document
            : undefined

  useEffect(() => {
    if (!(activeQuery?.error instanceof ApiError)) return
    if (activeQuery.error.kind === "forbidden") onForbidden()
    else if (activeQuery.error.kind === "notFound") onNotFound()
  }, [activeQuery?.error, onForbidden, onNotFound])

  const title =
    record?.kind === "assessment"
      ? t("dossier.assessmentDetails")
      : record?.kind === "session"
        ? t("dossier.sessionDetails")
        : record?.kind === "plan"
          ? t("dossier.planDetails")
          : t("dossier.documentDetails")

  return (
    <Dialog open={Boolean(record)} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{t("dossier.detailPrivacy")}</DialogDescription>
        </DialogHeader>
        {record && activeQuery?.isPending && <LoadingState />}
        {record && activeQuery?.isError && (
          <ErrorState description={t("dossier.detailError")} />
        )}
        {record?.kind === "assessment" &&
          assessment.data &&
          !assessment.isFetching && (
            <dl className="grid gap-3 text-sm sm:grid-cols-2">
              <SummaryValue
                label={t("records.assessmentType")}
                value={
                  assessment.data.assessmentType
                    ? t(
                        `records.assessmentTypes.${assessment.data.assessmentType}`,
                      )
                    : undefined
                }
              />
              <SummaryValue
                label={t("records.assessmentDate")}
                value={formatDate(
                  assessment.data.assessmentDate,
                  i18n.language,
                )}
              />
              <FullWidthValue
                label={t("records.results")}
                value={assessment.data.results}
              />
              <FullWidthValue
                label={t("records.professionalObservations")}
                value={assessment.data.professionalObservations}
              />
              <FullWidthValue
                label={t("records.recommendations")}
                value={assessment.data.recommendations}
              />
            </dl>
          )}
        {record?.kind === "session" && session.data && !session.isFetching && (
          <dl className="grid gap-3 text-sm sm:grid-cols-2">
            <SummaryValue
              label={t("records.sessionType")}
              value={
                session.data.sessionType
                  ? t(`records.sessionTypes.${session.data.sessionType}`)
                  : undefined
              }
            />
            <SummaryValue
              label={t("records.activityType")}
              value={
                session.data.activityType
                  ? t(`records.activityTypes.${session.data.activityType}`)
                  : undefined
              }
            />
            <SummaryValue
              label={t("records.sessionDate")}
              value={formatDate(session.data.sessionDate, i18n.language)}
            />
            <SummaryValue
              label={t("records.durationMinutes")}
              value={
                session.data.durationMinutes == null
                  ? undefined
                  : String(session.data.durationMinutes)
              }
            />
            <FullWidthValue
              label={t("records.topic")}
              value={session.data.topic}
            />
            <FullWidthValue
              label={t("records.description")}
              value={session.data.description}
            />
            <FullWidthValue
              label={t("records.professionalObservations")}
              value={session.data.professionalObservations}
            />
          </dl>
        )}
        {record?.kind === "plan" && plan.data && !plan.isFetching && (
          <dl className="grid gap-3 text-sm sm:grid-cols-2">
            <SummaryValue
              label={t("educationPlans.title")}
              value={plan.data.title}
            />
            <SummaryValue
              label={t("educationPlans.status")}
              value={
                plan.data.status
                  ? t(`educationPlans.statuses.${plan.data.status}`)
                  : undefined
              }
            />
            <SummaryValue
              label={t("educationPlans.academicYear")}
              value={plan.data.academicYear}
            />
            <SummaryValue
              label={t("educationPlans.type")}
              value={
                plan.data.planType
                  ? t(`educationPlans.types.${plan.data.planType}`)
                  : undefined
              }
            />
            <FullWidthValue
              label={t("educationPlans.description")}
              value={plan.data.description}
            />
          </dl>
        )}
        {record?.kind === "document" &&
          document.data &&
          !document.isFetching && (
            <div className="space-y-4">
              <dl className="grid gap-3 text-sm sm:grid-cols-2">
                <SummaryValue
                  label={t("documents.filename")}
                  value={document.data.originalFilename}
                />
                <SummaryValue
                  label={t("documents.category")}
                  value={
                    document.data.category
                      ? t(`documents.categories.${document.data.category}`)
                      : undefined
                  }
                />
                <div className="space-y-1">
                  <p className="text-muted-foreground">
                    {t("documents.lifecycle")}
                  </p>
                  <DocumentStatusBadge status={document.data.status} />
                </div>
                <div className="space-y-1">
                  <p className="text-muted-foreground">
                    {t("documents.scanStatus")}
                  </p>
                  <DocumentScanStatusBadge status={document.data.scanStatus} />
                </div>
              </dl>
              {document.data.status === "AVAILABLE" &&
                document.data.scanStatus === "CLEAN" && (
                  <Button
                    type="button"
                    disabled={downloadingId === document.data.id}
                    onClick={() => {
                      if (document.data) onDownload(document.data)
                    }}
                  >
                    {downloadingId === document.data.id
                      ? t("documents.downloading")
                      : t("documents.download")}
                  </Button>
                )}
              {!(
                document.data.status === "AVAILABLE" &&
                document.data.scanStatus === "CLEAN"
              ) && (
                <p className="text-muted-foreground text-sm" role="status">
                  {t("documents.downloadUnavailable")}
                </p>
              )}
            </div>
          )}
      </DialogContent>
    </Dialog>
  )
}

function FullWidthValue({ label, value }: { label: string; value?: string }) {
  if (!value) return null
  return (
    <div className="space-y-1 sm:col-span-2">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="break-words whitespace-pre-wrap">{value}</dd>
    </div>
  )
}

function recordDetailKey(record: DossierRecord) {
  switch (record.kind) {
    case "assessment":
      return assessmentKeys.detail(record.id)
    case "session":
      return sessionKeys.detail(record.id)
    case "plan":
      return educationPlanKeys.detail(record.id)
    case "document":
      return documentKeys.detail(record.id)
  }
}

function formatDate(value: string | undefined, locale: string) {
  if (!value) return "—"
  const date = new Date(`${value}T00:00:00`)
  return Number.isNaN(date.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale, { dateStyle: "medium" }).format(date)
}
