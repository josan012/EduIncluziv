import { zodResolver } from "@hookform/resolvers/zod"
import { useMutation, useQueryClient } from "@tanstack/react-query"
import { useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import { authApi, type UpdateProfileRequest } from "@/features/auth/authApi"
import { useAuth } from "@/features/auth/AuthProvider"
import { authQueryKeys } from "@/features/auth/authQueryKeys"
import { ApiError } from "@/shared/api/normalizeApiError"
import { FormField } from "@/shared/components/FormField"
import {
  LanguageControl,
  ThemeControl,
} from "@/shared/components/LayoutControls"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { Button } from "@/shared/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"

export function ProfileSettingsPage() {
  const { t } = useTranslation("common")
  const auth = useAuth()
  const queryClient = useQueryClient()
  const [saved, setSaved] = useState(false)
  const schema = useMemo(
    () =>
      z.object({
        displayName: z.string().trim().min(1).max(120),
      }),
    [],
  )
  const form = useForm<UpdateProfileRequest>({
    resolver: zodResolver(schema),
    defaultValues: { displayName: auth.user?.displayName ?? "" },
  })
  const update = useMutation({
    mutationFn: (request: UpdateProfileRequest) =>
      authApi.updateProfile(request),
    onSuccess: (user) => {
      queryClient.setQueryData(authQueryKeys.currentUser(), user)
      form.reset({ displayName: user.displayName ?? "" })
      setSaved(true)
    },
  })
  const serverMessage =
    update.error instanceof ApiError && update.error.kind === "validation"
      ? t("profileSettings.validationError")
      : update.isError
        ? t("profileSettings.saveError")
        : undefined

  return (
    <PageContainer>
      <PageHeader
        title={t("profileSettings.title")}
        description={t("profileSettings.description")}
      />
      <div className="grid gap-6 xl:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>{t("profileSettings.personalInformation")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-5">
            <dl className="grid gap-4 sm:grid-cols-2">
              <div>
                <dt className="text-muted-foreground text-sm">
                  {t("profileSettings.email")}
                </dt>
                <dd className="mt-1 font-medium break-all">
                  {auth.user?.email ?? "—"}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground text-sm">
                  {t("profileSettings.role")}
                </dt>
                <dd className="mt-1 font-medium">
                  {auth.user?.role ? t(`admin.roles.${auth.user.role}`) : "—"}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground text-sm">
                  {t("profileSettings.status")}
                </dt>
                <dd className="mt-1 font-medium">
                  {auth.user?.status
                    ? t(`admin.statuses.${auth.user.status}`)
                    : "—"}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground text-sm">
                  {t("profileSettings.mfa")}
                </dt>
                <dd className="mt-1 font-medium">
                  {auth.user?.mfaEnabled
                    ? t("admin.enabled")
                    : t("admin.disabled")}
                </dd>
              </div>
            </dl>
            <form
              className="space-y-4 border-t pt-5"
              onSubmit={form.handleSubmit((values) => {
                setSaved(false)
                update.mutate({ displayName: values.displayName.trim() })
              })}
            >
              <FormField
                id="displayName"
                label={t("profileSettings.displayName")}
                required
                error={
                  form.formState.errors.displayName
                    ? t("profileSettings.displayNameInvalid")
                    : undefined
                }
              >
                <Input
                  autoComplete="name"
                  maxLength={120}
                  {...form.register("displayName")}
                />
              </FormField>
              {serverMessage && (
                <p role="alert" className="text-destructive text-sm">
                  {serverMessage}
                </p>
              )}
              {saved && (
                <p role="status" className="text-success text-sm">
                  {t("profileSettings.saved")}
                </p>
              )}
              <Button
                type="submit"
                disabled={update.isPending || !form.formState.isDirty}
              >
                {update.isPending
                  ? t("profileSettings.saving")
                  : t("actions.save")}
              </Button>
            </form>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>{t("profileSettings.localPreferences")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <p className="text-muted-foreground text-sm">
              {t("profileSettings.localPreferencesDescription")}
            </p>
            <div className="flex items-center justify-between rounded-md border p-3">
              <span className="font-medium">{t("controls.language")}</span>
              <LanguageControl />
            </div>
            <div className="flex items-center justify-between rounded-md border p-3">
              <span className="font-medium">{t("controls.theme")}</span>
              <ThemeControl />
            </div>
          </CardContent>
        </Card>
      </div>
    </PageContainer>
  )
}
