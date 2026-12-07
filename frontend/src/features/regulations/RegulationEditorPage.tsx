import { zodResolver } from "@hookform/resolvers/zod"
import { useQueryClient } from "@tanstack/react-query"
import { useEffect, useState } from "react"
import { useForm, useWatch } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { Link, useNavigate, useParams } from "react-router"

import { useAuth } from "@/features/auth/AuthProvider"
import {
  regulationCategories,
  type RegulationMetadataRequest,
  type RegulationVisibleRole,
  regulationVisibleRoles,
} from "@/features/regulations/regulationApi"
import {
  regulationKeys,
  useCreateRegulation,
  useRegulation,
  useUpdateRegulation,
} from "@/features/regulations/regulationQueries"
import {
  regulationFormSchema,
  type RegulationFormValues,
  validateRegulationFile,
} from "@/features/regulations/regulationSchemas"
import { ApiError } from "@/shared/api/normalizeApiError"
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
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select"
import { Textarea } from "@/shared/ui/textarea"

export function RegulationEditorPage() {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const { regulationId } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const editing = Boolean(regulationId)
  const regulation = useRegulation(regulationId ?? "", editing)
  const create = useCreateRegulation()
  const update = useUpdateRegulation()
  const [file, setFile] = useState<File>()
  const [fileError, setFileError] = useState<string>()
  const form = useForm<RegulationFormValues>({
    resolver: zodResolver(regulationFormSchema),
    defaultValues: {
      title: "",
      description: "",
      category: "REGULATION",
      effectiveFrom: "",
      effectiveTo: "",
      visibleRoles: [],
    },
  })
  const category = useWatch({ control: form.control, name: "category" })
  const visibleRoles = useWatch({
    control: form.control,
    name: "visibleRoles",
  })

  useEffect(() => {
    if (!regulation.data || form.formState.isDirty) return
    form.reset({
      title: regulation.data.title ?? "",
      description: regulation.data.description ?? "",
      category: regulation.data.category ?? "REGULATION",
      effectiveFrom: regulation.data.effectiveFrom ?? "",
      effectiveTo: regulation.data.effectiveTo ?? "",
      visibleRoles: (regulation.data.visibleRoles ?? []).filter(
        (role): role is RegulationVisibleRole => role !== "ADMIN",
      ),
    })
  }, [form, regulation.data])

  useEffect(() => {
    if (!(regulation.error instanceof ApiError)) return
    if (regulation.error.kind === "forbidden")
      navigate("/forbidden", { replace: true })
    if (regulation.error.kind === "notFound") {
      client.removeQueries({ queryKey: regulationKeys.all })
      navigate("/not-found", { replace: true })
    }
  }, [client, navigate, regulation.error])

  if (user?.role !== "ADMIN") return <ForbiddenState />
  if (editing && regulation.isPending) return <LoadingState />
  if (editing && (regulation.isError || !regulation.data)) {
    return (
      <ErrorState
        description={t("regulations.detailError")}
        onRetry={() => void regulation.refetch()}
      />
    )
  }

  const canEdit = !editing || regulation.data?.status === "ACTIVE"

  async function submit(values: RegulationFormValues) {
    if (fileError) return
    const request: RegulationMetadataRequest = {
      title: values.title,
      description: values.description,
      category: values.category,
      effectiveFrom: values.effectiveFrom || undefined,
      effectiveTo: values.effectiveTo || undefined,
      visibleRoles: values.visibleRoles,
    }
    if (!editing && !file) {
      setFileError("required")
      return
    }
    try {
      const saved = editing
        ? await update.mutateAsync({
            regulationId: regulationId ?? "",
            request,
          })
        : file
          ? await create.mutateAsync({ request, file })
          : undefined
      if (saved?.id)
        navigate(`/content/regulations/${saved.id}`, { replace: true })
    } catch (error) {
      if (error instanceof ApiError && error.kind === "forbidden") {
        client.removeQueries({ queryKey: regulationKeys.all })
        navigate("/forbidden", { replace: true })
      } else if (error instanceof ApiError && error.kind === "notFound") {
        client.removeQueries({ queryKey: regulationKeys.all })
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

  return (
    <PageContainer>
      <PageHeader
        title={t(editing ? "regulations.editTitle" : "regulations.createTitle")}
        description={t("regulations.editorDescription")}
        actions={
          <Button asChild variant="outline">
            <Link
              to={
                regulationId
                  ? `/content/regulations/${regulationId}`
                  : "/content/regulations"
              }
            >
              {t("actions.cancel")}
            </Link>
          </Button>
        }
      />
      {!canEdit && (
        <Alert className="mb-5" variant="destructive">
          <AlertTitle>{t("regulations.archivedReadOnly")}</AlertTitle>
          <AlertDescription>
            {t("regulations.archivedReadOnlyDescription")}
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
              <Label htmlFor="regulation-title">
                {t("regulations.titleField")}
              </Label>
              <Input
                id="regulation-title"
                maxLength={200}
                disabled={!canEdit}
                {...form.register("title")}
                aria-invalid={Boolean(form.formState.errors.title)}
              />
              {form.formState.errors.title && (
                <p className="text-destructive text-sm" role="alert">
                  {t("regulations.requiredTitle")}
                </p>
              )}
            </div>
            <div className="space-y-2">
              <Label htmlFor="regulation-description">
                {t("regulations.descriptionField")}
              </Label>
              <Textarea
                id="regulation-description"
                rows={6}
                maxLength={2_000}
                disabled={!canEdit}
                {...form.register("description")}
                aria-invalid={Boolean(form.formState.errors.description)}
              />
              {form.formState.errors.description && (
                <p className="text-destructive text-sm" role="alert">
                  {t("regulations.requiredDescription")}
                </p>
              )}
            </div>
            <div className="space-y-2">
              <Label htmlFor="regulation-category">
                {t("regulations.category")}
              </Label>
              <Select
                value={category}
                disabled={!canEdit}
                onValueChange={(value) => {
                  const category = regulationCategories.find(
                    (item) => item === value,
                  )
                  if (category)
                    form.setValue("category", category, { shouldDirty: true })
                }}
              >
                <SelectTrigger id="regulation-category">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="REGULATION">
                    {t("regulations.categories.REGULATION")}
                  </SelectItem>
                  <SelectItem value="LEGISLATION">
                    {t("regulations.categories.LEGISLATION")}
                  </SelectItem>
                  <SelectItem value="JOB_DESCRIPTION">
                    {t("regulations.categories.JOB_DESCRIPTION")}
                  </SelectItem>
                  <SelectItem value="METHODOLOGY">
                    {t("regulations.categories.METHODOLOGY")}
                  </SelectItem>
                  <SelectItem value="PROFESSIONAL_GUIDE">
                    {t("regulations.categories.PROFESSIONAL_GUIDE")}
                  </SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <Label htmlFor="effective-from">
                  {t("regulations.effectiveFrom")}
                </Label>
                <Input
                  id="effective-from"
                  type="date"
                  disabled={!canEdit}
                  {...form.register("effectiveFrom")}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="effective-to">
                  {t("regulations.effectiveTo")}
                </Label>
                <Input
                  id="effective-to"
                  type="date"
                  disabled={!canEdit}
                  {...form.register("effectiveTo")}
                  aria-invalid={Boolean(form.formState.errors.effectiveTo)}
                />
                {form.formState.errors.effectiveTo && (
                  <p className="text-destructive text-sm" role="alert">
                    {t("regulations.invalidDateRange")}
                  </p>
                )}
              </div>
            </div>
            {!editing && (
              <div className="space-y-2">
                <Label htmlFor="regulation-file">
                  {t("regulations.pdfFile")}
                </Label>
                <p
                  id="regulation-file-hint"
                  className="text-muted-foreground text-sm"
                >
                  {t("regulations.fileHint")}
                </p>
                <Input
                  id="regulation-file"
                  type="file"
                  accept=".pdf,application/pdf"
                  aria-describedby="regulation-file-hint"
                  onChange={(event) => {
                    const selected = event.target.files?.[0]
                    setFile(selected)
                    setFileError(
                      selected ? validateRegulationFile(selected) : "required",
                    )
                  }}
                />
                {file && (
                  <p className="text-muted-foreground text-sm">
                    {file.name} · {(file.size / (1024 * 1024)).toFixed(2)} MB
                  </p>
                )}
                {fileError && (
                  <p role="alert" className="text-destructive text-sm">
                    {t(`regulations.fileErrors.${fileError}`)}
                  </p>
                )}
              </div>
            )}
            <fieldset className="space-y-3">
              <legend className="text-sm font-medium">
                {t("regulations.visibility")}
              </legend>
              <p className="text-muted-foreground text-sm">
                {t("regulations.visibilityHint")}
              </p>
              <div className="grid gap-3 sm:grid-cols-2">
                {regulationVisibleRoles.map((role) => (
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
              <p role="alert" className="text-destructive text-sm">
                {t(
                  `regulations.saveErrors.${form.formState.errors.root.server.message}`,
                )}
              </p>
            )}
            {canEdit && (
              <Button
                type="submit"
                disabled={
                  create.isPending ||
                  update.isPending ||
                  form.formState.isSubmitting ||
                  Boolean(fileError)
                }
              >
                {create.isPending || update.isPending
                  ? t("actions.saving")
                  : t("actions.save")}
              </Button>
            )}
          </form>
        </CardContent>
      </Card>
    </PageContainer>
  )
}
