import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { Trash2 } from "lucide-react"
import { useCallback, useEffect, useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { Link, useNavigate, useParams } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import {
  type BlogAttachment,
  type BlogVisibleRole,
  blogVisibleRoles,
  type SaveBlogPostRequest,
} from "@/features/blog/blogApi"
import { BlogAttachmentImage } from "@/features/blog/BlogAttachmentImage"
import {
  blogKeys,
  useBlogAttachmentCatalog,
  useBlogPost,
  useCreateBlogPost,
  useDeleteBlogAttachment,
  useUpdateBlogPost,
} from "@/features/blog/blogQueries"
import {
  blogPostFormSchema,
  type BlogPostFormValues,
} from "@/features/blog/blogSchemas"
import { blogHtmlToText, plainTextToHtml } from "@/features/blog/blogText"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  ErrorState,
  ForbiddenState,
  LoadingState,
} from "@/shared/components/States"
import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert"
import { Button } from "@/shared/ui/button"
import { Card, CardContent } from "@/shared/ui/card"
import { Checkbox } from "@/shared/ui/checkbox"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import { Textarea } from "@/shared/ui/textarea"

export function BlogPostEditorPage() {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const navigate = useNavigate()
  const client = useQueryClient()
  const { postId } = useParams()
  const editing = Boolean(postId)
  const post = useBlogPost(postId ?? "", editing)
  const create = useCreateBlogPost()
  const update = useUpdateBlogPost()
  const form = useForm<BlogPostFormValues>({
    resolver: zodResolver(blogPostFormSchema),
    defaultValues: { title: "", bodyText: "", visibleRoles: [] },
  })
  const visibleRoles = useWatch({
    control: form.control,
    name: "visibleRoles",
  })

  useEffect(() => {
    if (!post.data || form.formState.isDirty) return
    form.reset({
      title: post.data.title ?? "",
      bodyText: blogHtmlToText(post.data.bodyHtml),
      visibleRoles: (post.data.visibleRoles ?? []).filter(
        (role): role is BlogVisibleRole => role !== "ADMIN",
      ),
    })
  }, [form, post.data])

  useEffect(() => {
    if (!(post.error instanceof ApiError)) return
    if (post.error.kind === "forbidden")
      navigate("/forbidden", { replace: true })
    if (post.error.kind === "notFound")
      navigate("/not-found", { replace: true })
  }, [navigate, post.error])

  const canManage = Boolean(
    post.data && (user?.role === "ADMIN" || post.data.authorId === user?.id),
  )
  const canEdit = !editing || (canManage && post.data?.status !== "ARCHIVED")

  async function submit(values: BlogPostFormValues) {
    if (!canEdit) return
    const request: SaveBlogPostRequest = {
      title: values.title,
      bodyHtml: plainTextToHtml(values.bodyText),
      visibleRoles: values.visibleRoles,
    }
    if (request.bodyHtml.length > 30_000) {
      form.setError("bodyText", { type: "validate", message: "bodyLimit" })
      return
    }
    try {
      const saved = editing
        ? await update.mutateAsync({ postId: postId ?? "", request })
        : await create.mutateAsync(request)
      if (saved.id) navigate(`/content/blog/${saved.id}`, { replace: true })
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/forbidden", { replace: true })
      } else if (error instanceof ApiError && error.kind === "notFound") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/not-found", { replace: true })
      } else {
        form.setError("root.server", {
          type: "server",
          message:
            error instanceof ApiError && error.kind === "conflict"
              ? "conflict"
              : error instanceof ApiError && error.kind === "validation"
                ? "validation"
                : "generic",
        })
      }
    }
  }

  if (editing && post.isPending) return <LoadingState />
  if (editing && post.isError) {
    return (
      <ErrorState
        description={t("blog.detailError")}
        onRetry={() => void post.refetch()}
      />
    )
  }
  if (editing && post.data && !canManage) return <ForbiddenState />

  return (
    <PageContainer>
      <PageHeader
        title={t(editing ? "blog.editTitle" : "blog.createTitle")}
        description={t("blog.editorDescription")}
        actions={
          <Button asChild variant="outline">
            <Link to={postId ? `/content/blog/${postId}` : "/content/blog"}>
              {t("actions.cancel")}
            </Link>
          </Button>
        }
      />
      <Alert className="mb-5">
        <AlertTitle>{t("blog.privacyNoticeTitle")}</AlertTitle>
        <AlertDescription>{t("blog.privacyNotice")}</AlertDescription>
      </Alert>
      {editing && !canEdit && (
        <Alert className="mb-5" variant="destructive">
          <AlertTitle>{t("blog.archivedReadOnly")}</AlertTitle>
          <AlertDescription>
            {t("blog.archivedReadOnlyDescription")}
          </AlertDescription>
        </Alert>
      )}
      <Card>
        <CardContent className="pt-6">
          <form
            className="mx-auto max-w-3xl space-y-5"
            noValidate
            onSubmit={form.handleSubmit(submit)}
          >
            <div className="space-y-2">
              <Label htmlFor="blog-title">{t("blog.postTitle")}</Label>
              <Input
                id="blog-title"
                maxLength={200}
                disabled={!canEdit}
                {...form.register("title")}
                aria-invalid={Boolean(form.formState.errors.title)}
              />
              {form.formState.errors.title && (
                <p role="alert" className="text-destructive text-sm">
                  {t("blog.requiredTitle")}
                </p>
              )}
            </div>
            <div className="space-y-2">
              <Label htmlFor="blog-body">{t("blog.bodyText")}</Label>
              <p id="blog-body-hint" className="text-muted-foreground text-sm">
                {t("blog.plainTextHint")}
              </p>
              <Textarea
                id="blog-body"
                rows={14}
                disabled={!canEdit}
                aria-describedby="blog-body-hint"
                maxLength={30_000}
                {...form.register("bodyText")}
                aria-invalid={Boolean(form.formState.errors.bodyText)}
              />
              {form.formState.errors.bodyText && (
                <p role="alert" className="text-destructive text-sm">
                  {t(
                    `blog.${form.formState.errors.bodyText.message === "bodyLimit" ? "bodyLimit" : "requiredBody"}`,
                  )}
                </p>
              )}
            </div>
            <fieldset className="space-y-3">
              <legend className="text-sm font-medium">
                {t("blog.visibility")}
              </legend>
              <p className="text-muted-foreground text-sm">
                {t("blog.visibilityHint")}
              </p>
              <div className="grid gap-3 sm:grid-cols-2">
                {blogVisibleRoles.map((role) => (
                  <label key={role} className="flex items-center gap-2 text-sm">
                    <Checkbox
                      disabled={!canEdit}
                      checked={visibleRoles.includes(role)}
                      onCheckedChange={(checked) => {
                        const selected = form.getValues("visibleRoles")
                        form.setValue(
                          "visibleRoles",
                          checked
                            ? [...selected, role]
                            : selected.filter(
                                (selectedRole) => selectedRole !== role,
                              ),
                          { shouldDirty: true, shouldValidate: true },
                        )
                      }}
                    />
                    {t(`roles.${role}`)}
                  </label>
                ))}
              </div>
            </fieldset>
            {form.formState.errors.root?.server?.message && (
              <p className="text-destructive text-sm" role="alert">
                {t(
                  `blog.saveErrors.${form.formState.errors.root.server.message}`,
                )}
              </p>
            )}
            <div className="flex flex-wrap gap-2">
              <Button
                type="submit"
                disabled={
                  !canEdit ||
                  create.isPending ||
                  update.isPending ||
                  form.formState.isSubmitting
                }
              >
                {create.isPending || update.isPending
                  ? t("actions.saving")
                  : t("actions.save")}
              </Button>
              <Button
                type="button"
                variant="outline"
                onClick={() => form.reset()}
                disabled={create.isPending || update.isPending}
              >
                {t("blog.resetForm")}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
      {editing && canEdit && postId && (
        <BlogAttachmentEditorSection postId={postId} />
      )}
    </PageContainer>
  )
}

