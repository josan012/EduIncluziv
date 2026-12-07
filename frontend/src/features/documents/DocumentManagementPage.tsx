import { useQueryClient } from "@tanstack/react-query"
import axios from "axios"
import { useCallback, useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { assessmentKeys } from "@/features/assessments/assessmentQueries"
import { useAuth } from "@/features/auth/AuthProvider"
import {
  documentApi,
  documentCategories,
  type DocumentCategory,
  type DocumentMetadata,
  savePrivateDocument,
} from "@/features/documents/documentApi"
import { DocumentMetadataDialog } from "@/features/documents/DocumentMetadataDialog"
import {
  documentKeys,
  useArchiveDocumentMutation,
  useManualReleaseDocumentMutation,
  useStudentDocuments,
  useUploadDocumentMutation,
} from "@/features/documents/documentQueries"
import {
  DocumentScanStatusBadge,
  DocumentStatusBadge,
} from "@/features/documents/DocumentStatusIndicators"
import { PrivateFileUploadField } from "@/features/documents/PrivateFileUploadField"
import { dossierKeys } from "@/features/dossier/dossierQueries"
import { educationPlanKeys } from "@/features/education-plans/educationPlanQueries"
import { sessionKeys } from "@/features/sessions/sessionQueries"
import {
  AuthorizedStudentPicker,
  type StudentOption,
} from "@/features/students/AuthorizedStudentPicker"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { FormField } from "@/shared/components/FormField"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
import { Alert, AlertDescription } from "@/shared/ui/alert"
import { Button } from "@/shared/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card"

const maximumFileBytes = 10_485_760
const pageSize = 25

export function DocumentManagementPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const client = useQueryClient()
  const navigate = useNavigate()
  const [selected, setSelected] = useState<StudentOption[]>([])
  const [page, setPage] = useState(0)
  const [categoryFilter, setCategoryFilter] = useState<DocumentCategory | "">(
    "",
  )
  const [category, setCategory] = useState<DocumentCategory>("STUDENT_RECORD")
  const [file, setFile] = useState<File>()
  const [fileInputVersion, setFileInputVersion] = useState(0)
  const [fileError, setFileError] = useState<string>()
  const [uploadError, setUploadError] = useState<string>()
  const [feedback, setFeedback] = useState<string>()
  const [progress, setProgress] = useState<number>()
  const [uploadController, setUploadController] =
    useState<AbortController | null>(null)
  const [selectedDocument, setSelectedDocument] = useState<DocumentMetadata>()
  const [downloadingId, setDownloadingId] = useState<string>()
  const [downloadError, setDownloadError] = useState<string>()
  const [archiveError, setArchiveError] = useState<string>()
  const [releaseError, setReleaseError] = useState<string>()
  const upload = useUploadDocumentMutation()
  const archive = useArchiveDocumentMutation()
  const manualRelease = useManualReleaseDocumentMutation()
  const studentId = selected[0]?.id
  const documents = useStudentDocuments(studentId, page, pageSize)
  const content = documents.data?.content ?? []
  const visibleDocuments = categoryFilter
    ? content.filter((item) => item.category === categoryFilter)
    : content

  const clearProtectedRecordData = useCallback(() => {
    client.removeQueries({ queryKey: documentKeys.all })
    client.removeQueries({ queryKey: dossierKeys.all })
    client.removeQueries({ queryKey: studentKeys.all })
    client.removeQueries({ queryKey: assessmentKeys.all })
    client.removeQueries({ queryKey: sessionKeys.all })
    client.removeQueries({ queryKey: educationPlanKeys.all })
  }, [client])

  const onForbidden = useCallback(() => {
    clearProtectedRecordData()
    navigate("/forbidden", { replace: true })
  }, [clearProtectedRecordData, navigate])

  const onNotFound = useCallback(() => {
    clearProtectedRecordData()
    navigate("/not-found", { replace: true })
  }, [clearProtectedRecordData, navigate])

  useEffect(() => {
    if (!studentId) return
    if (documents.data?.totalPages == null) return
    const lastPage = Math.max(0, documents.data.totalPages - 1)
    // Reconcile a page after archival changes the server's page count.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (page > lastPage) setPage(lastPage)
  }, [documents.data?.totalPages, page, studentId])

  useEffect(() => {
    if (!(documents.error instanceof ApiError)) return
    if (documents.error.kind === "forbidden") onForbidden()
    else if (documents.error.kind === "notFound") onNotFound()
  }, [documents.error, onForbidden, onNotFound])

  function validateFile(candidate?: File) {
    if (!candidate) return t("documents.selectFile")
    if (candidate.size <= 0 || candidate.size > maximumFileBytes)
      return t("documents.fileSizeError")
    const normalizedName = candidate.name.trim()
    if (
      candidate.name.length > 255 ||
      /[\\/]/.test(candidate.name) ||
      containsControlCharacters(candidate.name) ||
      normalizedName === "." ||
      normalizedName === ".." ||
      !/^[\p{L}\p{N}][\p{L}\p{N} _().-]{0,250}\.[A-Za-z0-9]{1,10}$/u.test(
        normalizedName,
      )
    )
      return t("documents.filenameError")
    if (!/\.(pdf|jpe?g|png)$/i.test(normalizedName))
      return t("documents.fileTypeError")
    return undefined
  }

  function handleFileChange(candidate?: File) {
    setFile(candidate)
    setFileError(candidate ? validateFile(candidate) : undefined)
    setUploadError(undefined)
    setFeedback(undefined)
    setProgress(undefined)
  }

  function submitUpload() {
    const validationError = validateFile(file)
    if (validationError) {
      setFileError(validationError)
      return
    }
    if (!studentId || !file) return
    setUploadError(undefined)
    setFeedback(undefined)
    setProgress(0)
    const controller = new AbortController()
    setUploadController(controller)
    upload.mutate(
      {
        studentId,
        category,
        file,
        signal: controller.signal,
        onProgress: (event) => {
          if (event.percent != null)
            setProgress(Math.max(0, Math.min(100, Math.round(event.percent))))
        },
      },
      {
        onSuccess: (created) => {
          setFile(undefined)
          setFileError(undefined)
          setFileInputVersion((version) => version + 1)
          setProgress(100)
          setFeedback(
            created.status === "QUARANTINED" &&
              created.scanStatus === "NOT_SCANNED"
              ? t("documents.uploadQuarantined")
              : t("documents.uploadComplete"),
          )
          setPage(0)
        },
        onError: (error) => {
          if (axios.isCancel(error)) {
            setFeedback(t("documents.uploadCancelled"))
            return
          }
          setUploadError(uploadErrorMessage(error, t))
        },
        onSettled: () => setUploadController(null),
      },
    )
  }

  async function downloadDocument(document: DocumentMetadata) {
    if (
      !document.id ||
      document.status !== "AVAILABLE" ||
      document.scanStatus !== "CLEAN"
    )
      return
    setDownloadingId(document.id)
    setDownloadError(undefined)
    try {
      const downloaded = await documentApi.download(document.id)
      savePrivateDocument(downloaded, document.originalFilename ?? "document")
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") onForbidden()
      else if (error instanceof ApiError && error.kind === "notFound")
        onNotFound()
      else setDownloadError(t("documents.downloadError"))
    } finally {
      setDownloadingId(undefined)
    }
  }

  function archiveDocument(document: DocumentMetadata) {
    if (!document.id || !studentId) return
    setArchiveError(undefined)
    archive.mutate(
      { documentId: document.id, studentId },
      {
        onSuccess: () => setFeedback(t("documents.archiveComplete")),
        onError: (error) => {
          if (error instanceof ApiError && error.kind === "forbidden")
            onForbidden()
          else if (error instanceof ApiError && error.kind === "notFound")
            onNotFound()
          else setArchiveError(t("documents.archiveError"))
        },
      },
    )
  }

  function releaseDocument(document: DocumentMetadata) {
    if (!document.id || !studentId) return
    setReleaseError(undefined)
    manualRelease.mutate(
      { documentId: document.id, studentId },
      {
        onSuccess: (released) => {
          if (selectedDocument?.id === released.id)
            setSelectedDocument(released)
          setFeedback(t("documents.manualReleaseComplete"))
        },
        onError: (error) => {
          if (error instanceof ApiError && error.kind === "forbidden")
            onForbidden()
          else if (
            error instanceof ApiError &&
            error.kind === "notFound" &&
            error.code === "DOCUMENT_NOT_FOUND"
          )
            onNotFound()
          else if (error instanceof ApiError && error.kind === "notFound")
            setReleaseError(t("documents.manualReleaseUnavailable"))
          else setReleaseError(t("documents.manualReleaseError"))
        },
      },
    )
  }

  const locale = i18n.language
  const actorId = user?.id

  return (
    <PageContainer>
      <PageHeader
        title={t("documents.title")}
        description={t("documents.description")}
      />

      <Card>
        <CardHeader>
          <CardTitle>{t("documents.studentSelection")}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          <AuthorizedStudentPicker
            id="document-student-picker"
            selected={selected}
            disabled={
              upload.isPending || Boolean(downloadingId) || archive.isPending
            }
            onChange={(next) => {
              const nextSelected = next.slice(0, 1)
              if (nextSelected[0]?.id !== studentId) {
                setFile(undefined)
                setFileInputVersion((version) => version + 1)
                setFileError(undefined)
                setUploadError(undefined)
                setProgress(undefined)
                setSelectedDocument(undefined)
                setDownloadError(undefined)
                setArchiveError(undefined)
              }
              setSelected(nextSelected)
              setPage(0)
              setCategoryFilter("")
              setFeedback(undefined)
            }}
            onForbidden={onForbidden}
          />
          {!studentId && (
            <p className="text-muted-foreground text-sm">
              {t("documents.chooseAssignedStudent")}
            </p>
          )}
        </CardContent>
      </Card>

      {studentId && (
        <>
          <Card>
            <CardHeader>
              <CardTitle>{t("documents.uploadTitle")}</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <Alert>
                <AlertDescription>
                  {t("documents.scanningLimitNotice")}
                </AlertDescription>
              </Alert>
              <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_minmax(12rem,0.7fr)]">
                <PrivateFileUploadField
                  key={fileInputVersion}
                  file={file}
                  onFileChange={handleFileChange}
                  error={fileError}
                  disabled={upload.isPending}
                  progress={upload.isPending ? progress : undefined}
                />
                <FormField
                  id="document-category"
                  label={t("documents.category")}
                  required
                >
                  <select
                    id="document-category"
                    className="border-input bg-background focus-visible:ring-ring h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:outline-none"
                    value={category}
                    disabled={upload.isPending}
                    onChange={(event) =>
                      setCategory(event.currentTarget.value as DocumentCategory)
                    }
                  >
                    {documentCategories.map((item) => (
                      <option key={item} value={item}>
                        {t(`documents.categories.${item}`)}
                      </option>
                    ))}
                  </select>
                </FormField>
              </div>
              {uploadError && (
                <p role="alert" className="text-destructive text-sm">
                  {uploadError}
                </p>
              )}
              {feedback && (
                <p role="status" className="text-sm">
                  {feedback}
                </p>
              )}
              <div className="flex flex-wrap gap-2">
                <Button
                  type="button"
                  disabled={!file || Boolean(fileError) || upload.isPending}
                  onClick={submitUpload}
                >
                  {upload.isPending
                    ? t("documents.uploading")
                    : t("documents.uploadAction")}
                </Button>
                {upload.isPending && uploadController && (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => uploadController.abort()}
                  >
                    {t("documents.cancelUpload")}
                  </Button>
                )}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="gap-4 sm:flex-row sm:items-end sm:justify-between">
              <div className="space-y-1">
                <CardTitle>{t("documents.listTitle")}</CardTitle>
                <p className="text-muted-foreground text-sm">
                  {t("documents.categoryPageFilterNotice")}
                </p>
              </div>
              <div className="w-full sm:max-w-xs">
                <FormField
                  id="document-category-filter"
                  label={t("documents.filterCategory")}
                >
                  <select
                    id="document-category-filter"
                    className="border-input bg-background h-9 w-full rounded-md border px-3 text-sm"
                    value={categoryFilter}
                    onChange={(event) =>
                      setCategoryFilter(
                        event.currentTarget.value as DocumentCategory | "",
                      )
                    }
                  >
                    <option value="">{t("documents.allCategories")}</option>
                    {documentCategories.map((item) => (
                      <option key={item} value={item}>
                        {t(`documents.categories.${item}`)}
                      </option>
                    ))}
                  </select>
                </FormField>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              {downloadError && (
                <p role="alert" className="text-destructive text-sm">
                  {downloadError}
                </p>
              )}
              {archiveError && (
                <p role="alert" className="text-destructive text-sm">
                  {archiveError}
                </p>
              )}
              {releaseError && (
                <Alert variant="destructive" role="alert">
                  <AlertDescription>{releaseError}</AlertDescription>
                </Alert>
              )}
              {(documents.isPending || documents.isFetching) && (
                <LoadingState />
              )}
              {documents.isError && (
                <ErrorState
                  description={t("documents.listError")}
                  onRetry={() => void documents.refetch()}
                />
              )}
              {documents.isSuccess && content.length === 0 && (
                <p className="text-muted-foreground rounded-md border border-dashed p-6 text-sm">
                  {t("documents.empty")}
                </p>
              )}
              {documents.isSuccess &&
                content.length > 0 &&
                visibleDocuments.length === 0 && (
                  <p className="text-muted-foreground rounded-md border border-dashed p-6 text-sm">
                    {t("documents.noCategoryOnPage")}
                  </p>
                )}
              {documents.isSuccess && visibleDocuments.length > 0 && (
                <div className="overflow-x-auto rounded-md border">
                  <table className="w-full min-w-[52rem] text-left text-sm">
                    <caption className="sr-only">
                      {t("documents.listTitle")}
                    </caption>
                    <thead className="bg-muted/60 text-muted-foreground">
                      <tr>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.filename")}
                        </th>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.category")}
                        </th>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.uploadedAt")}
                        </th>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.lifecycle")}
                        </th>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.scanStatus")}
                        </th>
                        <th scope="col" className="p-3 font-medium">
                          {t("documents.actions")}
                        </th>
                      </tr>
                    </thead>
                    <tbody className="divide-y">
                      {visibleDocuments.map((document) => {
                        const downloadable =
                          document.status === "AVAILABLE" &&
                          document.scanStatus === "CLEAN"
                        const archivable =
                          document.uploadedByUserId === actorId &&
                          (document.status === "AVAILABLE" ||
                            document.status === "QUARANTINED")
                        const manuallyReleasable =
                          document.uploadedByUserId === actorId &&
                          document.status === "QUARANTINED" &&
                          document.scanStatus === "NOT_SCANNED"
                        return (
                          <tr key={document.id}>
                            <td className="max-w-64 p-3 font-medium break-all">
                              {document.originalFilename ??
                                t("documents.unknownFilename")}
                              <span className="text-muted-foreground mt-1 block text-xs font-normal">
                                {formatFileSize(document.fileSize)} ·{" "}
                                {document.mediaType}
                              </span>
                            </td>
                            <td className="p-3">
                              {document.category
                                ? t(`documents.categories.${document.category}`)
                                : t("documents.unknownStatus")}
                            </td>
                            <td className="p-3">
                              {formatTimestamp(document.createdAt, locale)}
                            </td>
                            <td className="p-3">
                              <DocumentStatusBadge status={document.status} />
                            </td>
                            <td className="p-3">
                              <DocumentScanStatusBadge
                                status={document.scanStatus}
                              />
                            </td>
                            <td className="p-3">
                              <div className="flex flex-wrap gap-2">
                                <Button
                                  type="button"
                                  size="sm"
                                  variant="outline"
                                  disabled={!document.id}
                                  onClick={() => setSelectedDocument(document)}
                                >
                                  {t("documents.metadata")}
                                </Button>
                                {downloadable && document.id && (
                                  <Button
                                    type="button"
                                    size="sm"
                                    disabled={downloadingId === document.id}
                                    onClick={() =>
                                      void downloadDocument(document)
                                    }
                                  >
                                    {downloadingId === document.id
                                      ? t("documents.downloading")
                                      : t("documents.download")}
                                  </Button>
                                )}
                                {archivable && document.id && (
                                  <ConfirmationDialog
                                    trigger={
                                      <Button
                                        type="button"
                                        size="sm"
                                        variant="destructive"
                                        disabled={archive.isPending}
                                      >
                                        {t("documents.archive")}
                                      </Button>
                                    }
                                    title={t("documents.archiveTitle")}
                                    description={t(
                                      "documents.archiveDescription",
                                    )}
                                    destructive
                                    onConfirm={() => archiveDocument(document)}
                                  />
                                )}
                                {manuallyReleasable && document.id && (
                                  <ConfirmationDialog
                                    trigger={
                                      <Button
                                        type="button"
                                        size="sm"
                                        variant="outline"
                                        disabled={manualRelease.isPending}
                                      >
                                        {t("documents.manualRelease")}
                                      </Button>
                                    }
                                    title={t("documents.manualReleaseTitle")}
                                    description={t(
                                      "documents.manualReleaseDescription",
                                    )}
                                    onConfirm={() => releaseDocument(document)}
                                  />
                                )}
                                {!downloadable &&
                                  !archivable &&
                                  !manuallyReleasable && (
                                    <span className="text-muted-foreground text-xs">
                                      {t("documents.unavailable")}
                                    </span>
                                  )}
                              </div>
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
              )}
              {documents.data &&
                documents.data.totalPages != null &&
                documents.data.totalPages > 1 && (
                  <div className="flex items-center justify-between gap-3">
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      disabled={page <= 0 || documents.isFetching}
                      onClick={() =>
                        setPage((current) => Math.max(0, current - 1))
                      }
                    >
                      {t("actions.previous")}
                    </Button>
                    <span
                      aria-live="polite"
                      className="text-muted-foreground text-sm"
                    >
                      {t("forms.pageOf", {
                        current: (documents.data.number ?? page) + 1,
                        total: documents.data.totalPages,
                      })}
                    </span>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      disabled={
                        documents.data.number == null ||
                        documents.data.totalPages == null ||
                        documents.data.number + 1 >=
                          documents.data.totalPages ||
                        documents.isFetching
                      }
                      onClick={() => setPage((current) => current + 1)}
                    >
                      {t("actions.next")}
                    </Button>
                  </div>
                )}
            </CardContent>
          </Card>
        </>
      )}

      <DocumentMetadataDialog
        document={selectedDocument}
        onClose={() => setSelectedDocument(undefined)}
        onForbidden={onForbidden}
        onNotFound={onNotFound}
        onDownload={downloadDocument}
        downloadingId={downloadingId}
      />
    </PageContainer>
  )
}

function uploadErrorMessage(error: unknown, t: (key: string) => string) {
  if (!(error instanceof ApiError)) return t("documents.uploadNetworkError")
  if (error.kind === "forbidden") return t("documents.uploadForbidden")
  if (error.kind === "notFound") return t("documents.studentUnavailable")
  if (error.kind === "rateLimited") return t("documents.uploadRateLimited")
  if (error.status === 413 || error.code === "DOCUMENT_SIZE_NOT_ALLOWED")
    return t("documents.fileSizeError")
  if (
    error.code === "DOCUMENT_TYPE_NOT_ALLOWED" ||
    error.code === "DOCUMENT_CONTENT_MISMATCH"
  )
    return t("documents.fileTypeError")
  if (error.code === "DOCUMENT_FILENAME_NOT_ALLOWED")
    return t("documents.filenameError")
  return t("documents.uploadServerError")
}

function formatFileSize(size?: number) {
  if (size == null || !Number.isFinite(size)) return "—"
  if (size < 1_048_576) return `${Math.ceil(size / 1024)} KiB`
  return `${(size / 1_048_576).toFixed(1)} MiB`
}

function formatTimestamp(value?: string, locale = "ro") {
  return formatDateTime(value, locale) ?? "—"
}

function containsControlCharacters(value: string) {
  return Array.from(value).some((character) => {
    const code = character.charCodeAt(0)
    return code < 32 || code === 127
  })
}
