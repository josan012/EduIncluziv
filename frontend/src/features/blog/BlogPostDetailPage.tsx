import { useQueryClient } from "@tanstack/react-query"
import { Download, Pencil, Upload } from "lucide-react"
import { useCallback, useEffect, useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { Link, useNavigate, useParams } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import { blogApi, type BlogAttachment } from "@/features/blog/blogApi"
import { BlogImageGallery } from "@/features/blog/BlogImageGallery"
import {
  blogKeys,
  useArchiveBlogPost,
  useBlogAttachmentCatalog,
  useBlogPost,
  usePublishBlogPost,
  useUploadBlogAttachment,
} from "@/features/blog/blogQueries"
import { validateBlogAttachment } from "@/features/blog/blogSchemas"
import { blogHtmlToText } from "@/features/blog/blogText"
import { ApiError } from "@/shared/api/normalizeApiError"
import { savePrivateFile } from "@/shared/api/privateFiles"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatTimestamp as formatDateTime } from "@/shared/lib/dateTime"
import { Alert, AlertDescription } from "@/shared/ui/alert"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent } from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"

const pageSize = 25

export function BlogPostDetailPage() {
  const { t, i18n } = useTranslation("common")
  const { user } = useAuth()
  const { postId = "" } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const publish = usePublishBlogPost()
  const archive = useArchiveBlogPost()
  const post = useBlogPost(postId, !archive.isPending && !archive.isSuccess)
  const [pdfPage, setPdfPage] = useState(0)
  const [attachmentError, setAttachmentError] = useState<string>()
  const [actionError, setActionError] = useState<string>()
  const [actionNotice, setActionNotice] = useState<string>()
  const [uploadProgress, setUploadProgress] = useState<{
    completed: number
    total: number
  }>()
  const attachmentCatalog = useBlogAttachmentCatalog(
    postId,
    Boolean(post.data) && !archive.isPending && !archive.isSuccess,
  )
  const upload = useUploadBlogAttachment()
  const uploadForm = useForm<{ files: File[] }>({
    defaultValues: { files: [] },
  })
  const selectedFiles = useWatch({
    control: uploadForm.control,
    name: "files",
  })

  useEffect(() => {
    if (!(post.error instanceof ApiError)) return
    if (post.error.kind === "forbidden") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/forbidden", { replace: true })
    }
    if (post.error.kind === "notFound") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [client, navigate, post.error])

  useEffect(() => {
    if (!(attachmentCatalog.error instanceof ApiError)) return
    if (attachmentCatalog.error.kind === "forbidden") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/forbidden", { replace: true })
    }
    if (attachmentCatalog.error.kind === "notFound") {
      client.removeQueries({ queryKey: blogKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [attachmentCatalog.error, client, navigate])

  async function uploadFiles(files: File[]) {
    if (files.length === 0) return
    const invalid = files
      .map(validateBlogAttachment)
      .find((validationError) => validationError)
    if (invalid) {
      setAttachmentError(t(`blog.attachmentErrors.${invalid}`))
      return
    }
    setAttachmentError(undefined)
    setActionError(undefined)
    setActionNotice(undefined)
    let uploaded = 0
    setUploadProgress({ completed: 0, total: files.length })
    for (const [index, file] of files.entries()) {
      try {
        await upload.mutateAsync({ postId, file })
      } catch (error) {
        const remaining = files.slice(index)
        uploadForm.setValue("files", remaining, { shouldDirty: true })
        setUploadProgress(undefined)
        if (uploaded > 0) {
          setActionNotice(
            t("blog.attachmentsPartialUpload", {
              uploaded,
              remaining: remaining.length,
            }),
          )
        }
        handleActionError(error)
        return
      }

      uploaded += 1
      const remaining = files.slice(index + 1)
      uploadForm.setValue("files", remaining, { shouldDirty: true })
      setUploadProgress({ completed: uploaded, total: files.length })
    }

    uploadForm.reset({ files: [] })
    setUploadProgress(undefined)
    setActionNotice(t("blog.attachmentsUploaded", { count: uploaded }))
  }

  async function download(attachment: BlogAttachment) {
    setActionError(undefined)
    try {
      const file = await blogApi.downloadAttachment(postId, attachment)
      savePrivateFile(file, attachment.originalFilename ?? "attachment")
    } catch (error) {
      handleActionError(error)
    }
  }

  const handleActionError = useCallback(
    (error: unknown) => {
      if (error instanceof ApiError && error.kind === "forbidden") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/forbidden", { replace: true })
      } else if (error instanceof ApiError && error.kind === "notFound") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/not-found", { replace: true })
      } else {
        setActionError(
          error instanceof ApiError && error.kind === "conflict"
            ? t("blog.conflict")
            : t("blog.actionError"),
        )
      }
    },
    [client, navigate, t],
  )

  if (post.isPending) return <LoadingState />
  if (post.isError || !post.data) {
    return (
      <ErrorState
        description={t("blog.detailError")}
        onRetry={() => void post.refetch()}
      />
    )
  }

  const item = post.data
  const canManage = user?.role === "ADMIN" || item.authorId === user?.id
  const canWrite = canManage && item.status !== "ARCHIVED"
  const allAttachments = attachmentCatalog.data ?? []
  const imageAttachments = allAttachments.filter(
    (attachment) =>
      attachment.mediaType === "image/png" ||
      attachment.mediaType === "image/jpeg",
  )
  const pdfAttachments = allAttachments.filter(
    (attachment) => attachment.mediaType === "application/pdf",
  )
  const attachmentTotalPages = Math.ceil(pdfAttachments.length / pageSize)
  const currentPdfPage = Math.min(
    pdfPage,
    Math.max(attachmentTotalPages - 1, 0),
  )
  const attachmentRows = pdfAttachments.slice(
    currentPdfPage * pageSize,
    (currentPdfPage + 1) * pageSize,
  )

  return (
    <PageContainer>
      <PageHeader
        title={item.title ?? t("blog.untitled")}
        description={t("blog.detailDescription")}
        actions={
          <>
            <Button asChild variant="outline">
              <Link to="/content/blog">{t("blog.backToPosts")}</Link>
            </Button>
            {canWrite && item.id && (
              <Button asChild variant="outline">
                <Link to={`/content/blog/${item.id}/edit`}>
                  <Pencil aria-hidden="true" />
                  {t("actions.edit")}
                </Link>
              </Button>
            )}
            {canWrite && item.status === "DRAFT" && item.id && (
              <ConfirmationDialog
                trigger={
                  <Button disabled={publish.isPending}>
                    {t("blog.publish")}
                  </Button>
                }
                title={t("blog.publishTitle")}
                description={t("blog.publishDescription")}
                onConfirm={() => {
                  setActionError(undefined)
                  publish.mutate(item.id ?? "", {
                    onSuccess: () => setActionNotice(t("blog.published")),
                    onError: handleActionError,
                  })
                }}
              />
            )}
            {canWrite && item.id && (
              <ConfirmationDialog
                trigger={
                  <Button variant="destructive" disabled={archive.isPending}>
                    {t("blog.archive")}
                  </Button>
                }
                title={t("blog.archiveTitle")}
                description={t("blog.archiveDescription")}
                destructive
                onConfirm={() =>
                  archive.mutate(item.id ?? "", {
                    onSuccess: () =>
                      navigate("/content/blog", { replace: true }),
                    onError: handleActionError,
                  })
                }
              />
            )}
          </>
        }
      />
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <Badge variant="outline">
          {t(`blog.status.${item.status ?? "DRAFT"}`)}
        </Badge>
        <span className="text-muted-foreground text-sm">
          {t(
            item.authorId === user?.id
              ? "blog.byYou"
              : "blog.authorUnavailable",
          )}
        </span>
        <time
          className="text-muted-foreground text-sm"
          dateTime={item.publishedAt ?? item.createdAt}
        >
          {formatDate(item.publishedAt ?? item.createdAt, i18n.language)}
        </time>
      </div>
      {actionNotice && (
        <Alert className="mb-4" role="status">
          <AlertDescription>{actionNotice}</AlertDescription>
        </Alert>
      )}
      {actionError && (
        <Alert className="mb-4" variant="destructive" role="alert">
          <AlertDescription>{actionError}</AlertDescription>
        </Alert>
      )}
      <Card>
        <CardContent className="prose prose-sm dark:prose-invert max-w-none pt-6">
          <div className="break-words whitespace-pre-wrap">
            {blogHtmlToText(item.bodyHtml)}
          </div>
          <p className="text-muted-foreground mt-6 text-xs">
            {t("blog.visibilityLabel", {
              roles: (item.visibleRoles ?? []).length
                ? (item.visibleRoles ?? [])
                    .map((role) => t(`roles.${role}`))
                    .join(", ")
                : t("blog.allRoles"),
            })}
          </p>
        </CardContent>
      </Card>

      <BlogImageGallery
        key={postId}
        postId={postId}
        images={imageAttachments}
        onError={handleActionError}
      />

      <section
        className="mt-8 space-y-4"
        aria-labelledby="blog-attachments-heading"
      >
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <h2 id="blog-attachments-heading" className="text-xl font-semibold">
              {t("blog.attachments")}
            </h2>
            <p className="text-muted-foreground text-sm">
              {t("blog.attachmentDescription")}
            </p>
          </div>
          {canWrite && (
            <form
              className="flex flex-wrap items-center gap-2"
              onSubmit={uploadForm.handleSubmit(({ files }) =>
                uploadFiles(files),
              )}
            >
              <label className="sr-only" htmlFor="blog-attachment-file">
                {t("blog.chooseAttachment")}
              </label>
              <Input
                id="blog-attachment-file"
                type="file"
                multiple
                accept="image/png,image/jpeg,application/pdf,.png,.jpg,.jpeg,.pdf"
                disabled={uploadProgress !== undefined || upload.isPending}
                onChange={(event) => {
                  const files = Array.from(event.currentTarget.files ?? [])
                  event.currentTarget.value = ""
                  uploadForm.setValue("files", files, { shouldValidate: true })
                  setAttachmentError(undefined)
                  setActionNotice(undefined)
                }}
              />
              {selectedFiles.length > 0 && (
                <ul
                  className="basis-full space-y-1 text-sm"
                  aria-label={t("blog.selectedAttachments")}
                >
                  {selectedFiles.map((file, index) => (
                    <li key={`${file.name}-${index}`} className="break-all">
                      {file.name}
                    </li>
                  ))}
                </ul>
              )}
              <Button
                type="submit"
                disabled={
                  selectedFiles.length === 0 ||
                  uploadProgress !== undefined ||
                  upload.isPending
                }
              >
                <Upload aria-hidden="true" />
                {uploadProgress !== undefined
                  ? t("blog.uploadProgress", {
                      current: Math.min(
                        (uploadProgress?.completed ?? 0) + 1,
                        uploadProgress?.total ?? 1,
                      ),
                      total: uploadProgress?.total ?? selectedFiles.length,
                    })
                  : upload.isPending
                    ? t("blog.uploading")
                    : t("blog.uploadAttachment")}
              </Button>
            </form>
          )}
        </div>
        {attachmentError && (
          <p role="alert" className="text-destructive text-sm">
            {attachmentError}
          </p>
        )}
        {attachmentCatalog.isError ? (
          <ErrorState
            description={t("blog.attachmentListError")}
            onRetry={() => void attachmentCatalog.refetch()}
          />
        ) : attachmentCatalog.isPending ? (
          <LoadingState />
        ) : attachmentRows.length > 0 ? (
          <Card>
            <CardContent className="divide-border divide-y p-0">
              {attachmentRows.map((attachment) => (
                <div
                  key={attachment.id}
                  className="flex min-w-0 flex-wrap items-center justify-between gap-3 p-4"
                >
                  <div className="min-w-0">
                    <p className="font-medium break-all">
                      {attachment.originalFilename}
                    </p>
                    <p className="text-muted-foreground text-xs">
                      {attachment.mediaType} · {formatSize(attachment.fileSize)}
                    </p>
                  </div>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={!attachment.id}
                    onClick={() => void download(attachment)}
                  >
                    <Download aria-hidden="true" />
                    {t("blog.downloadAttachment")}
                  </Button>
                </div>
              ))}
            </CardContent>
          </Card>
        ) : null}
        {attachmentTotalPages > 1 && (
          <div className="flex items-center justify-end gap-2">
            <span className="text-muted-foreground text-sm">
              {t("forms.pageOf", {
                current: currentPdfPage + 1,
                total: attachmentTotalPages,
              })}
            </span>
            <Button
              variant="outline"
              size="sm"
              disabled={currentPdfPage === 0 || attachmentCatalog.isFetching}
              onClick={() => setPdfPage((value) => Math.max(value - 1, 0))}
            >
              {t("actions.previous")}
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={
                currentPdfPage + 1 >= attachmentTotalPages ||
                attachmentCatalog.isFetching
              }
              onClick={() => setPdfPage((value) => value + 1)}
            >
              {t("actions.next")}
            </Button>
          </div>
        )}
      </section>
    </PageContainer>
  )
}

function formatDate(value: string | undefined, locale: string): string {
  return formatDateTime(value, locale) ?? "—"
}

function formatSize(size: number | undefined): string {
  if (size == null) return "—"
  return `${(size / 1_024).toFixed(0)} KB`
}