function BlogAttachmentEditorSection({ postId }: { postId: string }) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const attachments = useBlogAttachmentCatalog(postId)
  const removeAttachment = useDeleteBlogAttachment()
  const [actionError, setActionError] = useState<string>()
  const [actionNotice, setActionNotice] = useState<string>()

  const handleImageError = useCallback(
    (error: unknown) => {
      if (!(error instanceof ApiError)) return
      if (error.kind === "forbidden") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/forbidden", { replace: true })
      } else if (error.kind === "notFound") {
        client.removeQueries({ queryKey: blogKeys.all })
        navigate("/not-found", { replace: true })
      }
    },
    [client, navigate],
  )

  function remove(attachment: BlogAttachment) {
    if (!attachment.id) return
    setActionError(undefined)
    setActionNotice(undefined)
    removeAttachment.mutate(
      { postId, attachmentId: attachment.id },
      {
        onSuccess: () => setActionNotice(t("blog.attachmentDeleted")),
        onError: (error) => {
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
      },
    )
  }

  return (
    <section
      className="mt-6 space-y-4"
      aria-labelledby="edit-attachments-heading"
    >
      <div>
        <h2 id="edit-attachments-heading" className="text-xl font-semibold">
          {t("blog.attachments")}
        </h2>
        <p className="text-muted-foreground text-sm">
          {t("blog.editAttachmentsDescription")}
        </p>
      </div>
      {actionNotice && (
        <Alert role="status">
          <AlertDescription>{actionNotice}</AlertDescription>
        </Alert>
      )}
      {actionError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{actionError}</AlertDescription>
        </Alert>
      )}
      {attachments.isPending ? (
        <LoadingState />
      ) : attachments.isError ? (
        <ErrorState
          description={t("blog.attachmentListError")}
          onRetry={() => void attachments.refetch()}
        />
      ) : attachments.data?.length ? (
        <Card>
          <CardContent className="divide-border divide-y p-0">
            {attachments.data.map((attachment) => (
              <div
                key={attachment.id}
                className="flex min-w-0 flex-wrap items-center justify-between gap-3 p-4"
              >
                <div className="flex min-w-0 items-center gap-3">
                  {(attachment.mediaType === "image/png" ||
                    attachment.mediaType === "image/jpeg") && (
                    <div className="bg-muted flex size-14 shrink-0 items-center justify-center overflow-hidden rounded-md p-1">
                      <BlogAttachmentImage
                        postId={postId}
                        attachment={attachment}
                        onError={handleImageError}
                      />
                    </div>
                  )}
                  <div className="min-w-0">
                    <p className="font-medium break-all">
                      {attachment.originalFilename ??
                        t("blog.attachmentFallback")}
                    </p>
                    <p className="text-muted-foreground text-xs">
                      {attachment.mediaType}
                    </p>
                  </div>
                </div>
                {attachment.id && (
                  <ConfirmationDialog
                    trigger={
                      <Button
                        type="button"
                        variant="destructive"
                        size="sm"
                        aria-label={t("blog.deleteAttachmentLabel", {
                          filename:
                            attachment.originalFilename ??
                            t("blog.attachmentFallback"),
                        })}
                        disabled={removeAttachment.isPending}
                      >
                        <Trash2 aria-hidden="true" />
                        {t("blog.deleteAttachment")}
                      </Button>
                    }
                    title={t("blog.deleteAttachmentTitle")}
                    description={t("blog.deleteAttachmentDescription", {
                      filename:
                        attachment.originalFilename ??
                        t("blog.attachmentFallback"),
                    })}
                    destructive
                    onConfirm={() => remove(attachment)}
                  />
                )}
              </div>
            ))}
          </CardContent>
        </Card>
      ) : (
        <p className="text-muted-foreground text-sm">
          {t("blog.noAttachments")}
        </p>
      )}
    </section>
  )
}
